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

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.html.hc.IHCNode;
import com.helger.html.hc.html.tabular.HCCol;
import com.helger.html.hc.html.tabular.HCRow;
import com.helger.html.hc.html.textlevel.HCA;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.html.hc.impl.HCTextNode;
import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.run.CompletenessHelper;
import com.helger.peppol.reportingcollector.run.RunPlanningHelper;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.peppol.reportingcollector.ui.AbstractAppWebPage;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.photon.bootstrap5.table.BootstrapTable;
import com.helger.photon.core.EPhotonCoreText;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.user.IUser;
import com.helger.photon.uicore.page.WebPageExecutionContext;

/**
 * The start page of the secure application: the dashboard (phase 7). It shows what needs the
 * attention of an operator, the current and the last periods with their deadline, and the sources.
 * It only reads; all actions are on the pages "Runs" and "Sources".
 *
 * @author Philip Helger
 */
public final class PageSecureStart extends AbstractAppWebPage
{
  /** The number of finished periods shown in addition to the current month */
  public static final int PAST_PERIODS_SHOWN = 3;

  private static final int MAX_RUNS_CHECKED = 500;

  /** A finding of the dashboard, shown as error, warning or information box */
  private enum ESeverity
  {
    ERROR,
    WARN,
    INFO
  }

  private record Finding (@NonNull ESeverity eSeverity, @NonNull IHCNode aContent)
  {}

  public PageSecureStart (@NonNull @Nonempty final String sID)
  {
    super (sID, "Start");
  }

  @NonNull
  private static String _getKey (@NonNull final CollectorRun aRun)
  {
    return aRun.getPeriod () + " " + aRun.getReportType ().getID ();
  }

  @NonNull
  private static IHCNode _getRunText (@NonNull final WebPageExecutionContext aWPEC,
                                      @NonNull final CollectorRun aRun,
                                      @NonNull final String sText)
  {
    return new HCNodeList ().addChild (new HCA (RunUIHelper.getViewURL (aWPEC, aRun)).addChild ("Run " +
                                                                                              RunUIHelper.getRunName (aRun)))
                            .addChild (": " + sText);
  }

  private static void _addRunFindings (@NonNull final WebPageExecutionContext aWPEC,
                                       @NonNull final CollectorRun aRun,
                                       final boolean bLatest,
                                       final boolean bShownPeriod,
                                       @NonNull final OffsetDateTime aNow,
                                       @NonNull final ICommonsList <Finding> aFindings)
  {
    // States that wait for something: every generation, every period
    switch (aRun.getState ())
    {
      case PLANNED:
      {
        final String sBlockReason = RunUIHelper.getBuildBlockReason (aRun);
        if (sBlockReason != null)
          aFindings.add (new Finding (CompletenessHelper.isBlockAnError (aRun, aNow) ? ESeverity.ERROR : ESeverity.WARN,
                                      _getRunText (aWPEC, aRun, "the build waits: " + sBlockReason)));
        break;
      }
      case CREATED:
      {
        if (aRun.isHold ())
          aFindings.add (new Finding (ESeverity.INFO,
                                      _getRunText (aWPEC, aRun, "the report was created and is held - release the run to hand it over")));
        else
        {
          final String sWaitReason = RunUIHelper.getWaitReason (aRun);
          if (sWaitReason != null)
            aFindings.add (new Finding (ESeverity.WARN,
                                        _getRunText (aWPEC, aRun, "the replacement waits for the Access Point: " + sWaitReason)));
        }
        break;
      }
      case SUBMITTING:
        if (RunUIHelper.isHandOverAlert (aRun))
          aFindings.add (new Finding (ESeverity.ERROR,
                                      _getRunText (aWPEC,
                                                   aRun,
                                                   "the hand-over failed " +
                                                         aRun.getAttemptCount () +
                                                         " times - check the last error and the sending profile")));
        break;
      default:
        break;
    }

    // Final states: only the latest generation of the periods shown
    if (bLatest && bShownPeriod)
    {
      if (aRun.getState () == ERunState.INVALID)
        aFindings.add (new Finding (ESeverity.ERROR,
                                    _getRunText (aWPEC,
                                                 aRun,
                                                 "the report is INVALID and is never sent - fix the cause and create a new generation")));
      if (aRun.getState () == ERunState.FAILED)
        aFindings.add (new Finding (ESeverity.ERROR,
                                    _getRunText (aWPEC, aRun, "the run FAILED - see its last error")));
      if (aRun.getState () == ERunState.HANDED_OVER)
      {
        if (aRun.getDeliveryStatus () == EReportDeliveryStatus.FAILED)
          aFindings.add (new Finding (ESeverity.ERROR,
                                      _getRunText (aWPEC,
                                                   aRun,
                                                   "the Access Point could not deliver the report - decide whether to create a replacement")));
        if (RunPlanningHelper.isSentLate (aRun))
          aFindings.add (new Finding (ESeverity.WARN,
                                      _getRunText (aWPEC,
                                                   aRun,
                                                   "sent late - OpenPeppol does not process reports received after the deadline")));
      }
      if (RunPlanningHelper.isBeforeDeadline (aRun.getPeriod (), aNow))
      {
        final long nLateItems = RunUIHelper.getLateItemCount (aRun);
        if (nLateItems > 0)
          aFindings.add (new Finding (ESeverity.WARN,
                                      _getRunText (aWPEC,
                                                   aRun,
                                                   nLateItems +
                                                         " late items are not part of the report - a replacement is possible until " +
                                                         RunUIHelper.getDeadline (aRun))));
      }
    }
  }

