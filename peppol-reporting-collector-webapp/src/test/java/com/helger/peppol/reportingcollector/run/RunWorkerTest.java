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
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;
import com.helger.peppol.reportingsupport.domain.PeppolReportData;

/**
 * Test class for class {@link RunWorker}: every outcome of the report creation leads to the right
 * state.
 *
 * @author Philip Helger
 */
public final class RunWorkerTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final Duration LEASE = Duration.ofMinutes (10);
  private static final String INSTANCE = "instance-a";
  private static final Duration STATUS_INTERVAL = Duration.ofMinutes (15);
  private static final Duration STATUS_MAX_AGE = Duration.ofDays (30);
  private static final String PROFILE = "test-profile";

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
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD,
                                             EPeppolReportType.TSR_V10,
                                             1,
                                             false,
                                             CollectorRun.CREATED_BY_SCHEDULER).isChanged ());
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aHeartbeatExecutor.shutdownNow ();
    m_aTestDB.close ();
  }

  private CollectorRun _getRun ()
  {
    return m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1);
  }

  private RunWorker _worker (final IReportCreator aCreator, final IReportHandOver aHandOver)
  {
    return new RunWorker (m_aRunMgr,
                          m_aTestDB.getDatabase ().getSourceMgr (),
                          aCreator,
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

  private RunWorker _worker (final IReportCreator aCreator)
  {
    // The hand-over must not happen
    return _worker (aCreator, new FakeReportHandOver (PROFILE, true));
  }

  private void _processWith (final IReportCreator aCreator)
  {
    assertTrue (_worker (aCreator).processNextDueRun ());
  }

  @Test
  public void testRetryDelay ()
  {
    assertEquals (Duration.ofMinutes (1), RunWorker.getRetryDelay (0));
    assertEquals (Duration.ofMinutes (2), RunWorker.getRetryDelay (1));
    assertEquals (Duration.ofMinutes (32), RunWorker.getRetryDelay (5));
    assertEquals (Duration.ofHours (1), RunWorker.getRetryDelay (6));
    assertEquals (Duration.ofHours (1), RunWorker.getRetryDelay (Integer.MAX_VALUE));
  }

  @Test
  public void testValidReportCreatesRun ()
  {
    assertNotNull (m_aTestDB.getDatabase ().getSourceMgr ().createSource ("src", "src", "hash"));
    assertNotNull (m_aTestDB.getDatabase ()
                            .getItemMgr ()
                            .storeItems ("src", VariedTestItems.createCollectorItems (PERIOD, 20, "i")));
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.EUSR_V11, 1, true, "admin").isChanged ());

    final FakeReportHandOver aHandOver = new FakeReportHandOver (PROFILE, false).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorker = _worker (new ReportCreator (m_aTestDB.getDatabase ().getItemMgr (),
                                                          m_aTestDB.getDatabase ().getReportStorage (),
                                                          "POP000123"),
                                       aHandOver);
    // Two reports created, TSR handed over; EUSR is held
    assertEquals (3, aWorker.processAllDueRuns ());
    // Nothing is due any more
    assertEquals (0, aWorker.processAllDueRuns ());
    assertEquals (1, aHandOver.getHandedOverMessageIDs ().size ());

    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      final CollectorRun aRun = m_aRunMgr.getRun (PERIOD, eReportType, 1);
      // Hold stops at CREATED
      assertEquals (eReportType == EPeppolReportType.TSR_V10 ? ERunState.HANDED_OVER : ERunState.CREATED,
                    aRun.getState (),
                    aRun.toString ());
      assertEquals (Integer.valueOf (20), aRun.getItemCount ());
      assertEquals (NOW, aRun.getItemsUntilDT ().toInstant ());
      assertNull (aRun.getLeaseOwner ());
      assertNull (aRun.getLastError ());
      assertEquals (0, aRun.getAttemptCount ());
      final PeppolReportData aReport = m_aTestDB.getDatabase ()
                                                .getReportStorage ()
                                                .getPeppolReport (aRun.getReportID ());
      assertNotNull (aReport);
      assertEquals (eReportType, aReport.getReportType ());
      assertTrue (aReport.isReportValid ());
    }
  }

  @Test
  public void testInvalidReportIsFinal ()
  {
    _processWith ((p, t) -> new ReportCreationResult (new PeppolReportStoringResult (
                                                                                     EPeppolReportStoringState.INVALID_STORED,
                                                                                     "42"),
                                                      3,
                                                      null,
                                                      "TSR Schematron error: something"));
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.INVALID, aRun.getState ());
    assertEquals ("42", aRun.getReportID ());
    assertEquals (Integer.valueOf (3), aRun.getItemCount ());
    assertEquals ("The report is invalid and is never sent\nTSR Schematron error: something", aRun.getLastError ());
    assertNotNull (aRun.getCompletedDT ());
    assertNull (aRun.getLeaseOwner ());
    // Never claimed again
    m_aClock.advance (Duration.ofDays (1));
    assertFalse (_worker ((p, t) -> { throw new IllegalStateException ("Must not be called"); }).processNextDueRun ());
  }

  private void _assertStepFailed (final int nAttemptCount, final String sError, final Duration aDelay)
  {
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.PLANNED, aRun.getState ());
    assertEquals (nAttemptCount, aRun.getAttemptCount ());
    assertEquals (sError, aRun.getLastError ());
    assertEquals (m_aClock.instant ().plus (aDelay), aRun.getNextAttemptDT ().toInstant ());
    assertNull (aRun.getLeaseOwner ());
    assertNull (aRun.getReportID ());
  }

  @Test
  public void testFailuresAreRetriedWithBackOff ()
  {
    // Not serialised
    _processWith ((p, t) -> new ReportCreationResult (new PeppolReportStoringResult (
                                                                                     EPeppolReportStoringState.SERIALISATION_FAILED,
                                                                                     null),
                                                      3,
                                                      null,
                                                      "Failed to serialise TSR 2026-11 to XML"));
    _assertStepFailed (1,
                       "The report could not be serialised\nFailed to serialise TSR 2026-11 to XML",
                       Duration.ofMinutes (1));

    // Not due before the back-off ends
    assertFalse (_worker ((p, t) -> { throw new IllegalStateException ("Must not be called"); }).processNextDueRun ());

    // Not stored
    m_aClock.advance (Duration.ofMinutes (1));
    _processWith ((p, t) -> new ReportCreationResult (new PeppolReportStoringResult (
                                                                                     EPeppolReportStoringState.STORAGE_FAILED,
                                                                                     null), 3, null, null));
    _assertStepFailed (2, "The report could not be stored", Duration.ofMinutes (2));

    // The items cannot be read
    m_aClock.advance (Duration.ofMinutes (2));
    _processWith ((p, t) -> { throw new IllegalStateException ("Database down"); });
    _assertStepFailed (3, "Failed to create the report: Database down", Duration.ofMinutes (4));

    // Finally it works
    m_aClock.advance (Duration.ofMinutes (4));
    _processWith ((p, t) -> new ReportCreationResult (new PeppolReportStoringResult (
                                                                                     EPeppolReportStoringState.VALID_STORED,
                                                                                     "7"),
                                                      3,
                                                      OffsetDateTime.parse ("2026-12-01T00:00:00Z"),
                                                      null));
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertEquals ("7", aRun.getReportID ());
    assertEquals (3, aRun.getAttemptCount ());
    assertNull (aRun.getLastError ());
    assertNull (aRun.getNextAttemptDT ());
    assertNull (aRun.getCompletedDT ());
  }

  @Test
  public void testLostLeaseDoesNotWrite ()
  {
    // The creation takes longer than the lease, and another instance takes the run over meanwhile
    _processWith ((p, t) -> {
      m_aClock.advance (LEASE.plusSeconds (1));
      assertNotNull (m_aRunMgr.claimNextDueRun ("instance-b", LEASE, EnumSet.of (ERunState.PLANNED)));
      return new ReportCreationResult (new PeppolReportStoringResult (EPeppolReportStoringState.VALID_STORED, "8"),
                                       0,
                                       null,
                                       null);
    });
    CollectorRun aRun = _getRun ();
    assertEquals (ERunState.PLANNED, aRun.getState ());
    assertEquals ("instance-b", aRun.getLeaseOwner ());
    assertNull (aRun.getReportID ());

    // The same for a failure
    m_aClock.advance (LEASE.plusSeconds (1));
    _processWith ((p, t) -> {
      m_aClock.advance (LEASE.plusSeconds (1));
      assertNotNull (m_aRunMgr.claimNextDueRun ("instance-b", LEASE, EnumSet.of (ERunState.PLANNED)));
      throw new IllegalStateException ("Too slow");
    });
    aRun = _getRun ();
    assertEquals (0, aRun.getAttemptCount ());
    assertNull (aRun.getLastError ());
    assertEquals ("instance-b", aRun.getLeaseOwner ());
  }
}
