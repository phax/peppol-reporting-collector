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
package com.helger.peppol.reportingcollector.db.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.base.state.EChange;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Test class for class {@link RunManagerJdbc}: idempotent creation and the lease claim (ADR 0010).
 * Every test gets its own database, because the claim considers all runs.
 *
 * @author Philip Helger
 */
public final class RunManagerJdbcTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final Duration LEASE = Duration.ofMinutes (10);
  private static final Set <ERunState> DUE_STATES = EnumSet.of (ERunState.PLANNED);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (Instant.parse ("2026-12-03T06:07:00Z"));
    m_aTestDB = new TestDatabase (m_aClock);
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  @Test
  public void testCreateIsIdempotent () throws Exception
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    assertEquals (EChange.CHANGED,
                  aMgr.createRunIfAbsent (PERIOD,
                                          EPeppolReportType.TSR_V10,
                                          1,
                                          false,
                                          CollectorRun.CREATED_BY_SCHEDULER));
    assertEquals (EChange.UNCHANGED, aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, true, "someone"));

    final CollectorRun aRun = aMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1);
    assertNotNull (aRun);
    assertEquals (ERunState.PLANNED, aRun.getState ());
    assertEquals (PERIOD, aRun.getPeriod ());
    assertEquals (CollectorRun.CREATED_BY_SCHEDULER, aRun.getCreatedBy ());
    assertEquals (Instant.parse ("2026-12-03T06:07:00Z"), aRun.getCreatedDT ().toInstant ());
    assertEquals (0, aRun.getAttemptCount ());
    assertNull (aRun.getLeaseOwner ());
    assertNull (aRun.getItemCount ());
    assertEquals (aRun.getRunID (), aMgr.getRunOfID (aRun.getRunID ()).getRunID ());

    // Several instances create the runs of the month at the same time: exactly one creates each
    final int nThreads = 4;
    final CountDownLatch aStart = new CountDownLatch (1);
    final ExecutorService aES = Executors.newFixedThreadPool (nThreads);
    try
    {
      final List <Future <EChange>> aFutures = new ArrayList <> ();
      for (int t = 0; t < nThreads; ++t)
      {
        final Callable <EChange> aTask = () -> {
          aStart.await ();
          return aMgr.createRunIfAbsent (PERIOD,
                                         EPeppolReportType.EUSR_V11,
                                         1,
                                         false,
                                         CollectorRun.CREATED_BY_SCHEDULER);
        };
        aFutures.add (aES.submit (aTask));
      }
      aStart.countDown ();
      int nCreated = 0;
      for (final Future <EChange> aFuture : aFutures)
        if (aFuture.get ().isChanged ())
          nCreated++;
      assertEquals (1, nCreated);
    }
    finally
    {
      aES.shutdownNow ();
    }
    assertEquals (2, aMgr.getAllRunsOfPeriod (PERIOD).size ());
  }

  @Test
  public void testLeaseClaim ()
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, CollectorRun.CREATED_BY_SCHEDULER);

    // Only runs in the requested states are due
    assertNull (aMgr.claimNextDueRun ("instance-a", LEASE, EnumSet.of (ERunState.CREATED)));

    final CollectorRun aClaimed = aMgr.claimNextDueRun ("instance-a", LEASE, DUE_STATES);
    assertNotNull (aClaimed);
    assertEquals ("instance-a", aClaimed.getLeaseOwner ());
    assertEquals (Instant.parse ("2026-12-03T06:17:00Z"), aClaimed.getLeaseUntil ().toInstant ());

    // Leased: nobody else gets it, and only the holder can extend or release it
    assertNull (aMgr.claimNextDueRun ("instance-b", LEASE, DUE_STATES));
    assertEquals (EChange.UNCHANGED, aMgr.extendLease (aClaimed.getRunID (), "instance-b", LEASE));
    assertEquals (EChange.UNCHANGED, aMgr.releaseLease (aClaimed.getRunID (), "instance-b"));
    m_aClock.advance (Duration.ofMinutes (5));
    assertEquals (EChange.CHANGED, aMgr.extendLease (aClaimed.getRunID (), "instance-a", LEASE));
    assertEquals (Instant.parse ("2026-12-03T06:22:00Z"),
                  aMgr.getRunOfID (aClaimed.getRunID ()).getLeaseUntil ().toInstant ());

    // The holder dies: once the lease expired, another instance takes over
    m_aClock.advance (Duration.ofMinutes (9));
    assertNull (aMgr.claimNextDueRun ("instance-b", LEASE, DUE_STATES));
    m_aClock.advance (Duration.ofMinutes (2));
    final CollectorRun aTakenOver = aMgr.claimNextDueRun ("instance-b", LEASE, DUE_STATES);
    assertNotNull (aTakenOver);
    assertEquals (aClaimed.getRunID (), aTakenOver.getRunID ());
    assertEquals ("instance-b", aTakenOver.getLeaseOwner ());
    // The lease of the first instance is lost
    assertEquals (EChange.UNCHANGED, aMgr.extendLease (aClaimed.getRunID (), "instance-a", LEASE));

    // Released: due again at once
    assertEquals (EChange.CHANGED, aMgr.releaseLease (aClaimed.getRunID (), "instance-b"));
    assertNull (aMgr.getRunOfID (aClaimed.getRunID ()).getLeaseOwner ());
    assertNotNull (aMgr.claimNextDueRun ("instance-c", LEASE, DUE_STATES));
  }

  @Test
  public void testParallelClaimsGetDifferentRuns () throws Exception
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    final int nRuns = 6;
    for (int i = 0; i < nRuns; ++i)
      aMgr.createRunIfAbsent (YearMonth.of (2026, 1 + i), EPeppolReportType.TSR_V10, 1, false, "test");

    // More instances than runs claim at the same time
    final int nThreads = 10;
    final CountDownLatch aStart = new CountDownLatch (1);
    final ExecutorService aES = Executors.newFixedThreadPool (nThreads);
    try
    {
      final List <Future <CollectorRun>> aFutures = new ArrayList <> ();
      for (int t = 0; t < nThreads; ++t)
      {
        final String sOwner = "instance-" + t;
        final Callable <CollectorRun> aTask = () -> {
          aStart.await ();
          return aMgr.claimNextDueRun (sOwner, LEASE, DUE_STATES);
        };
        aFutures.add (aES.submit (aTask));
      }
      aStart.countDown ();

      final Set <Long> aClaimedIDs = new HashSet <> ();
      int nNone = 0;
      for (final Future <CollectorRun> aFuture : aFutures)
      {
        final CollectorRun aRun = aFuture.get ();
        if (aRun == null)
          nNone++;
        else
        {
          // Every run is claimed by exactly one instance
          assertTrue (aClaimedIDs.add (Long.valueOf (aRun.getRunID ())), "Run " + aRun.getRunID () + " claimed twice");
          assertNotEquals (null, aRun.getLeaseOwner ());
        }
      }
      // A claim may miss a run that another instance took in the same moment, but no run is
      // claimed twice; the remaining runs are claimed by later rounds
      assertTrue (aClaimedIDs.size () + nNone == nThreads);
    }
    finally
    {
      aES.shutdownNow ();
    }

    // Later rounds claim the rest, exactly once each
    while (aMgr.claimNextDueRun ("instance-late", LEASE, DUE_STATES) != null)
    {}
    for (int i = 0; i < nRuns; ++i)
      assertNotNull (aMgr.getRun (YearMonth.of (2026, 1 + i), EPeppolReportType.TSR_V10, 1).getLeaseOwner ());
  }

  @Test
  public void testReportStored ()
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, CollectorRun.CREATED_BY_SCHEDULER);
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.EUSR_V11, 1, false, CollectorRun.CREATED_BY_SCHEDULER);
    final OffsetDateTime aItemsUntil = OffsetDateTime.parse ("2026-12-02T23:00:00.123Z");

    // Only the lease holder writes the result
    final CollectorRun aTSR = aMgr.claimNextDueRun ("instance-a", LEASE, DUE_STATES);
    assertEquals (EPeppolReportType.TSR_V10, aTSR.getReportType ());
    assertEquals (EChange.UNCHANGED,
                  aMgr.setReportStored (aTSR.getRunID (), "instance-b", ERunState.CREATED, "17", 5, aItemsUntil, null));
    assertEquals (EChange.CHANGED,
                  aMgr.setReportStored (aTSR.getRunID (), "instance-a", ERunState.CREATED, "17", 5, aItemsUntil, null));
    CollectorRun aRun = aMgr.getRunOfID (aTSR.getRunID ());
    assertEquals (ERunState.CREATED, aRun.getState ());
    assertEquals ("17", aRun.getReportID ());
    assertEquals (Integer.valueOf (5), aRun.getItemCount ());
    assertEquals (aItemsUntil.toInstant (), aRun.getItemsUntilDT ().toInstant ());
    assertNull (aRun.getLeaseOwner ());
    assertNull (aRun.getLeaseUntil ());
    assertNull (aRun.getLastError ());
    // CREATED is not final
    assertNull (aRun.getCompletedDT ());
    // Only once: the run is not PLANNED any more
    assertEquals (EChange.UNCHANGED,
                  aMgr.setReportStored (aTSR.getRunID (), "instance-a", ERunState.CREATED, "18", 5, aItemsUntil, null));

    // INVALID is final and keeps the errors; a period without items has no cut-off
    final CollectorRun aEUSR = aMgr.claimNextDueRun ("instance-a", LEASE, DUE_STATES);
    assertEquals (EPeppolReportType.EUSR_V11, aEUSR.getReportType ());
    assertEquals (EChange.CHANGED,
                  aMgr.setReportStored (aEUSR.getRunID (),
                                        "instance-a",
                                        ERunState.INVALID,
                                        "19",
                                        0,
                                        null,
                                        "Schematron error"));
    aRun = aMgr.getRunOfID (aEUSR.getRunID ());
    assertEquals (ERunState.INVALID, aRun.getState ());
    assertEquals ("Schematron error", aRun.getLastError ());
    assertEquals (Integer.valueOf (0), aRun.getItemCount ());
    assertNull (aRun.getItemsUntilDT ());
    assertEquals (Instant.parse ("2026-12-03T06:07:00Z"), aRun.getCompletedDT ().toInstant ());
  }

  @Test
  public void testStepFailed ()
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, CollectorRun.CREATED_BY_SCHEDULER);

    final CollectorRun aClaimed = aMgr.claimNextDueRun ("instance-a", LEASE, DUE_STATES);
    assertEquals (EChange.UNCHANGED,
                  aMgr.setStepFailed (aClaimed.getRunID (), "instance-b", "Boom", Duration.ofMinutes (2)));
    assertEquals (EChange.CHANGED,
                  aMgr.setStepFailed (aClaimed.getRunID (), "instance-a", "Boom", Duration.ofMinutes (2)));
    CollectorRun aRun = aMgr.getRunOfID (aClaimed.getRunID ());
    assertEquals (ERunState.PLANNED, aRun.getState ());
    assertEquals (1, aRun.getAttemptCount ());
    assertEquals ("Boom", aRun.getLastError ());
    assertEquals (Instant.parse ("2026-12-03T06:09:00Z"), aRun.getNextAttemptDT ().toInstant ());
    assertNull (aRun.getLeaseOwner ());

    // Not due before the next attempt, although the lease is released
    m_aClock.advance (Duration.ofSeconds (119));
    assertNull (aMgr.claimNextDueRun ("instance-b", LEASE, DUE_STATES));
    m_aClock.advance (Duration.ofSeconds (1));
    final CollectorRun aRetried = aMgr.claimNextDueRun ("instance-b", LEASE, DUE_STATES);
    assertNotNull (aRetried);
    assertEquals (EChange.CHANGED,
                  aMgr.setStepFailed (aRetried.getRunID (), "instance-b", "Boom again", Duration.ofMinutes (4)));
    aRun = aMgr.getRunOfID (aClaimed.getRunID ());
    assertEquals (2, aRun.getAttemptCount ());
    assertEquals ("Boom again", aRun.getLastError ());

    // A successful step resets the error and the next attempt, but keeps the count
    m_aClock.advance (Duration.ofMinutes (4));
    final CollectorRun aThird = aMgr.claimNextDueRun ("instance-a", LEASE, DUE_STATES);
    assertEquals (EChange.CHANGED,
                  aMgr.setReportStored (aThird.getRunID (), "instance-a", ERunState.CREATED, "1", 0, null, null));
    aRun = aMgr.getRunOfID (aClaimed.getRunID ());
    assertEquals (2, aRun.getAttemptCount ());
    assertNull (aRun.getLastError ());
    assertNull (aRun.getNextAttemptDT ());
  }

  @Test
  public void testGetAllRuns ()
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    aMgr.createRunIfAbsent (YearMonth.of (2026, 10),
                            EPeppolReportType.TSR_V10,
                            1,
                            false,
                            CollectorRun.CREATED_BY_SCHEDULER);
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, CollectorRun.CREATED_BY_SCHEDULER);
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 2, false, "admin");
    aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.EUSR_V11, 1, false, CollectorRun.CREATED_BY_SCHEDULER);

    final List <CollectorRun> aRuns = aMgr.getAllRuns (10);
    assertEquals (4, aRuns.size ());
    // Newest period first; "eusr11" before "tsr10"; newest generation first
    assertEquals (EPeppolReportType.EUSR_V11, aRuns.get (0).getReportType ());
    assertEquals (2, aRuns.get (1).getGeneration ());
    assertEquals (1, aRuns.get (2).getGeneration ());
    assertEquals (YearMonth.of (2026, 10), aRuns.get (3).getPeriod ());
    assertEquals (2, aMgr.getAllRuns (2).size ());
  }

  @Test
  public void testHoldAndFailed ()
  {
    final IRunManager aMgr = m_aTestDB.getDatabase ().getRunMgr ();
    assertTrue (aMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
    final long nID = aMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1).getRunID ();

    // Hold and release in PLANNED, each only once
    assertTrue (aMgr.setHold (nID, true).isChanged ());
    assertFalse (aMgr.setHold (nID, true).isChanged ());
    assertTrue (aMgr.getRunOfID (nID).isHold ());
    assertTrue (aMgr.setHold (nID, false).isChanged ());
    assertFalse (aMgr.getRunOfID (nID).isHold ());

    // FAILED needs the lease and state CREATED
    assertNotNull (aMgr.claimNextDueRun ("a", LEASE, DUE_STATES));
    assertTrue (aMgr.setFailed (nID, "a", "error").isUnchanged ());
    assertTrue (aMgr.setReportStored (nID, "a", ERunState.CREATED, "report", 0, null, null).isChanged ());
    assertTrue (aMgr.setHold (nID, true).isChanged ());
    assertTrue (aMgr.setHold (nID, false).isChanged ());
    assertNotNull (aMgr.claimNextDueRun ("a", LEASE, EnumSet.of (ERunState.CREATED)));
    assertTrue (aMgr.setFailed (nID, "b", "error").isUnchanged ());
    assertTrue (aMgr.setFailed (nID, "a", "deadline passed").isChanged ());

    final CollectorRun aRun = aMgr.getRunOfID (nID);
    assertEquals (ERunState.FAILED, aRun.getState ());
    assertEquals ("deadline passed", aRun.getLastError ());
    assertNotNull (aRun.getCompletedDT ());
    assertNull (aRun.getLeaseOwner ());
    // Not in a final state
    assertTrue (aMgr.setHold (nID, true).isUnchanged ());
  }
}
