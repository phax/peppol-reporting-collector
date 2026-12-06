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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * The rules for runs created by an operator and for the order of the hand-overs (ADR 0010, ADR 0011,
 * ADR 0017).
 *
 * @author Philip Helger
 */
@Immutable
public final class RunPlanningHelper
{
  /** The day of the following month by which the reports of a period must be sent (ADR 0011) */
  public static final int DEADLINE_DAY_OF_MONTH = 15;
  /** The day of the following month when OpenPeppol sends its reminder (ADR 0011) */
  public static final int REMINDER_DAY_OF_MONTH = 11;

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
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @return The end of the period: the start of the first day of the following month in UTC
   *         (exclusive). Never <code>null</code>.
   */
  @NonNull
  public static OffsetDateTime getPeriodEnd (@NonNull final YearMonth aPeriod)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    return aPeriod.plusMonths (1).atDay (1).atStartOfDay ().atOffset (ZoneOffset.UTC);
  }

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @return The start of day {@value #REMINDER_DAY_OF_MONTH} of the following month in UTC, when
   *         OpenPeppol reminds the service providers whose reports are missing (ADR 0011). Never
   *         <code>null</code>.
   */
  @NonNull
  public static OffsetDateTime getReminderDT (@NonNull final YearMonth aPeriod)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    return aPeriod.plusMonths (1).atDay (REMINDER_DAY_OF_MONTH).atStartOfDay ().atOffset (ZoneOffset.UTC);
  }

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @return The end of the deadline: the start of the day after day {@value #DEADLINE_DAY_OF_MONTH}
   *         of the following month in UTC (exclusive, ADR 0011). Never <code>null</code>.
   */
  @NonNull
  public static OffsetDateTime getDeadlineEnd (@NonNull final YearMonth aPeriod)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    return aPeriod.plusMonths (1).atDay (DEADLINE_DAY_OF_MONTH + 1).atStartOfDay ().atOffset (ZoneOffset.UTC);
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
   * An operator may create the first generation of a report, a new generation after the latest
   * one ended as {@link ERunState#INVALID} or {@link ERunState#FAILED}, and a replacement of a report
   * that was handed over until the deadline (ADR 0011).
   *
   * @param aLatestRun
   *        The latest generation of the report type in the period. May be <code>null</code>.
   * @param aNow
   *        The current time. May not be <code>null</code>.
   * @return The generation to create, or 0 if the operator may not create one.
   */
  public static int getNextManualGeneration (@Nullable final CollectorRun aLatestRun, @NonNull final OffsetDateTime aNow)
  {
    ValueEnforcer.notNull (aNow, "Now");
    if (aLatestRun == null)
      return 1;
    final ERunState eState = aLatestRun.getState ();
    if (eState == ERunState.INVALID || eState == ERunState.FAILED)
      return aLatestRun.getGeneration () + 1;
    if (eState == ERunState.HANDED_OVER && isBeforeDeadline (aLatestRun.getPeriod (), aNow))
      return aLatestRun.getGeneration () + 1;
    return 0;
  }

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @param aNow
   *        The current time. May not be <code>null</code>.
   * @return <code>true</code> if the deadline of the period has not passed yet.
   */
  public static boolean isBeforeDeadline (@NonNull final YearMonth aPeriod, @NonNull final OffsetDateTime aNow)
  {
    ValueEnforcer.notNull (aNow, "Now");
    return aNow.isBefore (getDeadlineEnd (aPeriod));
  }

  /**
   * @param aRun
   *        The run. May not be <code>null</code>.
   * @param aRunsOfPeriod
   *        All runs of the period. May not be <code>null</code>.
   * @return <code>true</code> if an older generation of the same report type was handed over, so
   *         that the run replaces a report OpenPeppol may have received already.
   */
  public static boolean isReplacementOfHandedOverReport (@NonNull final CollectorRun aRun,
                                                         @NonNull final Iterable <CollectorRun> aRunsOfPeriod)
  {
    ValueEnforcer.notNull (aRun, "Run");
    ValueEnforcer.notNull (aRunsOfPeriod, "RunsOfPeriod");
    for (final CollectorRun aOther : aRunsOfPeriod)
      if (aOther.getReportType () == aRun.getReportType () &&
          aOther.getGeneration () < aRun.getGeneration () &&
          aOther.getState () == ERunState.HANDED_OVER)
        return true;
    return false;
  }

  /**
   * @param aRun
   *        The run. May not be <code>null</code>.
   * @return <code>true</code> if the run was handed over after the deadline of its period, so that
   *         OpenPeppol does not process it (ADR 0011).
   */
  public static boolean isSentLate (@NonNull final CollectorRun aRun)
  {
    ValueEnforcer.notNull (aRun, "Run");
    return aRun.getSubmittedDT () != null && !isBeforeDeadline (aRun.getPeriod (), aRun.getSubmittedDT ());
  }

  /**
   * A replacement is handed over only when every older generation of the same report type is
   * final, and the delivery status of the latest older generation handed over is final - or an
   * operator released the run (ADR 0011, ADR 0017).
   *
   * @param aRun
   *        A run in state CREATED. May not be <code>null</code>.
   * @param aRunsOfPeriod
   *        All runs of the period of the run. May not be <code>null</code>.
   * @param sProfileID
   *        The ID of the sending profile of the deployment. May neither be <code>null</code> nor
   *        empty.
   * @param bStatusQuerySupported
   *        <code>true</code> if that profile can query the delivery status.
   * @return <code>null</code> if the run may be handed over now, otherwise why it has to wait.
   */
  @Nullable
  public static String getHandOverWaitReason (@NonNull final CollectorRun aRun,
                                              @NonNull final Iterable <CollectorRun> aRunsOfPeriod,
                                              @NonNull @Nonempty final String sProfileID,
                                              final boolean bStatusQuerySupported)
  {
    ValueEnforcer.notNull (aRun, "Run");
    ValueEnforcer.notNull (aRunsOfPeriod, "RunsOfPeriod");
    ValueEnforcer.notEmpty (sProfileID, "ProfileID");

    CollectorRun aPrevHandedOver = null;
    for (final CollectorRun aOld : aRunsOfPeriod)
      if (aOld.getReportType () == aRun.getReportType () && aOld.getGeneration () < aRun.getGeneration ())
      {
        if (!aOld.getState ().isFinal ())
          return "generation " + aOld.getGeneration () + " is in state " + aOld.getState ().getID ();
        if (aOld.getState () == ERunState.HANDED_OVER &&
            (aPrevHandedOver == null || aOld.getGeneration () > aPrevHandedOver.getGeneration ()))
          aPrevHandedOver = aOld;
      }

    // Nothing handed over before, or an operator released the run
    if (aPrevHandedOver == null || aRun.getReleaseConfirmedBy () != null)
      return null;

    if (aPrevHandedOver.getDeliveryStatus () != null && aPrevHandedOver.getDeliveryStatus ().isFinal ())
      return null;

    if (bStatusQuerySupported && sProfileID.equals (aPrevHandedOver.getSendingProfile ()))
      return "the delivery status of generation " +
             aPrevHandedOver.getGeneration () +
             " is " +
             (aPrevHandedOver.getDeliveryStatus () == null ? "not known yet"
                                                           : aPrevHandedOver.getDeliveryStatus ().getID ()) +
             " - an operator can hand it over anyway";
    return "the delivery status of generation " +
           aPrevHandedOver.getGeneration () +
           " is not tracked - an operator must confirm the hand-over";
  }
}
