/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.peppol.reportingcollector.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * Test class for class {@link RunWorker}: the hand-over through the sending profile, the
 * replacement gate and the delivery status queries (ADR 0017).
 *
 * @author Philip Helger
 */
public final class RunWorkerHandOverTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final Duration LEASE = Duration.ofMinutes (10);
  private static final String INSTANCE = "instance-a";
  private static final Duration STATUS_INTERVAL = Duration.ofMinutes (15);
  private static final Duration STATUS_MAX_AGE = Duration.ofDays (30);
  private static final String PROFILE = "test-profile";
  private static final IReportCreator VALID_CREATOR = (p,
                                                       t) -> new ReportCreationResult (new PeppolReportStoringResult (EPeppolReportStoringState.VALID_STORED,
                                                                                                                      "report-" +
                                                                                                                                                              t.getID ()),
                                                                                       0,
                                                                                       null,
                                                                                       null);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;
  private IRunManager m_aRunMgr;
  private ScheduledExecutorService m_aHeartbeatExecutor;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (NOW);
    m_aTestDB = new TestDatabase (m_aClock);
    m_aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
    m_aHeartbeatExecutor = Executors.newSingleThreadScheduledExecutor ();
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aHeartbeatExecutor.shutdownNow ();
    m_aTestDB.close ();
  }

  private RunWorker _worker (final IReportHandOver aHandOver)
  {
    return new RunWorker (m_aRunMgr,
                          m_aTestDB.getDatabase ().getSourceMgr (),
                          VALID_CREATOR,
                          aHandOver,
                          m_aHeartbeatExecutor,
                          m_aClock,
                          RunWorkerSettings.builder ()
                                           .instanceID (INSTANCE)
                                           .lease (LEASE)
                                           .statusInterval (STATUS_INTERVAL)
                                           .statusMaxAge (STATUS_MAX_AGE)
                                           .build ());
  }

  private CollectorRun _getRun (final int nGeneration)
  {
    return m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, nGeneration);
  }

  /**
   * Create a TSR run of the provided generation and build its report.
   */
  private void _createRun (final int nGeneration, final boolean bHold)
  {
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, nGeneration, bHold, "admin")
                         .isChanged ());
    // The report creation is the only due step: the fake hand-over must not be called
    final CollectorRun aClaimed = m_aRunMgr.claimNextDueRun (INSTANCE, LEASE, EnumSet.of (ERunState.PLANNED));
    assertNotNull (aClaimed);
    assertEquals (nGeneration, aClaimed.getGeneration ());
    assertTrue (m_aRunMgr.setReportStored (aClaimed.getRunID (),
                                           INSTANCE,
                                           ERunState.CREATED,
                                           "report-" + nGeneration,
                                           0,
                                           null,
                                           null)
                         .isChanged ());
  }

  @Test
  public void testHandOver ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sending-report-1"));
    assertTrue (_worker (aHandOver).processNextDueRun ());

    final CollectorRun aRun = _getRun (1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertEquals (PROFILE, aRun.getSendingProfile ());
    assertEquals ("sending-report-1", aRun.getSendingReportID ());
    assertEquals (aHandOver.getHandedOverMessageIDs ().getFirstOrNull (), aRun.getSbdhInstanceID ());
    assertEquals (NOW, aRun.getSubmittedDT ().toInstant ());
    assertEquals (NOW, aRun.getCompletedDT ().toInstant ());
    // The first status query after one interval
    assertEquals (NOW.plus (STATUS_INTERVAL), aRun.getNextAttemptDT ().toInstant ());
    assertNull (aRun.getLeaseOwner ());
    assertNull (aRun.getLastError ());

    // The hand-over is final
    m_aClock.advance (Duration.ofDays (1));
    assertFalse (_worker (aHandOver).processNextDueRun ());
    assertEquals (1, aHandOver.getHandedOverMessageIDs ().size ());
  }

  @Test
  public void testHoldIsNotHandedOver ()
  {
    _createRun (1, true);
    assertFalse (_worker (new FakeReportHandOver (PROFILE, true)).processNextDueRun ());
    assertEquals (ERunState.CREATED, _getRun (1).getState ());
  }

  @Test
  public void testFailedHandOverRepeatsWithSameMessageID ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.notHandedOver ("The phoss AP answered HTTP 503: down"));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());

    CollectorRun aRun = _getRun (1);
    assertEquals (ERunState.SUBMITTING, aRun.getState ());
    final String sMessageID = aRun.getSbdhInstanceID ();
    assertNotNull (sMessageID);
    assertEquals (1, aRun.getAttemptCount ());
    assertEquals ("The report was not handed over: The phoss AP answered HTTP 503: down", aRun.getLastError ());
    assertEquals (NOW.plus (Duration.ofMinutes (1)), aRun.getNextAttemptDT ().toInstant ());

    // Not due before the back-off ends
    assertFalse (aWorker.processNextDueRun ());

    m_aClock.advance (Duration.ofMinutes (1));
    aHandOver.setHandOver (x -> ReportHandOverResult.handedOver (null));
    assertTrue (aWorker.processNextDueRun ());
    aRun = _getRun (1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertEquals (sMessageID, aRun.getSbdhInstanceID ());
    // The sending report could not be stored
    assertNull (aRun.getSendingReportID ());
    // No status query
    assertNull (aRun.getNextAttemptDT ());
    assertNull (aRun.getLastError ());
    assertEquals (1, aRun.getAttemptCount ());
    assertEquals (2, aHandOver.getHandedOverMessageIDs ().size ());
    assertEquals (sMessageID, aHandOver.getHandedOverMessageIDs ().get (0));
    assertEquals (sMessageID, aHandOver.getHandedOverMessageIDs ().get (1));
  }

  @Test
  public void testCrashAfterMessageIDStored ()
  {
    _createRun (1, false);
    // Instance B stored the message ID and died before the answer of the AP
    final CollectorRun aClaimed = m_aRunMgr.claimNextDueRun ("instance-b", LEASE, EnumSet.of (ERunState.CREATED));
    assertNotNull (aClaimed);
    assertTrue (m_aRunMgr.setSubmitting (aClaimed.getRunID (), "instance-b", "msg-b", PROFILE).isChanged ());

    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    // The lease of B is still valid
    assertFalse (_worker (aHandOver).processNextDueRun ());

    m_aClock.advance (LEASE.plusSeconds (1));
    assertTrue (_worker (aHandOver).processNextDueRun ());
    final CollectorRun aRun = _getRun (1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertEquals ("msg-b", aRun.getSbdhInstanceID ());
    assertEquals ("msg-b", aHandOver.getHandedOverMessageIDs ().getFirstOrNull ());
  }

  @Test
  public void testProfileSwitchWhileSubmitting ()
  {
    _createRun (1, false);
    final CollectorRun aClaimed = m_aRunMgr.claimNextDueRun ("instance-b", LEASE, EnumSet.of (ERunState.CREATED));
    assertTrue (m_aRunMgr.setSubmitting (aClaimed.getRunID (), "instance-b", "msg-b", "old-profile").isChanged ());
    m_aClock.advance (LEASE.plusSeconds (1));

    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    assertTrue (_worker (aHandOver).processNextDueRun ());
    final CollectorRun aRun = _getRun (1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertEquals (PROFILE, aRun.getSendingProfile ());
    assertEquals ("msg-b", aRun.getSbdhInstanceID ());
  }

  @Test
  public void testStatusQuery ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());
    final String sMessageID = _getRun (1).getSbdhInstanceID ();

    // Not due yet
    assertFalse (aWorker.processNextStatusQuery ());

    // The query fails: nothing stored, next query after one interval
    m_aClock.advance (STATUS_INTERVAL);
    assertTrue (aWorker.processNextStatusQuery ());
    CollectorRun aRun = _getRun (1);
    assertNull (aRun.getDeliveryStatus ());
    assertEquals (m_aClock.instant ().plus (STATUS_INTERVAL), aRun.getNextAttemptDT ().toInstant ());
    assertEquals (sMessageID, aHandOver.getQueriedMessageIDs ().getFirstOrNull ());

    // In progress
    m_aClock.advance (STATUS_INTERVAL);
    aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.IN_PROGRESS, "failed"));
    assertTrue (aWorker.processNextStatusQuery ());
    aRun = _getRun (1);
    assertEquals (EReportDeliveryStatus.IN_PROGRESS, aRun.getDeliveryStatus ());
    assertEquals ("failed", aRun.getDeliveryStatusRaw ());
    assertEquals (m_aClock.instant (), aRun.getDeliveryStatusDT ().toInstant ());
    assertEquals (m_aClock.instant ().plus (STATUS_INTERVAL), aRun.getNextAttemptDT ().toInstant ());
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());

    // Sent: final, no further query
    m_aClock.advance (STATUS_INTERVAL);
    aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.SENT, "sent"));
    assertTrue (aWorker.processNextStatusQuery ());
    aRun = _getRun (1);
    assertEquals (EReportDeliveryStatus.SENT, aRun.getDeliveryStatus ());
    assertEquals ("sent", aRun.getDeliveryStatusRaw ());
    assertNull (aRun.getNextAttemptDT ());
    m_aClock.advance (Duration.ofDays (1));
    assertFalse (aWorker.processNextStatusQuery ());
    assertEquals (3, aHandOver.getQueriedMessageIDs ().size ());
  }

  @Test
  public void testStatusQueryEndsAfterMaxAge ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"))
                                                                               .setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.UNKNOWN,
                                                                                                                     null));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());

    m_aClock.advance (STATUS_MAX_AGE.minus (STATUS_INTERVAL));
    assertTrue (aWorker.processNextStatusQuery ());
    assertEquals (EReportDeliveryStatus.UNKNOWN, _getRun (1).getDeliveryStatus ());

    m_aClock.advance (STATUS_INTERVAL.plusSeconds (1));
    assertFalse (aWorker.processNextStatusQuery ());
    assertEquals (1, aHandOver.getQueriedMessageIDs ().size ());
  }

  @Test
  public void testStatusNotQueriedWithOtherProfile ()
  {
    _createRun (1, false);
    assertTrue (_worker (new FakeReportHandOver ("old-profile", true).setHandOver (x -> ReportHandOverResult.handedOver ("sr")))
                                                                                  .processNextDueRun ());
    m_aClock.advance (STATUS_INTERVAL);

    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true);
    assertTrue (_worker (aHandOver).processNextStatusQuery ());
    assertTrue (aHandOver.getQueriedMessageIDs ().isEmpty ());
    assertNull (_getRun (1).getNextAttemptDT ());
  }

  @Test
  public void testReplacementWaitsForFinalStatus ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr-" +
                                                                                                                                  x.getGeneration ()));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());

    // The replacement waits: the status of generation 1 is not known yet
    _createRun (2, false);
    assertEquals ("the delivery status of generation 1 is not known yet - an operator can hand it over anyway",
                  aWorker.getHandOverWaitReason (_getRun (2)));
    assertTrue (aWorker.processNextDueRun ());
    CollectorRun aRun2 = _getRun (2);
    assertEquals (ERunState.CREATED, aRun2.getState ());
    assertEquals (0, aRun2.getAttemptCount ());
    assertNull (aRun2.getLastError ());
    assertEquals (NOW.plus (RunWorker.GATE_RECHECK_DELAY), aRun2.getNextAttemptDT ().toInstant ());

    // Generation 1 is still in progress at the AP
    m_aClock.advance (STATUS_INTERVAL);
    aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.IN_PROGRESS, "sending"));
    assertEquals (2, aWorker.processAllDueRuns ());
    assertEquals (ERunState.CREATED, _getRun (2).getState ());
    assertEquals ("the delivery status of generation 1 is IN_PROGRESS - an operator can hand it over anyway",
                  aWorker.getHandOverWaitReason (_getRun (2)));

    // Generation 1 was sent: the replacement follows
    m_aClock.advance (STATUS_INTERVAL);
    aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.SENT, "sent"));
    assertTrue (aWorker.processNextStatusQuery ());
    assertNull (aWorker.getHandOverWaitReason (_getRun (2)));
    assertTrue (aWorker.processNextDueRun ());
    aRun2 = _getRun (2);
    assertEquals (ERunState.HANDED_OVER, aRun2.getState ());
    assertEquals ("sr-2", aRun2.getSendingReportID ());
  }

  @Test
  public void testReplacementWaitsForOlderGeneration ()
  {
    _createRun (1, true);
    _createRun (2, false);
    final RunWorker aWorker = _worker (new FakeReportHandOver (PROFILE, true));
    assertEquals ("generation 1 is in state CREATED", aWorker.getHandOverWaitReason (_getRun (2)));
    assertTrue (aWorker.processNextDueRun ());
    assertEquals (ERunState.CREATED, _getRun (2).getState ());
  }

  @Test
  public void testReplacementReleasedByOperator ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());

    _createRun (2, false);
    assertTrue (aWorker.processNextDueRun ());
    assertEquals (ERunState.CREATED, _getRun (2).getState ());

    // "Hand over anyway" makes the run due at once
    assertTrue (m_aRunMgr.setReleaseConfirmed (_getRun (2).getRunID (), "admin").isChanged ());
    assertFalse (m_aRunMgr.setReleaseConfirmed (_getRun (2).getRunID (), "admin").isChanged ());
    assertTrue (aWorker.processNextDueRun ());
    final CollectorRun aRun2 = _getRun (2);
    assertEquals (ERunState.HANDED_OVER, aRun2.getState ());
    assertEquals ("admin", aRun2.getReleaseConfirmedBy ());
    // Only for runs in state CREATED
    assertFalse (m_aRunMgr.setReleaseConfirmed (aRun2.getRunID (), "admin").isChanged ());
  }

  @Test
  public void testReplacementWithoutStatusQueryNeedsConfirmation ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());

    _createRun (2, false);
    assertEquals ("the delivery status of generation 1 is not tracked - an operator must confirm the hand-over",
                  aWorker.getHandOverWaitReason (_getRun (2)));
    // Waiting does not end on its own
    for (int i = 0; i < 3; ++i)
    {
      m_aClock.advance (Duration.ofHours (1));
      assertTrue (aWorker.processNextDueRun ());
      assertEquals (ERunState.CREATED, _getRun (2).getState ());
    }
    assertTrue (m_aRunMgr.setReleaseConfirmed (_getRun (2).getRunID (), "admin").isChanged ());
    assertTrue (aWorker.processNextDueRun ());
    assertEquals (ERunState.HANDED_OVER, _getRun (2).getState ());
  }

  @Test
  public void testNoGateAfterInvalidGeneration ()
  {
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
    final CollectorRun aClaimed = m_aRunMgr.claimNextDueRun (INSTANCE, LEASE, EnumSet.of (ERunState.PLANNED));
    assertTrue (m_aRunMgr.setReportStored (aClaimed.getRunID (), INSTANCE, ERunState.INVALID, "r1", 0, null, "invalid")
                         .isChanged ());
    _createRun (2, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    assertTrue (_worker (aHandOver).processNextDueRun ());
    assertEquals (ERunState.HANDED_OVER, _getRun (2).getState ());
  }

  @Test
  public void testSupersededGenerationIsNotQueried ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorker = _worker (aHandOver);
    assertTrue (aWorker.processNextDueRun ());
    _createRun (2, false);
    assertTrue (m_aRunMgr.setReleaseConfirmed (_getRun (2).getRunID (), "admin").isChanged ());
    assertTrue (aWorker.processNextDueRun ());

    m_aClock.advance (STATUS_INTERVAL);
    aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.IN_PROGRESS, "pending"));
    // Generation 1 ends its queries, generation 2 is queried
    assertEquals (2, aWorker.processAllDueRuns ());
    assertNull (_getRun (1).getNextAttemptDT ());
    assertNull (_getRun (1).getDeliveryStatus ());
    assertEquals (EReportDeliveryStatus.IN_PROGRESS, _getRun (2).getDeliveryStatus ());
    assertEquals (1, aHandOver.getQueriedMessageIDs ().size ());
    assertEquals (_getRun (2).getSbdhInstanceID (), aHandOver.getQueriedMessageIDs ().getFirstOrNull ());
  }

  @Test
  public void testReplacementIsRefusedAfterTheDeadline ()
  {
    _createRun (1, false);
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    assertTrue (_worker (aHandOver).processNextDueRun ());
    assertEquals (ERunState.HANDED_OVER, _getRun (1).getState ());

    // The replacement is built in time, but handed over only after the deadline
    _createRun (2, false);
    assertTrue (m_aRunMgr.setReleaseConfirmed (_getRun (2).getRunID (), "admin").isChanged ());
    m_aClock.advance (Duration.between (NOW, Instant.parse ("2026-12-16T00:00:00Z")));
    assertTrue (_worker (aHandOver).processNextDueRun ());

    final CollectorRun aRun = _getRun (2);
    assertEquals (ERunState.FAILED, aRun.getState ());
    assertTrue (aRun.getLastError ().startsWith ("The deadline passed"), aRun.getLastError ());
    assertNotNull (aRun.getCompletedDT ());
    assertEquals (1, aHandOver.getHandedOverMessageIDs ().size ());
  }

  @Test
  public void testFirstGenerationIsSentLate ()
  {
    _createRun (1, false);
    // One second after the deadline: sent anyway, but marked as late
    m_aClock.advance (Duration.between (NOW, Instant.parse ("2026-12-16T00:00:00Z")));
    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    assertTrue (_worker (aHandOver).processNextDueRun ());
    final CollectorRun aRun = _getRun (1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertTrue (RunPlanningHelper.isSentLate (aRun));
  }
}
