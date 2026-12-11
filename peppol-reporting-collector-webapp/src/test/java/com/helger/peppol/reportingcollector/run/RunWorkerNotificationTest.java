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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.notification.RecordingHandler;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * Test class for class {@link RunWorker} and {@link MonthlyRunTrigger}: the calls of the
 * notification and lifecycle handlers (ADR 0016).
 *
 * @author Philip Helger
 */
public final class RunWorkerNotificationTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final Instant AFTER_DEADLINE = Instant.parse ("2026-12-16T00:00:00Z");
  private static final String PROFILE = "test-profile";
  private static final String RUN_1 = "tsr10 2026-11 1";
  private static final IReportCreator VALID_CREATOR = (p,
                                                       t) -> new ReportCreationResult (new PeppolReportStoringResult (EPeppolReportStoringState.VALID_STORED,
                                                                                                                      "report-" +
                                                                                                                                                              t.getID ()),
                                                                                       3,
                                                                                       null,
                                                                                       null);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;
  private IRunManager m_aRunMgr;
  private ISourceManager m_aSourceMgr;
  private ScheduledExecutorService m_aHeartbeatExecutor;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (NOW);
    m_aTestDB = new TestDatabase (m_aClock);
    m_aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
    m_aSourceMgr = m_aTestDB.getDatabase ().getSourceMgr ();
    m_aHeartbeatExecutor = Executors.newSingleThreadScheduledExecutor ();
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aHeartbeatExecutor.shutdownNow ();
    m_aTestDB.close ();
  }

  private RunWorker _worker (final IReportCreator aCreator, final IReportHandOver aHandOver, final boolean bBlock)
  {
    return new RunWorker (m_aRunMgr,
                          m_aSourceMgr,
                          aCreator,
                          aHandOver,
                          m_aHeartbeatExecutor,
                          m_aClock,
                          RunWorkerSettings.builder ()
                                           .instanceID ("instance-a")
                                           .completenessBlock (bBlock)
                                           .sendingAlertAfter (2)
                                           .build ());
  }

  private void _createRun (final int nGeneration)
  {
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, nGeneration, false, "admin")
                         .isChanged ());
  }

  @Test
  public void testRegularCycle ()
  {
    // One confirmed and one unconfirmed source
    assertNotNull (m_aSourceMgr.createSource ("confirmed", "C", "hash-c"));
    assertTrue (m_aSourceMgr.confirmOwnReportingOff ("confirmed", "admin").isChanged ());
    assertNotNull (m_aSourceMgr.createSource ("unconfirmed", "U", "hash-u"));

    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      // The monthly trigger creates both runs
      m_aClock.advance (Duration.ofMinutes (1));
      assertEquals (2, new MonthlyRunTrigger (m_aRunMgr, m_aClock, 3, 6, 7, ZoneOffset.UTC, false).createDueRuns ());
      assertEquals ("[onRunCreated tsr10 2026-11 1 scheduler, onRunCreated eusr11 2026-11 1 scheduler]",
                    aHandler.getEvents ("onRunCreated").toString ());
      // Only TSR is processed here
      assertTrue (m_aRunMgr.setHold (m_aRunMgr.getRun (PERIOD, EPeppolReportType.EUSR_V11, 1).getRunID (), true)
                           .isChanged ());

      final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, true).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
      final RunWorker aWorker = _worker (VALID_CREATOR, aHandOver, false);
      // Build both, hand over TSR
      while (aWorker.processNextDueRun ())
      {}
      assertEquals ("[onReportCreated " + RUN_1 + " report-tsr10 3]", aHandler.getEvents ("onReportCreated tsr10").toString ());
      assertEquals ("[onSourceChecklistNotConfirmed unconfirmed " + RUN_1 + "]",
                    aHandler.getEvents ("onSourceChecklistNotConfirmed unconfirmed tsr10").toString ());
      assertTrue (aHandler.getEvents ("onSourceChecklistNotConfirmed confirmed").isEmpty ());
      assertEquals ("[onRunHandedOver " + RUN_1 + " " + PROFILE + "]", aHandler.getEvents ("onRunHandedOver").toString ());
      assertTrue (aHandler.getEvents ("onRunSentLate").isEmpty ());

      // The delivery failed
      m_aClock.advance (Duration.ofHours (1));
      aHandOver.setStatus (new ReportDeliveryStatus (EReportDeliveryStatus.FAILED, "permanently_failed"));
      assertTrue (aWorker.processNextStatusQuery ());
      assertEquals ("[onDeliveryStatusChanged " + RUN_1 + " FAILED]", aHandler.getEvents ("onDeliveryStatusChanged").toString ());
      assertEquals ("[onDeliveryFailed " + RUN_1 + " permanently_failed]", aHandler.getEvents ("onDeliveryFailed").toString ());
    }
  }

  @Test
  public void testInvalid ()
  {
    _createRun (1);
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      assertTrue (_worker ((p, t) -> new ReportCreationResult (new PeppolReportStoringResult (EPeppolReportStoringState.INVALID_STORED,
                                                                                               "42"),
                                                               0,
                                                               null,
                                                               "Schematron error"),
                           new FakeReportHandOver (PROFILE, false),
                           false).processNextDueRun ());
      assertEquals ("[onRunInvalid " + RUN_1 + "]", aHandler.getEvents ().toString ());
    }
  }

  @Test
  public void testHandOverFailingOnce ()
  {
    _createRun (1);
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      final RunWorker aWorker = _worker (VALID_CREATOR,
                                         new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.notHandedOver ("down")),
                                         false);
      assertTrue (aWorker.processNextDueRun ());
      for (int i = 0; i < 3; ++i)
      {
        assertTrue (aWorker.processNextDueRun ());
        m_aClock.advance (RunWorker.RETRY_DELAY_MAX);
      }
      assertEquals (3, m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1).getAttemptCount ());
      assertEquals ("[onHandOverFailing " + RUN_1 + " 2]", aHandler.getEvents ("onHandOverFailing").toString ());
    }
  }

  @Test
  public void testSentLate ()
  {
    _createRun (1);
    m_aClock.advance (Duration.between (NOW, AFTER_DEADLINE));
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      final RunWorker aWorker = _worker (VALID_CREATOR,
                                         new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr")),
                                         false);
      assertTrue (aWorker.processNextDueRun ());
      assertTrue (aWorker.processNextDueRun ());
      assertEquals ("[onRunSentLate " + RUN_1 + " 2026-12-16T00:00Z]", aHandler.getEvents ("onRunSentLate").toString ());
    }
  }

  @Test
  public void testReplacementFailsAfterDeadline ()
  {
    _createRun (1);
    final RunWorker aWorker = _worker (VALID_CREATOR,
                                       new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr")),
                                       false);
    assertTrue (aWorker.processNextDueRun ());
    assertTrue (aWorker.processNextDueRun ());
    assertEquals (ERunState.HANDED_OVER, m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1).getState ());

    _createRun (2);
    assertTrue (aWorker.processNextDueRun ());
    m_aClock.advance (Duration.between (NOW, AFTER_DEADLINE));
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      assertTrue (aWorker.processNextDueRun ());
      final CollectorRun aRun2 = m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 2);
      assertEquals (ERunState.FAILED, aRun2.getState ());
      assertEquals ("[onRunFailed tsr10 2026-11 2]", aHandler.getEvents ().toString ());
    }
  }

  @Test
  public void testBuildBlockedFromDay11 ()
  {
    assertNotNull (m_aSourceMgr.createSource ("never", "Never", "hash-never"));
    assertTrue (m_aSourceMgr.confirmOwnReportingOff ("never", "admin").isChanged ());
    _createRun (1);
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      final RunWorker aWorker = _worker (VALID_CREATOR, new FakeReportHandOver (PROFILE, false), true);
      // Blocked, but only a warning before day 11
      assertTrue (aWorker.processNextDueRun ());
      assertEquals (ERunState.PLANNED, m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1).getState ());
      assertTrue (aHandler.getEvents ().isEmpty ());

      // Day 11: an error, notified once
      m_aClock.advance (Duration.between (NOW, Instant.parse ("2026-12-11T00:00:00Z")));
      assertTrue (aWorker.processNextDueRun ());
      m_aClock.advance (RunWorker.GATE_RECHECK_DELAY);
      assertTrue (aWorker.processNextDueRun ());
      assertEquals ("[onRunBuildBlocked " + RUN_1 + "]", aHandler.getEvents ().toString ());
    }
  }
}
