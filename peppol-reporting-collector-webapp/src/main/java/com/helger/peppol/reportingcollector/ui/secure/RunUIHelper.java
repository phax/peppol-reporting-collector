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
package com.helger.peppol.reportingcollector.ui.secure;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.run.CompletenessHelper;
import com.helger.peppol.reportingcollector.run.RunPlanningHelper;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.photon.uicore.css.CPageParam;
import com.helger.photon.uicore.page.WebPageExecutionContext;
import com.helger.url.ISimpleURL;

/**
 * Texts and links of runs, shared by the pages "Runs" and "Start" (dashboard).
 *
 * @author Philip Helger
 */
@Immutable
final class RunUIHelper
{
  private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT);

  private RunUIHelper ()
  {}

  @NonNull
  static String getDT (@Nullable final OffsetDateTime aDT)
  {
    return aDT == null ? "-" : DTF.format (aDT.withOffsetSameInstant (ZoneOffset.UTC));
  }

  @NonNull
  static String getReportTypeName (@NonNull final EPeppolReportType eReportType)
  {
    return switch (eReportType)
    {
      case TSR_V10 -> "TSR 1.0";
      case EUSR_V11 -> "EUSR 1.1";
      default -> eReportType.getID ();
    };
  }

  @NonNull
  static String getRunName (@NonNull final CollectorRun aRun)
  {
    return getReportTypeName (aRun.getReportType ()) +
           " " +
           aRun.getPeriod () +
           " generation " +
           aRun.getGeneration ();
  }

  /**
   * @return Why a run in state CREATED waits for its hand-over, or <code>null</code> if it does not
   *         wait.
   */
  @Nullable
  static String getWaitReason (@NonNull final CollectorRun aRun)
  {
    if (aRun.getState () != ERunState.CREATED || aRun.isHold ())
      return null;
    return RunPlanningHelper.getHandOverWaitReason (aRun,
                                                    CollectorDBManager.getRunMgr ().getAllRunsOfPeriod (aRun.getPeriod ()),
                                                    CollectorSendingManager.getProfileID (),
                                                    CollectorSendingManager.getProfile ().isStatusQuerySupported ());
  }

  /**
   * @return Why the build of a run in state PLANNED waits for the sources (ADR 0011), or
   *         <code>null</code> if it does not wait.
   */
  @Nullable
  static String getBuildBlockReason (@NonNull final CollectorRun aRun)
  {
    if (aRun.getState () != ERunState.PLANNED || !CollectorConfig.isCompletenessBlock ())
      return null;
    return CompletenessHelper.getBuildBlockReason (aRun,
                                                   CollectorDBManager.getSourceMgr ().getAllSources (),
                                                   true,
                                                   OffsetDateTime.now (ZoneOffset.UTC));
  }

  /**
   * @return <code>true</code> if the hand-over of a run in SUBMITTING failed so often that it is
   *         shown as an error (<code>peppol.collector.sending.alert-after</code>).
   */
  static boolean isHandOverAlert (@NonNull final CollectorRun aRun)
  {
    return aRun.getState () == ERunState.SUBMITTING && aRun.getAttemptCount () >= CollectorConfig.getSendingAlertAfter ();
  }

  @NonNull
  static String getDeliveryStatus (@NonNull final CollectorRun aRun)
  {
    if (aRun.getState () != ERunState.HANDED_OVER)
      return "-";
    if (aRun.getDeliveryStatus () == null)
      return aRun.getNextAttemptDT () != null ? "not known yet" : "not tracked";
    return aRun.getDeliveryStatus ().getID () +
           (aRun.getDeliveryStatusRaw () != null ? " (" + aRun.getDeliveryStatusRaw () + ")" : "");
  }

  /**
   * @return The number of late items of a run whose report was built: items of the period received
   *         after its cut-off (ADR 0011). -1 if the report was not built yet.
   */
  static long getLateItemCount (@NonNull final CollectorRun aRun)
  {
    if (aRun.getReportID () == null)
      return -1;
    return CollectorDBManager.getItemMgr ()
                             .getItemCountReceivedAfter (aRun.getPeriod ().atDay (1),
                                                         aRun.getPeriod ().atEndOfMonth (),
                                                         aRun.getItemsUntilDT ());
  }

  /**
   * @return The last second of the deadline of the period of a run, as text.
   */
  @NonNull
  static String getDeadline (@NonNull final CollectorRun aRun)
  {
    return getDT (RunPlanningHelper.getDeadlineEnd (aRun.getPeriod ()).minusSeconds (1));
  }

  /**
   * @return The link to the run on the page "Runs". Never <code>null</code>.
   */
  @NonNull
  static ISimpleURL getViewURL (@NonNull final WebPageExecutionContext aWPEC, @NonNull final CollectorRun aRun)
  {
    return aWPEC.getLinkToMenuItem (CMenuSecure.MENU_RUNS)
                .add (CPageParam.PARAM_ACTION, CPageParam.ACTION_VIEW)
                .add (CPageParam.PARAM_OBJECT, aRun.getID ());
  }
}
