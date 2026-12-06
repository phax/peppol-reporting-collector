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
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Test class for class {@link MonthlyRunTrigger}.
 *
 * @author Philip Helger
 */
public final class MonthlyRunTriggerTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;
  private IRunManager m_aRunMgr;

  @BeforeEach
  public void beforeEach ()
  {
    // One minute before the default trigger time
    m_aClock = new MutableClock (Instant.parse ("2026-12-03T06:06:00Z"));
    m_aTestDB = new TestDatabase (m_aClock);
    m_aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  private MonthlyRunTrigger _trigger (final ZoneId aTimeZone, final boolean bHold)
  {
    return new MonthlyRunTrigger (m_aRunMgr, m_aClock, 3, 6, 7, aTimeZone, bHold);
  }

  @Test
  public void testCreatesTheRunsOfThePreviousMonthOnce ()
  {
    final MonthlyRunTrigger aTrigger = _trigger (ZoneOffset.UTC, false);
    assertNull (aTrigger.getDuePeriod ());
    assertEquals (0, aTrigger.createDueRuns ());
    assertTrue (m_aRunMgr.getAllRunsOfPeriod (PERIOD).isEmpty ());

    m_aClock.advance (Duration.ofMinutes (1));
    assertEquals (PERIOD, aTrigger.getDuePeriod ());
    assertEquals (2, aTrigger.createDueRuns ());
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      final CollectorRun aRun = m_aRunMgr.getRun (PERIOD, eReportType, 1);
      assertNotNull (aRun);
      assertEquals (ERunState.PLANNED, aRun.getState ());
      assertFalse (aRun.isHold ());
      assertEquals (CollectorRun.CREATED_BY_SCHEDULER, aRun.getCreatedBy ());
    }

    // Every further pass, also of another instance, changes nothing
    assertEquals (0, aTrigger.createDueRuns ());
    assertEquals (0, _trigger (ZoneOffset.UTC, false).createDueRuns ());
    assertEquals (2, m_aRunMgr.getAllRunsOfPeriod (PERIOD).size ());
  }

  @Test
  public void testCatchUpLaterInTheMonth ()
  {
    // The instance was down on the trigger day
    m_aClock.advance (Duration.ofDays (20));
    final MonthlyRunTrigger aTrigger = _trigger (ZoneOffset.UTC, true);
    assertEquals (PERIOD, aTrigger.getDuePeriod ());
    assertEquals (2, aTrigger.createDueRuns ());
    // Hold is taken from the configuration
    for (final CollectorRun aRun : m_aRunMgr.getAllRunsOfPeriod (PERIOD))
      assertTrue (aRun.isHold ());
  }

  @Test
  public void testExistingRunIsKept ()
  {
    // An operator created the TSR already
    m_aClock.advance (Duration.ofMinutes (1));
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.TSR_V10, 1, true, "admin").isChanged ());
    assertEquals (1, _trigger (ZoneOffset.UTC, false).createDueRuns ());
    assertEquals ("admin", m_aRunMgr.getRun (PERIOD, EPeppolReportType.TSR_V10, 1).getCreatedBy ());
    assertEquals (CollectorRun.CREATED_BY_SCHEDULER, m_aRunMgr.getRun (PERIOD, EPeppolReportType.EUSR_V11, 1).getCreatedBy ());
  }

  @Test
  public void testTimeZone ()
  {
    // 06:07 in Vienna (UTC+1 in December) is 05:07 UTC
    m_aClock.advance (Duration.ofMinutes (-60));
    final MonthlyRunTrigger aTrigger = _trigger (ZoneId.of ("Europe/Vienna"), false);
    assertNull (aTrigger.getDuePeriod ());
    m_aClock.advance (Duration.ofMinutes (1));
    assertEquals (PERIOD, aTrigger.getDuePeriod ());
  }

  @Test
  public void testTurnOfTheYear ()
  {
    m_aClock.advance (Duration.ofDays (31).plusMinutes (1));
    assertEquals (YearMonth.of (2026, 12), _trigger (ZoneOffset.UTC, false).getDuePeriod ());
    // In a time zone east of UTC the new month starts earlier: 00:30 on 1 January in Vienna
    final MutableClock aClock = new MutableClock (Instant.parse ("2026-12-31T23:30:00Z"));
    assertEquals (YearMonth.of (2026, 12),
                  new MonthlyRunTrigger (m_aRunMgr, aClock, 1, 0, 0, ZoneId.of ("Europe/Vienna"), false).getDuePeriod ());
    assertEquals (YearMonth.of (2026, 11),
                  new MonthlyRunTrigger (m_aRunMgr, aClock, 1, 0, 0, ZoneOffset.UTC, false).getDuePeriod ());
  }
}