  private static void _addSourceFindings (@NonNull final ICommonsList <CollectorSource> aSources,
                                          @NonNull final OffsetDateTime aNow,
                                          @NonNull final ICommonsList <Finding> aFindings)
  {
    for (final CollectorSource aSource : aSources)
      if (aSource.isEnabled () && !aSource.isOwnReportingOffConfirmed ())
        aFindings.add (new Finding (ESeverity.ERROR,
                                    new HCTextNode ("Source '" +
                                                    aSource.getSourceID () +
                                                    "': nobody confirmed that its own report creation is switched off - OpenPeppol may receive two reports")));
    final String sSilence = CompletenessHelper.getSilenceWarning (aSources, aNow, CollectorConfig.getCompletenessMaxSilence ());
    if (sSilence != null)
      aFindings.add (new Finding (ESeverity.WARN, new HCTextNode (sSilence)));
  }

  @NonNull
  private IHCNode _createFindingBox (@NonNull final Finding aFinding)
  {
    return switch (aFinding.eSeverity ())
    {
      case ERROR -> error (aFinding.aContent ());
      case WARN -> warn (aFinding.aContent ());
      default -> info (aFinding.aContent ());
    };
  }

  @NonNull
  private static IHCNode _getLateItems (@NonNull final CollectorRun aRun)
  {
    final long nLateItems = RunUIHelper.getLateItemCount (aRun);
    return new HCTextNode (nLateItems < 0 ? "-" : Long.toString (nLateItems));
  }

