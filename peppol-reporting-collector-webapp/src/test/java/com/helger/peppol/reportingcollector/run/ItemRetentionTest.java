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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.db.jdbc.TestItems;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Test class for class {@link ItemRetention} (ADR 0006).
 *
 * @author Philip Helger
 */
public final class ItemRetentionTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final String INSTANCE = "instance-a";
  private static final Duration LEASE = Duration.ofMinutes (10);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;
  private IRunManager m_aRunMgr;
  private IItemManager m_aItemMgr;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (Instant.parse ("2026-12-03T06:07:00Z"));
    m_aTestDB = new TestDatabase (m_aClock);
    m_aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
    m_aItemMgr = m_aTestDB.getDatabase ().getItemMgr ();
    assertNotNull (m_aTestDB.getDatabase ().getSourceMgr ().createSource ("src", "src", "hash"));
    // Two items of the period, one of the next period
    assertNotNull (m_aItemMgr.storeItems ("src",
                                          List.of (TestItems.createCollectorItem ("i1",
                                                                                  OffsetDateTime.parse ("2026-11-01T00:00:00Z")),
                                                   TestItems.createCollectorItem ("i2",
                                                                                  OffsetDateTime.parse ("2026-11-30T23:59:59Z")),
                                                   TestItems.createCollectorItem ("i3",
                                                                                  OffsetDateTime.parse ("2026-12-01T00:00:00Z")))));
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  private void _handOver (final EPeppolReportType eReportType)
  {
    assertTrue (m_aRunMgr.createRunIfAbsent (PERIOD, eReportType, 1, false, "test").isChanged ());
    final long nID = m_aRunMgr.getRun (PERIOD, eReportType, 1).getRunID ();
    assertNotNull (m_aRunMgr.claimNextDueRun (INSTANCE, LEASE, EnumSet.of (ERunState.PLANNED)));
    assertTrue (m_aRunMgr.setReportStored (nID, INSTANCE, ERunState.CREATED, "report", 2, null, null).isChanged ());
    assertNotNull (m_aRunMgr.claimNextDueRun (INSTANCE, LEASE, EnumSet.of (ERunState.CREATED)));
    assertTrue (m_aRunMgr.setSubmitting (nID, INSTANCE, "msg-" + eReportType.getID (), "test").isChanged ());
    assertTrue (m_aRunMgr.setHandedOver (nID, INSTANCE, null, null).isChanged ());
  }

  private long _getItemCountOfPeriod ()
  {
    return m_aItemMgr.getItemCountReceivedAfter (PERIOD.atDay (1), PERIOD.atEndOfMonth (), null);
  }

  private static CollectorRun _run (final EPeppolReportType eReportType,
                                    final int nGeneration,
                                    final ERunState eState,
                                    final OffsetDateTime aSubmittedDT)
  {
    return CollectorRun.builder ()
                       .id (nGeneration)
                       .period (PERIOD)
                       .reportType (eReportType)
                       .generation (nGeneration)
                       .state (eState)
                       .createdDT (OffsetDateTime.parse ("2026-12-03T06:07:00Z"))
                       .createdBy ("test")
                       .submittedDT (aSubmittedDT)
                       .build ();
  }

  @Test
  public void testItemsAreDeletedAfterTheRetentionTime ()
  {
    final ItemRetention aRetention = new ItemRetention (m_aItemMgr, m_aRunMgr, m_aClock, 13);

    // Only the TSR was handed over
    _handOver (EPeppolReportType.TSR_V10);
    m_aClock.advance (Duration.ofDays (500));
    assertEquals (0, aRetention.deleteExpiredItems ());
    assertEquals (2, _getItemCountOfPeriod ());

    // The EUSR one day later: 13 months after that
    m_aClock.advance (Duration.ofDays (-500 + 1));
    _handOver (EPeppolReportType.EUSR_V11);
    final OffsetDateTime aLastHandOver = m_aRunMgr.getRun (PERIOD, EPeppolReportType.EUSR_V11, 1).getSubmittedDT ();
    m_aClock.advance (Duration.between (aLastHandOver.toInstant (),
                                        aLastHandOver.plusMonths (13).toInstant ()).minusSeconds (1));
    assertEquals (0, aRetention.deleteExpiredItems ());
    m_aClock.advance (Duration.ofSeconds (1));
    assertEquals (2, aRetention.deleteExpiredItems ());
    assertEquals (0, _getItemCountOfPeriod ());
    // The next period is untouched, a second pass deletes nothing
    assertEquals (1, m_aItemMgr.getItemCount ());
    assertEquals (0, aRetention.deleteExpiredItems ());
  }

  @Test
  public void testDisabled ()
  {
    _handOver (EPeppolReportType.TSR_V10);
    _handOver (EPeppolReportType.EUSR_V11);
    m_aClock.advance (Duration.ofDays (3650));
    assertEquals (0, new ItemRetention (m_aItemMgr, m_aRunMgr, m_aClock, 0).deleteExpiredItems ());
    assertEquals (2, _getItemCountOfPeriod ());
  }

  @Test
  public void testRetentionStart ()
  {
    final OffsetDateTime aDT1 = OffsetDateTime.parse ("2026-12-03T06:07:00Z");
    final OffsetDateTime aDT2 = OffsetDateTime.parse ("2026-12-04T06:07:00Z");
    final CollectorRun aTSR1 = _run (EPeppolReportType.TSR_V10, 1, ERunState.HANDED_OVER, aDT1);
    final CollectorRun aEUSR1 = _run (EPeppolReportType.EUSR_V11, 1, ERunState.HANDED_OVER, aDT2);
    assertEquals (aDT2, ItemRetention.getRetentionStart (new CommonsArrayList <> (aTSR1, aEUSR1)));
    // A refused replacement does not matter
    assertEquals (aDT2,
                  ItemRetention.getRetentionStart (new CommonsArrayList <> (aTSR1,
                                                                            aEUSR1,
                                                                            _run (EPeppolReportType.TSR_V10, 2, ERunState.FAILED, null))));
    // A replacement in progress keeps the items
    assertNull (ItemRetention.getRetentionStart (new CommonsArrayList <> (aTSR1,
                                                                          aEUSR1,
                                                                          _run (EPeppolReportType.TSR_V10, 2, ERunState.CREATED, null))));
    // A report never handed over keeps the items
    assertNull (ItemRetention.getRetentionStart (new CommonsArrayList <> (aTSR1,
                                                                          _run (EPeppolReportType.EUSR_V11, 1, ERunState.INVALID, null))));
  }
}
