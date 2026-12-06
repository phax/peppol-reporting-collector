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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.base.concurrent.ThreadHelper;
import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * Test class for class {@link RunWorker}: several instances on one database (ADR 0010). Each run is
 * processed exactly once, an instance that dies hands its runs over when the lease expires, and a
 * step longer than the lease keeps its run thanks to the heartbeat.
 *
 * @author Philip Helger
 */
public final class RunWorkerHATest
{
  private static final YearMonth FIRST_PERIOD = YearMonth.of (2025, 12);
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final Duration LEASE = Duration.ofMinutes (10);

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
    m_aHeartbeatExecutor = Executors.newScheduledThreadPool (2);
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aHeartbeatExecutor.shutdownNow ();
    m_aTestDB.close ();
  }

  private static IReportCreator _creator (final ConcurrentHashMap <String, AtomicInteger> aCalls)
  {
    return (p, t) -> {
      aCalls.computeIfAbsent (p + " " + t.getID (), k -> new AtomicInteger ()).incrementAndGet ();
      // Give the other instance a chance to interfere
      ThreadHelper.sleep (Duration.ofMillis (5));
      return new ReportCreationResult (new PeppolReportStoringResult (EPeppolReportStoringState.VALID_STORED,
                                                                      "report-" + p + "-" + t.getID ()),
                                       0,
                                       null,
                                       null);
    };
  }

  private RunWorker _worker (final String sInstanceID,
                             final IReportCreator aCreator,
                             final IReportHandOver aHandOver,
                             final Duration aLease)
  {
    return new RunWorker (m_aRunMgr,
                          m_aTestDB.getDatabase ().getSourceMgr (),
                          aCreator,
                          aHandOver,
                          m_aHeartbeatExecutor,
                          m_aClock,
                          RunWorkerSettings.builder ().instanceID (sInstanceID).lease (aLease).build ());
  }

  @Test
  public void testTwoInstancesProcessEachRunExactlyOnce () throws Exception
  {
    // 12 periods with TSR and EUSR
    final int nPeriods = 12;
    for (int i = 0; i < nPeriods; ++i)
      for (final EPeppolReportType eReportType : EPeppolReportType.values ())
        assertTrue (m_aRunMgr.createRunIfAbsent (FIRST_PERIOD.plusMonths (i),
                                                 eReportType,
                                                 1,
                                                 false,
                                                 CollectorRun.CREATED_BY_SCHEDULER).isChanged ());
    final int nRuns = nPeriods * EPeppolReportType.values ().length;

    final ConcurrentHashMap <String, AtomicInteger> aCreatorCalls = new ConcurrentHashMap <> ();
    final ConcurrentHashMap <String, AtomicInteger> aHandOverCalls = new ConcurrentHashMap <> ();
    final ExecutorService aInstances = Executors.newFixedThreadPool (2);
    try
    {
      final ICommonsSet <Future <Integer>> aResults = new CommonsHashSet <> ();
      for (final String sInstanceID : new String [] { "instance-a", "instance-b" })
      {
        // Each instance has its own hand-over, used by one thread only
        final FakeReportHandOver aHandOver = new FakeReportHandOver ("test-profile", false).setHandOver (x -> {
          aHandOverCalls.computeIfAbsent (Long.toString (x.getRunID ()), k -> new AtomicInteger ())
                        .incrementAndGet ();
          return ReportHandOverResult.handedOver ("sr-" + x.getRunID ());
        });
        final RunWorker aWorker = _worker (sInstanceID, _creator (aCreatorCalls), aHandOver, LEASE);
        aResults.add (aInstances.submit ( () -> {
          int nTotal = 0;
          int nProcessed;
          while ((nProcessed = aWorker.processAllDueRuns ()) > 0)
            nTotal += nProcessed;
          return Integer.valueOf (nTotal);
        }));
      }
      int nTotal = 0;
      for (final Future <Integer> aResult : aResults)
        nTotal += aResult.get (2, TimeUnit.MINUTES).intValue ();
      // Two steps per run: build and hand-over
      assertEquals (2 * nRuns, nTotal);
    }
    finally
    {
      aInstances.shutdownNow ();
    }

    assertEquals (nRuns, aCreatorCalls.size ());
    for (final AtomicInteger aCalls : aCreatorCalls.values ())
      assertEquals (1, aCalls.get ());
    assertEquals (nRuns, aHandOverCalls.size ());
    for (final AtomicInteger aCalls : aHandOverCalls.values ())
      assertEquals (1, aCalls.get ());
    for (final CollectorRun aRun : m_aRunMgr.getAllRuns (100))
    {
      assertEquals (ERunState.HANDED_OVER, aRun.getState ());
      assertNull (aRun.getLeaseOwner ());
      assertEquals (0, aRun.getAttemptCount ());
    }
  }

  @Test
  public void testDeadInstanceHandsTheRunOver ()
  {
    final YearMonth aPeriod = YearMonth.of (2026, 11);
    assertTrue (m_aRunMgr.createRunIfAbsent (aPeriod, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
    final ConcurrentHashMap <String, AtomicInteger> aCreatorCalls = new ConcurrentHashMap <> ();
    final FakeReportHandOver aHandOverB = new FakeReportHandOver ("test-profile", false).setHandOver (x -> ReportHandOverResult.handedOver ("sr"));
    final RunWorker aWorkerB = _worker ("instance-b", _creator (aCreatorCalls), aHandOverB, LEASE);

    // Instance A claims the run and dies during the build
    assertNotNull (m_aRunMgr.claimNextDueRun ("instance-a", LEASE, EnumSet.of (ERunState.PLANNED)));
    assertFalse (aWorkerB.processNextDueRun ());
    m_aClock.advance (LEASE);
    assertFalse (aWorkerB.processNextDueRun ());
    m_aClock.advance (Duration.ofSeconds (1));
    assertTrue (aWorkerB.processNextDueRun ());
    assertEquals (ERunState.CREATED, m_aRunMgr.getRun (aPeriod, EPeppolReportType.TSR_V10, 1).getState ());

    // Instance A claims it again, stores the message ID and dies before the AP answers
    final CollectorRun aClaimed = m_aRunMgr.claimNextDueRun ("instance-a", LEASE, EnumSet.of (ERunState.CREATED));
    assertNotNull (aClaimed);
    assertTrue (m_aRunMgr.setSubmitting (aClaimed.getRunID (), "instance-a", "msg-a", "test-profile").isChanged ());
    assertFalse (aWorkerB.processNextDueRun ());
    m_aClock.advance (LEASE.plusSeconds (1));
    assertTrue (aWorkerB.processNextDueRun ());

    final CollectorRun aRun = m_aRunMgr.getRun (aPeriod, EPeppolReportType.TSR_V10, 1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    // The same message ID as instance A
    assertEquals ("msg-a", aRun.getSbdhInstanceID ());
    assertEquals (1, aHandOverB.getHandedOverMessageIDs ().size ());
    assertEquals ("msg-a", aHandOverB.getHandedOverMessageIDs ().getFirstOrNull ());
  }

  @Test
  public void testBlockingSendLongerThanTheLeaseKeepsTheLease ()
  {
    final YearMonth aPeriod = YearMonth.of (2026, 11);
    assertTrue (m_aRunMgr.createRunIfAbsent (aPeriod, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
    // A short lease: the heartbeat runs every 100 ms
    final Duration aLease = Duration.ofMillis (300);
    final ConcurrentHashMap <String, AtomicInteger> aCreatorCalls = new ConcurrentHashMap <> ();
    // Instance B must never hand over
    final RunWorker aWorkerB = _worker ("instance-b",
                                        _creator (aCreatorCalls),
                                        new FakeReportHandOver ("test-profile", false),
                                        aLease);
    final Wrapper <Boolean> aClaimedByB = new Wrapper <> ();
    final FakeReportHandOver aHandOverA = new FakeReportHandOver ("test-profile", false).setHandOver (x -> {
      // The send blocks for much longer than the lease
      m_aClock.advance (Duration.ofSeconds (10));
      // Real time for some heartbeats
      ThreadHelper.sleep (Duration.ofMillis (500));
      aClaimedByB.set (Boolean.valueOf (aWorkerB.processNextDueRun ()));
      return ReportHandOverResult.handedOver ("sr");
    });
    final RunWorker aWorkerA = _worker ("instance-a", _creator (aCreatorCalls), aHandOverA, aLease);

    // Build, then the blocking hand-over
    assertTrue (aWorkerA.processNextDueRun ());
    assertTrue (aWorkerA.processNextDueRun ());

    assertEquals (Boolean.FALSE, aClaimedByB.get ());
    final CollectorRun aRun = m_aRunMgr.getRun (aPeriod, EPeppolReportType.TSR_V10, 1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertNull (aRun.getLeaseOwner ());
    assertEquals (1, aHandOverA.getHandedOverMessageIDs ().size ());
  }

  @Test
  public void testLostLeaseResultIsNotWritten ()
  {
    final YearMonth aPeriod = YearMonth.of (2026, 11);
    assertTrue (m_aRunMgr.createRunIfAbsent (aPeriod, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
    // The first heartbeat comes after 20 seconds, long after instance B took the run over
    final Duration aLease = Duration.ofMinutes (1);
    final ConcurrentHashMap <String, AtomicInteger> aCreatorCalls = new ConcurrentHashMap <> ();
    final FakeReportHandOver aHandOverB = new FakeReportHandOver ("test-profile", false).setHandOver (x -> ReportHandOverResult.handedOver ("sr-b"));
    final RunWorker aWorkerB = _worker ("instance-b", _creator (aCreatorCalls), aHandOverB, aLease);
    final FakeReportHandOver aHandOverA = new FakeReportHandOver ("test-profile", false).setHandOver (x -> {
      // Instance A hangs, e.g. in a long garbage collection, and instance B takes the run over
      m_aClock.advance (aLease.plusSeconds (1));
      assertTrue (aWorkerB.processNextDueRun ());
      return ReportHandOverResult.handedOver ("sr-a");
    });
    final RunWorker aWorkerA = _worker ("instance-a", _creator (aCreatorCalls), aHandOverA, aLease);

    assertTrue (aWorkerA.processNextDueRun ());
    assertTrue (aWorkerA.processNextDueRun ());

    // Both handed over the same message ID; the run shows the result of instance B
    final CollectorRun aRun = m_aRunMgr.getRun (aPeriod, EPeppolReportType.TSR_V10, 1);
    assertEquals (ERunState.HANDED_OVER, aRun.getState ());
    assertEquals ("sr-b", aRun.getSendingReportID ());
    assertEquals (aHandOverA.getHandedOverMessageIDs (), aHandOverB.getHandedOverMessageIDs ());
  }

  @Test
  public void testHeartbeatPeriod ()
  {
    assertEquals (Duration.ofMinutes (1), LeaseHeartbeat.getHeartbeatPeriod (Duration.ofMinutes (3)));
    assertEquals (Duration.ofMillis (100), LeaseHeartbeat.getHeartbeatPeriod (Duration.ofMillis (300)));
    assertEquals (Duration.ofMillis (1), LeaseHeartbeat.getHeartbeatPeriod (Duration.ofMillis (1)));
  }
}