  @Override
  protected void fillContent (@NonNull final WebPageExecutionContext aWPEC)
  {
    final HCNodeList aNodeList = aWPEC.getNodeList ();
    final Locale aDisplayLocale = aWPEC.getDisplayLocale ();
    final OffsetDateTime aNow = OffsetDateTime.now (ZoneOffset.UTC);
    final YearMonth aCurrentMonth = YearMonth.now (Clock.systemUTC ());

    // Warn as long as the predefined administrator still uses the default password
    final IUser aUser = aWPEC.getLoggedInUser ();
    if (aUser != null &&
        CApp.USER_ADMINISTRATOR_ID.equals (aUser.getID ()) &&
        PhotonSecurityManager.getUserMgr ()
                             .areUserIDAndPasswordValid (aUser.getID (), CApp.USER_ADMINISTRATOR_PASSWORD))
    {
      aNodeList.addChild (warn ("The administrator still uses the default password. ").addChild (new HCA (aWPEC.getLinkToMenuItem (CMenuSecure.MENU_ACCOUNT_CHANGE_PASSWORD)).addChild ("Change it now"))
                                                                                      .addChild ("."));
    }

    aNodeList.addChild (p ("Welcome to the Peppol Reporting Collector. Version " +
                           CCollectorVersion.BUILD_VERSION +
                           ", built " +
                           CCollectorVersion.BUILD_TIMESTAMP));

    final ICommonsList <CollectorRun> aAllRuns = CollectorDBManager.getRunMgr ().getAllRuns (MAX_RUNS_CHECKED);
    final ICommonsMap <String, CollectorRun> aLatestRuns = new CommonsHashMap <> ();
    for (final CollectorRun aRun : aAllRuns)
    {
      final CollectorRun aOther = aLatestRuns.get (_getKey (aRun));
      if (aOther == null || aRun.getGeneration () > aOther.getGeneration ())
        aLatestRuns.put (_getKey (aRun), aRun);
    }
    final YearMonth aFirstPeriodShown = aCurrentMonth.minusMonths (PAST_PERIODS_SHOWN);
    final ICommonsList <CollectorSource> aSources = CollectorDBManager.getSourceMgr ().getAllSources ();

    // What needs attention
    final ICommonsList <Finding> aFindings = new CommonsArrayList <> ();
    _addSourceFindings (aSources, aNow, aFindings);
    for (final CollectorRun aRun : aAllRuns)
      _addRunFindings (aWPEC,
                       aRun,
                       aLatestRuns.get (_getKey (aRun)) == aRun,
                       !aRun.getPeriod ().isBefore (aFirstPeriodShown),
                       aNow,
                       aFindings);
    aNodeList.addChild (h2 ("Attention"));
    if (aFindings.isEmpty ())
      aNodeList.addChild (success ("Nothing needs attention."));
    else
      for (final ESeverity eSeverity : ESeverity.values ())
        for (final Finding aFinding : aFindings)
          if (aFinding.eSeverity () == eSeverity)
            aNodeList.addChild (_createFindingBox (aFinding));

    // Periods
    aNodeList.addChild (h2 ("Periods"));
    aNodeList.addChild (p ("Deadline: end of day " +
                           RunPlanningHelper.DEADLINE_DAY_OF_MONTH +
                           " of the following month (UTC). Sending profile: '" +
                           CollectorSendingManager.getProfileID () +
                           "'." +
                           (CollectorConfig.isScheduleEnabled () ? " The runs of a month are created from day " +
                                                                   CollectorConfig.getScheduleDayOfMonth () +
                                                                   " of the following month."
                                                                 : " The monthly schedule is switched off - an operator creates the runs.")));
    {
      final BootstrapTable aTable = new BootstrapTable (new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol ());
      aTable.addHeaderRow ()
            .addCells ("Period",
                       "Report",
                       "Deadline",
                       "Generation",
                       "State",
                       "Delivery status",
                       "Handed over",
                       "Items",
                       "Late items");
      for (YearMonth aPeriod = aCurrentMonth; !aPeriod.isBefore (aFirstPeriodShown); aPeriod = aPeriod.minusMonths (1))
        for (final EPeppolReportType eReportType : EPeppolReportType.values ())
        {
          final HCRow aRow = aTable.addBodyRow ();
          aRow.addCell (aPeriod.toString ());
          aRow.addCell (RunUIHelper.getReportTypeName (eReportType));
          aRow.addCell (RunUIHelper.getDT (RunPlanningHelper.getDeadlineEnd (aPeriod).minusSeconds (1)));
          final CollectorRun aRun = aLatestRuns.get (aPeriod + " " + eReportType.getID ());
          if (aRun == null)
          {
            aRow.addCell (aPeriod.equals (aCurrentMonth) ? "The period is not over" : "No run");
            aRow.addCells ("-", "-", "-", "-", "-", "-");
            continue;
          }
          aRow.addCell (new HCA (RunUIHelper.getViewURL (aWPEC, aRun)).addChild (Integer.toString (aRun.getGeneration ())));
          aRow.addCell (aRun.getState ().getID () + (aRun.isHold () ? " (held)" : ""));
          aRow.addCell (RunUIHelper.getDeliveryStatus (aRun));
          aRow.addCell (RunUIHelper.getDT (aRun.getSubmittedDT ()) + (RunPlanningHelper.isSentLate (aRun) ? " (sent late)" : ""));
          aRow.addCell (aRun.getItemCount () == null ? "-" : aRun.getItemCount ().toString ());
          aRow.addCell (_getLateItems (aRun));
        }
      aNodeList.addChild (aTable);
    }

    // Sources
    aNodeList.addChild (h2 ("Sources"));
    if (aSources.isEmpty ())
      aNodeList.addChild (info ("No source is registered yet - an administrator adds them on the page \"Sources\"."));
    else
    {
      final Duration aMaxSilence = CollectorConfig.getCompletenessMaxSilence ();
      final BootstrapTable aTable = new BootstrapTable (new HCCol (), new HCCol (), new HCCol (), new HCCol (), new HCCol ());
      aTable.addHeaderRow ().addCells ("Source", "Enabled?", "Last submission", "Own report creation off?", "Status");
      for (final CollectorSource aSource : aSources)
      {
        final HCRow aRow = aTable.addBodyRow ();
        aRow.addCell (aSource.getSourceID () +
                      (aSource.getDisplayName ().isEmpty () ? "" : " (" + aSource.getDisplayName () + ")"));
        aRow.addCell (EPhotonCoreText.getYesOrNo (aSource.isEnabled (), aDisplayLocale));
        aRow.addCell (RunUIHelper.getDT (aSource.getLastSubmissionDT ()));
        aRow.addCell (aSource.isOwnReportingOffConfirmed () ? "confirmed " + RunUIHelper.getDT (aSource.getOwnReportingOffDT ())
                                                           : "not confirmed");
        final String sStatus;
        if (!aSource.isEnabled ())
          sStatus = "disabled";
        else
          if (aSource.getLastSubmissionDT () == null || aSource.getLastSubmissionDT ().isBefore (aNow.minus (aMaxSilence)))
            sStatus = "silent";
          else
            sStatus = "ok";
        aRow.addCell (sStatus);
      }
      aNodeList.addChild (aTable);
    }

  }
}
