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

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsTreeMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSortedMap;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * The retention job of the items (ADR 0006): the items of a period are deleted a configured number
 * of months after both reports of the period were handed over. A period whose reports never got
 * there keeps its items, and so does a period with a generation still in progress (e.g. a
 * replacement). Reports and sending reports are never deleted. Every instance may run it; deleting
 * is idempotent.
 *
 * @author Philip Helger
 */
public final class ItemRetention
{
  /** At most this many runs are considered: 2 per month for more than 400 years */
  public static final int MAX_RUNS = 10_000;

  private static final Logger LOGGER = LoggerFactory.getLogger (ItemRetention.class);

  private final IItemManager m_aItemMgr;
  private final IRunManager m_aRunMgr;
  private final Clock m_aClock;
  private final int m_nItemMonths;

  /**
   * @param aItemMgr
   *        The item store. May not be <code>null</code>.
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aClock
   *        The clock. May not be <code>null</code>.
   * @param nItemMonths
   *        The number of months after the hand-over; 0 disables the deletion. Must be &ge; 0.
   */
  public ItemRetention (@NonNull final IItemManager aItemMgr,
                        @NonNull final IRunManager aRunMgr,
                        @NonNull final Clock aClock,
                        final int nItemMonths)
  {
    ValueEnforcer.notNull (aItemMgr, "ItemMgr");
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notNull (aClock, "Clock");
    ValueEnforcer.isGE0 (nItemMonths, "ItemMonths");
    m_aItemMgr = aItemMgr;
    m_aRunMgr = aRunMgr;
    m_aClock = aClock;
    m_nItemMonths = nItemMonths;
  }

  /**
   * @param aRunsOfPeriod
   *        All runs of one period. May not be <code>null</code>.
   * @return The time of the last hand-over of the period, if every report type was handed over and
   *         no generation is in progress; otherwise <code>null</code>.
   */
  @Nullable
  @VisibleForTesting
  static OffsetDateTime getRetentionStart (@NonNull final Iterable <CollectorRun> aRunsOfPeriod)
  {
    OffsetDateTime ret = null;
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      boolean bHandedOver = false;
      for (final CollectorRun aRun : aRunsOfPeriod)
        if (aRun.getReportType () == eReportType)
        {
          if (!aRun.getState ().isFinal ())
            return null;
          if (aRun.getState () == ERunState.HANDED_OVER && aRun.getSubmittedDT () != null)
          {
            bHandedOver = true;
            if (ret == null || aRun.getSubmittedDT ().isAfter (ret))
              ret = aRun.getSubmittedDT ();
          }
        }
      if (!bHandedOver)
        return null;
    }
    return ret;
  }

  /**
   * Delete the items of every period whose retention time is over.
   *
   * @return The number of deleted items.
   */
  public long deleteExpiredItems ()
  {
    if (m_nItemMonths == 0)
      return 0;

    final ICommonsSortedMap <YearMonth, ICommonsList <CollectorRun>> aRunsPerPeriod = new CommonsTreeMap <> ();
    for (final CollectorRun aRun : m_aRunMgr.getAllRuns (MAX_RUNS))
      aRunsPerPeriod.computeIfAbsent (aRun.getPeriod (), k -> new CommonsArrayList <> ())
                    .add (aRun);

    final OffsetDateTime aNow = OffsetDateTime.ofInstant (m_aClock.instant (), ZoneOffset.UTC);
    long ret = 0;
    for (final Map.Entry <YearMonth, ICommonsList <CollectorRun>> aEntry : aRunsPerPeriod.entrySet ())
    {
      final OffsetDateTime aStart = getRetentionStart (aEntry.getValue ());
      if (aStart == null || aNow.isBefore (aStart.plusMonths (m_nItemMonths)))
        continue;

      final YearMonth aPeriod = aEntry.getKey ();
      final long nDeleted = m_aItemMgr.deleteItems (aPeriod.atDay (1), aPeriod.atEndOfMonth ());
      if (nDeleted > 0)
        LOGGER.info ("Deleted the " +
                     nDeleted +
                     " items of " +
                     aPeriod +
                     ", " +
                     m_nItemMonths +
                     " months after both reports were handed over");
      ret += nDeleted;
    }
    return ret;
  }
}
