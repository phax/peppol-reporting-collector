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
import java.time.YearMonth;
import java.time.ZoneOffset;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * The rules for runs created by an operator (ADR 0010, ADR 0011).
 *
 * @author Philip Helger
 */
@Immutable
public final class RunPlanningHelper
{
  private RunPlanningHelper ()
  {}

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @param aClock
   *        The clock. May not be <code>null</code>.
   * @return <code>true</code> if the period is over in UTC, so that a report can be created for it.
   */
  public static boolean isPeriodOver (@NonNull final YearMonth aPeriod, @NonNull final Clock aClock)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    ValueEnforcer.notNull (aClock, "Clock");
    return aPeriod.isBefore (YearMonth.now (aClock.withZone (ZoneOffset.UTC)));
  }

  /**
   * @param aRunsOfPeriod
   *        All runs of the period. May not be <code>null</code>.
   * @param eReportType
   *        The report type. May not be <code>null</code>.
   * @return The latest generation of the report type, or <code>null</code> if there is none.
   */
  @Nullable
  public static CollectorRun getLatestRun (@NonNull final Iterable <CollectorRun> aRunsOfPeriod,
                                           @NonNull final EPeppolReportType eReportType)
  {
    ValueEnforcer.notNull (aRunsOfPeriod, "RunsOfPeriod");
    ValueEnforcer.notNull (eReportType, "ReportType");
    CollectorRun ret = null;
    for (final CollectorRun aRun : aRunsOfPeriod)
      if (aRun.getReportType () == eReportType && (ret == null || aRun.getGeneration () > ret.getGeneration ()))
        ret = aRun;
    return ret;
  }

  /**
   * An operator may create the first generation of a report, or a new generation after the latest
   * one ended as {@link ERunState#INVALID} or {@link ERunState#FAILED}. Replacements of a report that
   * was handed over are not offered yet.
   *
   * @param aLatestRun
   *        The latest generation of the report type in the period. May be <code>null</code>.
   * @return The generation to create, or 0 if the operator may not create one.
   */
  public static int getNextManualGeneration (@Nullable final CollectorRun aLatestRun)
  {
    if (aLatestRun == null)
      return 1;
    final ERunState eState = aLatestRun.getState ();
    if (eState == ERunState.INVALID || eState == ERunState.FAILED)
      return aLatestRun.getGeneration () + 1;
    return 0;
  }
}
