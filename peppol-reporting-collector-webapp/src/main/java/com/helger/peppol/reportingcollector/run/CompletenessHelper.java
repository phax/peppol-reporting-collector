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

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.ERunState;

/**
 * The completeness check before a report is built (ADR 0011). The protocol has no heartbeat, so a
 * source that had no transactions cannot be told apart from a source that cannot deliver; the
 * check only looks at the last submission of every enabled source.
 *
 * @author Philip Helger
 */
@Immutable
public final class CompletenessHelper
{
  private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm 'UTC'", Locale.ROOT);

  private CompletenessHelper ()
  {}

  @NonNull
  private static String _getDurationText (@NonNull final Duration aDuration)
  {
    if (aDuration.toMinutesPart () == 0 && aDuration.toSecondsPart () == 0 && aDuration.toNanosPart () == 0)
    {
      final long nHours = aDuration.toHours ();
      if (nHours % 24 == 0)
      {
        final long nDays = nHours / 24;
        return nDays + (nDays == 1 ? " day" : " days");
      }
      return nHours + (nHours == 1 ? " hour" : " hours");
    }
    return aDuration.toString ();
  }

  @NonNull
  private static String _getSourceList (@NonNull final Collection <CollectorSource> aSources)
  {
    return StringImplode.getImplodedMapped (", ",
                                            aSources,
                                            x -> "'" +
                                                 x.getSourceID () +
                                                 "' (" +
                                                 (x.getLastSubmissionDT () == null ? "never submitted"
                                                                                   : "last submission " +
                                                                                     DTF.format (x.getLastSubmissionDT ()
                                                                                                  .withOffsetSameInstant (ZoneOffset.UTC))) +
                                                 ")");
  }

  /**
   * @param aSources
   *        All sources. May not be <code>null</code>.
   * @param aLimit
   *        The time stamp. May not be <code>null</code>.
   * @return The enabled sources whose last submission is before the provided time stamp, or that
   *         never submitted. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <CollectorSource> getEnabledSourcesNotSeenSince (@NonNull final Iterable <CollectorSource> aSources,
                                                                              @NonNull final OffsetDateTime aLimit)
  {
    ValueEnforcer.notNull (aSources, "Sources");
    ValueEnforcer.notNull (aLimit, "Limit");
    final ICommonsList <CollectorSource> ret = new CommonsArrayList <> ();
    for (final CollectorSource aSource : aSources)
      if (aSource.isEnabled () &&
          (aSource.getLastSubmissionDT () == null || aSource.getLastSubmissionDT ().isBefore (aLimit)))
        ret.add (aSource);
    return ret;
  }

  /**
   * The warning about silent sources, shown on the run and logged.
   *
   * @param aSources
   *        All sources. May not be <code>null</code>.
   * @param aNow
   *        The current time. May not be <code>null</code>.
   * @param aMaxSilence
   *        The time after which a source without submission is silent
   *        (<code>peppol.collector.completeness.max-silence</code>). May not be <code>null</code>.
   * @return The warning, or <code>null</code> if no enabled source is silent.
   */
  @Nullable
  public static String getSilenceWarning (@NonNull final Iterable <CollectorSource> aSources,
                                          @NonNull final OffsetDateTime aNow,
                                          @NonNull final Duration aMaxSilence)
  {
    ValueEnforcer.notNull (aSources, "Sources");
    ValueEnforcer.notNull (aNow, "Now");
    ValueEnforcer.notNull (aMaxSilence, "MaxSilence");

    boolean bAnyEnabled = false;
    for (final CollectorSource aSource : aSources)
      if (aSource.isEnabled ())
        bAnyEnabled = true;
    if (!bAnyEnabled)
      return "No source is enabled - the report contains no items";

    final ICommonsList <CollectorSource> aSilent = getEnabledSourcesNotSeenSince (aSources, aNow.minus (aMaxSilence));
    if (aSilent.isEmpty ())
      return null;
    return "Silent sources (no submission for more than " +
           _getDurationText (aMaxSilence) +
           "): " +
           _getSourceList (aSilent);
  }

  /**
   * With <code>peppol.collector.completeness.block=true</code> a run in state
   * {@link ERunState#PLANNED} is not built until every enabled source submitted after the end of
   * the period, or an operator overrides it.
   *
   * @param aRun
   *        The run. May not be <code>null</code>.
   * @param aSources
   *        All sources. May not be <code>null</code>.
   * @param bBlock
   *        <code>true</code> if the blocking is configured.
   * @param aNow
   *        The current time. May not be <code>null</code>.
   * @return Why the build is blocked, or <code>null</code> if it is not.
   */
  @Nullable
  public static String getBuildBlockReason (@NonNull final CollectorRun aRun,
                                            @NonNull final Iterable <CollectorSource> aSources,
                                            final boolean bBlock,
                                            @NonNull final OffsetDateTime aNow)
  {
    ValueEnforcer.notNull (aRun, "Run");
    ValueEnforcer.notNull (aSources, "Sources");
    ValueEnforcer.notNull (aNow, "Now");

    if (!bBlock || aRun.getState () != ERunState.PLANNED || aRun.getCompletenessOverrideBy () != null)
      return null;

    final ICommonsList <CollectorSource> aNotSeen = getEnabledSourcesNotSeenSince (aSources,
                                                                                    RunPlanningHelper.getPeriodEnd (aRun.getPeriod ()));
    if (aNotSeen.isEmpty ())
      return null;

    String ret = "not every enabled source submitted after the end of the period: " + _getSourceList (aNotSeen);
    // From day 11 it is an error, because OpenPeppol sends its reminder then
    if (!aNow.isBefore (RunPlanningHelper.getReminderDT (aRun.getPeriod ())))
      ret += " - OpenPeppol reminds about missing reports from day " +
             RunPlanningHelper.REMINDER_DAY_OF_MONTH +
             " and the deadline is the end of day " +
             RunPlanningHelper.DEADLINE_DAY_OF_MONTH +
             " (UTC)";
    return ret;
  }

  /**
   * @param aRun
   *        The run. May not be <code>null</code>.
   * @param aNow
   *        The current time. May not be <code>null</code>.
   * @return <code>true</code> if a blocked build is an error: from day
   *         {@value RunPlanningHelper#REMINDER_DAY_OF_MONTH} of the following month.
   */
  public static boolean isBlockAnError (@NonNull final CollectorRun aRun, @NonNull final OffsetDateTime aNow)
  {
    ValueEnforcer.notNull (aRun, "Run");
    ValueEnforcer.notNull (aNow, "Now");
    return !aNow.isBefore (RunPlanningHelper.getReminderDT (aRun.getPeriod ()));
  }
}
