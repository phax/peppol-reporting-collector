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
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.notification.CollectorNotificationManager;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * The monthly trigger (ADR 0011): from the configured day and time of a month on, the runs (TSR and
 * EUSR, generation 1) of the previous month exist. It is checked in every pass, on every instance;
 * creating the runs is idempotent through the unique key of the runs (ADR 0010). An instance that
 * was down at the configured time creates them on its next pass, until the end of the month.
 *
 * @author Philip Helger
 */
public final class MonthlyRunTrigger
{
  /** The earliest day of the month for the trigger */
  public static final int MIN_DAY_OF_MONTH = 1;
  /** The latest day of the month for the trigger: the deadline (ADR 0011) */
  public static final int MAX_DAY_OF_MONTH = RunPlanningHelper.DEADLINE_DAY_OF_MONTH;

  private static final Logger LOGGER = LoggerFactory.getLogger (MonthlyRunTrigger.class);

  private final IRunManager m_aRunMgr;
  private final Clock m_aClock;
  private final int m_nDayOfMonth;
  private final LocalTime m_aTime;
  private final ZoneId m_aTimeZone;
  private final boolean m_bHold;

  /**
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aClock
   *        The clock. May not be <code>null</code>.
   * @param nDayOfMonth
   *        The day of the month, {@value #MIN_DAY_OF_MONTH} to {@value #MAX_DAY_OF_MONTH}.
   * @param nHour
   *        The hour, 0 to 23.
   * @param nMinute
   *        The minute, 0 to 59.
   * @param aTimeZone
   *        The time zone of day and time. May not be <code>null</code>.
   * @param bHold
   *        <code>true</code> if the runs stop at CREATED until an operator releases them.
   */
  public MonthlyRunTrigger (@NonNull final IRunManager aRunMgr,
                            @NonNull final Clock aClock,
                            final int nDayOfMonth,
                            final int nHour,
                            final int nMinute,
                            @NonNull final ZoneId aTimeZone,
                            final boolean bHold)
  {
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notNull (aClock, "Clock");
    ValueEnforcer.isBetweenInclusive (nDayOfMonth, "DayOfMonth", MIN_DAY_OF_MONTH, MAX_DAY_OF_MONTH);
    ValueEnforcer.notNull (aTimeZone, "TimeZone");
    m_aRunMgr = aRunMgr;
    m_aClock = aClock;
    m_nDayOfMonth = nDayOfMonth;
    // Checks hour and minute
    m_aTime = LocalTime.of (nHour, nMinute);
    m_aTimeZone = aTimeZone;
    m_bHold = bHold;
  }

  /**
   * @return The period whose runs must exist now: the previous month, once the trigger time of the
   *         current month (in the configured time zone) has passed; otherwise <code>null</code>.
   */
  @Nullable
  @VisibleForTesting
  YearMonth getDuePeriod ()
  {
    final ZonedDateTime aNow = m_aClock.instant ().atZone (m_aTimeZone);
    final YearMonth aCurrentMonth = YearMonth.from (aNow);
    final ZonedDateTime aTrigger = ZonedDateTime.of (aCurrentMonth.atDay (m_nDayOfMonth), m_aTime, m_aTimeZone);
    return aNow.isBefore (aTrigger) ? null : aCurrentMonth.minusMonths (1);
  }

  /**
   * Create the missing runs of the due period.
   *
   * @return The number of runs created by this call: 0 to 2.
   */
  public int createDueRuns ()
  {
    final YearMonth aPeriod = getDuePeriod ();
    if (aPeriod == null)
      return 0;

    int ret = 0;
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      // Read first: an insert that conflicts would use up a value of the ID sequence in every pass
      if (m_aRunMgr.getRun (aPeriod, eReportType, 1) != null)
        continue;
      if (m_aRunMgr.createRunIfAbsent (aPeriod, eReportType, 1, m_bHold, CollectorRun.CREATED_BY_SCHEDULER)
                   .isChanged ())
      {
        LOGGER.info ("Created the run " +
                     eReportType.getID () +
                     " " +
                     aPeriod +
                     " generation 1" +
                     (m_bHold ? " (hold: stops after the creation until an operator releases it)" : ""));
        CollectorNotificationManager.notifyRunCreated (m_aRunMgr,
                                                       aPeriod,
                                                       eReportType,
                                                       1,
                                                       CollectorRun.CREATED_BY_SCHEDULER);
        ret++;
      }
    }
    return ret;
  }
}
