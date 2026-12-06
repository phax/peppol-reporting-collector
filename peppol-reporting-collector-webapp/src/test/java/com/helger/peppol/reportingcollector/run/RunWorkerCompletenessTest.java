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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * Test class for class {@link RunWorker}: the completeness check before the build (ADR 0011).
 *
 * @author Philip Helger
 */
public final class RunWorkerCompletenessTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  // Last submissions: one before the end of the period, one after
  private static final Instant BEFORE_PERIOD_END = Instant.parse ("2026-11-20T10:00:00Z");
  private static final Instant AFTER_PERIOD_END = Instant.parse ("2026-12-01T08:00:00Z");
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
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
  private ISourceManager m_aSourceMgr;
  private ScheduledExecutorService m_aHeartbeatExecutor;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (BEFORE_PERIOD_END);
    m_aTestDB = new TestDatabase (m_aClock);
    m_aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
    m_aSourceMgr = m_aTestDB.getDatabase ().getSourceMgr ();
    m_aHeartbeatExecutor = Executors.newSingleThreadScheduledExecutor ();

    // "early" submitted before the end of the period, "late" after it, "never" not at all
    assertNotNull (m_aSourceMgr.createSource ("early", "Early", "hash-early"));
    assertNotNull (m_aSourceMgr.createSource ("late", "Late", "hash-late"));
    assertNotNull (m_aSourceMgr.createSource ("never", "Never", "hash-never"));
    assertTrue (m_aSourceMgr.updateLastSubmission ("early", null).isChanged ());
    m_aClock.advance (Duration.between (BEFORE_PERIOD_END, AFTER_PERIOD_END));
    assertTrue (m_aSourceMgr.updateLastSubmission ("late", null).isChanged ());
    m_aClock.advance (Duration.between (AFTER_PERIOD_END, NOW));

    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD,
                                             EPeppolReportType.TSR_V10,
                                             1,
                                             true,
                                             CollectorRun.CREATED_BY_SCHEDULER).isChanged ());
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aHeartbeatExecutor.shutdownNow ();
    m_aTestDB.close ();
  }

  private RunWorker _worker (final boolean bBlock)
  {
    return new RunWorker (m_aRunMgr,
                          m_aSourceMgr,
                          VALID_CREATOR,
                          new FakeReportHandOver ("test-profile", false),
                          m_aHeartbeatExecutor,
                          m_aClock,
                          RunWorkerSettings.builder ()
                                           .instanceID ("instance-a")
                                           .completenessMaxSilence (Duration.ofDays (7))
                                           .completenessBlock (bBlock)
                                           .build ());
  }

  private CollectorRun _getRun ()
  {
    return m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1);
  }

  @Test
  public void testSilentSourcesAreRecordedAndTheReportIsBuilt ()
  {
    assertTrue (_worker (false).processNextDueRun ());
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    // "early" is silent for more than 7 days, "never" never submitted; "late" is fine
    final String sWarning = aRun.getCompletenessWarning ();
    assertNotNull (sWarning);
    assertTrue (sWarning.startsWith ("Silent sources (no submission for more than 7 days): "), sWarning);
    assertTrue (sWarning.contains ("'early' (last submission 2026-11-20 10:00 UTC)"), sWarning);
    assertTrue (sWarning.contains ("'never' (never submitted)"), sWarning);
    assertFalse (sWarning.contains ("'late'"), sWarning);
  }

  @Test
  public void testDisabledSourcesAreIgnored ()
  {
    assertTrue (m_aSourceMgr.updateSource ("early", "Early", false).isChanged ());
    assertTrue (m_aSourceMgr.updateSource ("never", "Never", false).isChanged ());
    assertTrue (_worker (true).processNextDueRun ());
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertNull (aRun.getCompletenessWarning ());
  }

  @Test
  public void testNoEnabledSource ()
  {
    for (final String sSourceID : new String [] { "early", "late", "never" })
      assertTrue (m_aSourceMgr.updateSource (sSourceID, sSourceID, false).isChanged ());
    assertTrue (_worker (true).processNextDueRun ());
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertEquals ("No source is enabled - the report contains no items", aRun.getCompletenessWarning ());
  }

  @Test
  public void testBlockUntilAllSourcesWereSeen ()
  {
    final RunWorker aWorker = _worker (true);
    assertTrue (aWorker.processNextDueRun ());
    CollectorRun aRun = _getRun ();
    assertEquals (ERunState.PLANNED, aRun.getState ());
    assertNull (aRun.getReportID ());
    // Waiting is no failed attempt
    assertEquals (0, aRun.getAttemptCount ());
    assertNull (aRun.getLastError ());
    assertNull (aRun.getLeaseOwner ());
    assertEquals (NOW.plus (RunWorker.GATE_RECHECK_DELAY), aRun.getNextAttemptDT ().toInstant ());
    String sWarning = aRun.getCompletenessWarning ();
    assertTrue (sWarning.startsWith ("The build waits: not every enabled source submitted after the end of the period: "),
                sWarning);
    assertTrue (sWarning.contains ("'early'"), sWarning);
    assertTrue (sWarning.contains ("'never'"), sWarning);
    // The silence warning follows on the next line
    assertTrue (sWarning.contains ("\nSilent sources"), sWarning);
    assertFalse (sWarning.contains ("reminds"), sWarning);

    // Not due before the recheck
    assertFalse (aWorker.processNextDueRun ());

    // Both sources submit
    assertTrue (m_aSourceMgr.updateLastSubmission ("early", null).isChanged ());
    assertTrue (m_aSourceMgr.updateLastSubmission ("never", null).isChanged ());
    m_aClock.advance (RunWorker.GATE_RECHECK_DELAY);
    assertTrue (aWorker.processNextDueRun ());
    aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertNull (aRun.getCompletenessWarning ());
  }

  @Test
  public void testBlockIsAnErrorFromDay11 ()
  {
    m_aClock.advance (Duration.between (NOW, Instant.parse ("2026-12-11T00:00:00Z")));
    final RunWorker aWorker = _worker (true);
    assertTrue (aWorker.processNextDueRun ());
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.PLANNED, aRun.getState ());
    final String sWarning = aRun.getCompletenessWarning ();
    assertTrue (sWarning.contains (" - OpenPeppol reminds about missing reports from day 11 and the deadline is the end of day 15 (UTC)"),
                sWarning);
    assertTrue (CompletenessHelper.isBlockAnError (aRun, aRun.getCreatedDT ().plusDays (8)));
    assertFalse (CompletenessHelper.isBlockAnError (aRun, aRun.getCreatedDT ()));
  }

  @Test
  public void testOperatorOverride ()
  {
    final RunWorker aWorker = _worker (true);
    assertTrue (aWorker.processNextDueRun ());
    assertEquals (ERunState.PLANNED, _getRun ().getState ());

    assertTrue (m_aRunMgr.setCompletenessOverride (_getRun ().getRunID (), "admin").isChanged ());
    // Only once
    assertFalse (m_aRunMgr.setCompletenessOverride (_getRun ().getRunID (), "admin").isChanged ());
    // Due at once
    assertTrue (aWorker.processNextDueRun ());
    final CollectorRun aRun = _getRun ();
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertEquals ("admin", aRun.getCompletenessOverrideBy ());
    // The silent sources stay on record
    assertTrue (aRun.getCompletenessWarning ().startsWith ("Silent sources"), aRun.getCompletenessWarning ());
    // Not possible after the build
    assertFalse (m_aRunMgr.setCompletenessOverride (aRun.getRunID (), "admin2").isChanged ());
  }
}
