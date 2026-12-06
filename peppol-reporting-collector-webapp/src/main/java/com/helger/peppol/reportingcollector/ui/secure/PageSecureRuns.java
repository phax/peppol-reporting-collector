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
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.compare.ESortOrder;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.base.string.StringParser;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.html.hc.html.forms.HCCheckBox;
import com.helger.html.hc.html.forms.HCEdit;
import com.helger.html.hc.html.grouping.HCPre;
import com.helger.html.hc.html.tabular.HCRow;
import com.helger.html.hc.html.tabular.HCTable;
import com.helger.html.hc.html.textlevel.HCA;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.run.CompletenessHelper;
import com.helger.peppol.reportingcollector.run.RunPlanningHelper;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.photon.bootstrap5.button.BootstrapButton;
import com.helger.photon.bootstrap5.buttongroup.BootstrapButtonToolbar;
import com.helger.photon.bootstrap5.form.BootstrapForm;
import com.helger.photon.bootstrap5.form.BootstrapFormGroup;
import com.helger.photon.bootstrap5.form.BootstrapViewForm;
import com.helger.photon.bootstrap5.pages.AbstractBootstrapWebPageForm;
import com.helger.photon.bootstrap5.pages.handler.AbstractBootstrapWebPageActionHandlerWithQuery;
import com.helger.photon.bootstrap5.uictrls.datatables.BootstrapDTColAction;
import com.helger.photon.bootstrap5.uictrls.datatables.BootstrapDataTables;
import com.helger.photon.core.EPhotonCoreText;
import com.helger.photon.core.form.FormErrorList;
import com.helger.photon.core.form.RequestField;
import com.helger.photon.core.form.RequestFieldBoolean;
import com.helger.photon.security.util.SecurityHelper;
import com.helger.photon.uicore.css.CPageParam;
import com.helger.photon.uicore.icon.EDefaultIcon;
import com.helger.photon.uicore.page.EWebPageFormAction;
import com.helger.photon.uicore.page.WebPageExecutionContext;
import com.helger.photon.uictrls.datatables.DataTables;
import com.helger.photon.uictrls.datatables.column.DTCol;
import com.helger.url.ISimpleURL;

/**
 * The report runs (ADR 0010). Every user may see them; only administrators may create a run
 * ("create report") and release a waiting replacement ("hand over anyway", ADR 0017). The worker of
 * an instance does the work; this page only inserts and updates rows.
 *
 * @author Philip Helger
 */
public final class PageSecureRuns extends AbstractBootstrapWebPageForm <CollectorRun, WebPageExecutionContext>
{
  private static final Logger LOGGER = LoggerFactory.getLogger (PageSecureRuns.class);

  private static final String FIELD_PERIOD = "period";
  private static final String FIELD_TSR = "tsr";
  private static final String FIELD_EUSR = "eusr";
  private static final String FIELD_HOLD = "hold";
  private static final String ACTION_HAND_OVER_ANYWAY = "hand-over-anyway";
  private static final String ACTION_BUILD_ANYWAY = "build-anyway";
  private static final int MAX_RUNS_SHOWN = 500;
  private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT);

  public PageSecureRuns (@NonNull @Nonempty final String sID)
  {
    super (sID, "Runs");
    addCustomHandler (ACTION_HAND_OVER_ANYWAY,
                      new AbstractBootstrapWebPageActionHandlerWithQuery <CollectorRun, WebPageExecutionContext> (true,
                                                                                                                  ACTION_HAND_OVER_ANYWAY,
                                                                                                                  "hand-over-anyway-form")
                      {
                        @Override
                        protected void showQuery (@NonNull final WebPageExecutionContext aWPEC,
                                                  @NonNull final BootstrapForm aForm,
                                                  @Nullable final CollectorRun aSelectedObject)
                        {
                          aForm.addChild (question ("Hand the run " +
                                                    _getRunName (aSelectedObject) +
                                                    " over now, although " +
                                                    _getWaitReason (aSelectedObject) +
                                                    "? OpenPeppol only processes the latest report it receives: if the Access Point still sends an older generation afterwards, that one wins."));
                        }

                        @Override
                        protected void performAction (@NonNull final WebPageExecutionContext aWPEC,
                                                      @Nullable final CollectorRun aSelectedObject)
                        {
                          final String sUserID = aWPEC.getLoggedInUserID ();
                          if (StringHelper.isNotEmpty (sUserID) &&
                              CollectorDBManager.getRunMgr ()
                                                .setReleaseConfirmed (aSelectedObject.getRunID (), sUserID)
                                                .isChanged ())
                          {
                            LOGGER.info ("User '" +
                                         sUserID +
                                         "' released the run " +
                                         aSelectedObject.getRunID () +
                                         " for the hand-over");
                            aWPEC.postRedirectGetInternal (success ("The run " +
                                                                    _getRunName (aSelectedObject) +
                                                                    " was released. The worker hands it over."));
                          }
                          else
                            aWPEC.postRedirectGetInternal (error ("The run " +
                                                                  _getRunName (aSelectedObject) +
                                                                  " could not be released - its state changed meanwhile."));
                        }
                      });
    addCustomHandler (ACTION_BUILD_ANYWAY,
                      new AbstractBootstrapWebPageActionHandlerWithQuery <CollectorRun, WebPageExecutionContext> (true,
                                                                                                                  ACTION_BUILD_ANYWAY,
                                                                                                                  "build-anyway-form")
                      {
                        @Override
                        protected void showQuery (@NonNull final WebPageExecutionContext aWPEC,
                                                  @NonNull final BootstrapForm aForm,
                                                  @Nullable final CollectorRun aSelectedObject)
                        {
                          aForm.addChild (question ("Build the report of the run " +
                                                    _getRunName (aSelectedObject) +
                                                    " now, although " +
                                                    _getBuildBlockReason (aSelectedObject) +
                                                    "? Items that arrive later are not part of it; they are shown as late items."));
                        }

                        @Override
                        protected void performAction (@NonNull final WebPageExecutionContext aWPEC,
                                                      @Nullable final CollectorRun aSelectedObject)
                        {
                          final String sUserID = aWPEC.getLoggedInUserID ();
                          if (StringHelper.isNotEmpty (sUserID) &&
                              CollectorDBManager.getRunMgr ()
                                                .setCompletenessOverride (aSelectedObject.getRunID (), sUserID)
                                                .isChanged ())
                          {
                            LOGGER.info ("User '" +
                                         sUserID +
                                         "' released the run " +
                                         aSelectedObject.getRunID () +
                                         " for the build although the completeness check blocks it");
                            aWPEC.postRedirectGetInternal (success ("The run " +
                                                                    _getRunName (aSelectedObject) +
                                                                    " was released. The worker builds the report."));
                          }
                          else
                            aWPEC.postRedirectGetInternal (error ("The run " +
                                                                  _getRunName (aSelectedObject) +
                                                                  " could not be released - its state changed meanwhile."));
                        }
                      });
  }

  @NonNull
  private static String _getDT (@Nullable final OffsetDateTime aDT)
  {
    return aDT == null ? "-" : DTF.format (aDT.withOffsetSameInstant (ZoneOffset.UTC));
  }

  @NonNull
  private static String _getReportTypeName (@NonNull final EPeppolReportType eReportType)
  {
    return switch (eReportType)
    {
      case TSR_V10 -> "TSR 1.0";
      case EUSR_V11 -> "EUSR 1.1";
      default -> eReportType.getID ();
    };
  }

  @NonNull
  private static String _getRunName (@NonNull final CollectorRun aRun)
  {
    return _getReportTypeName (aRun.getReportType ()) +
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
  private static String _getWaitReason (@NonNull final CollectorRun aRun)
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
  private static String _getBuildBlockReason (@NonNull final CollectorRun aRun)
  {
    if (aRun.getState () != ERunState.PLANNED || !CollectorConfig.isCompletenessBlock ())
      return null;
    return CompletenessHelper.getBuildBlockReason (aRun,
                                                   CollectorDBManager.getSourceMgr ().getAllSources (),
                                                   true,
                                                   OffsetDateTime.now (ZoneOffset.UTC));
  }

  @NonNull
  private static String _getDeliveryStatus (@NonNull final CollectorRun aRun)
  {
    if (aRun.getState () != ERunState.HANDED_OVER)
      return "-";
    if (aRun.getDeliveryStatus () == null)
      return aRun.getNextAttemptDT () != null ? "not known yet" : "not tracked";
    return aRun.getDeliveryStatus ().getID () +
           (aRun.getDeliveryStatusRaw () != null ? " (" + aRun.getDeliveryStatusRaw () + ")" : "");
  }

  @NonNull
  private static ISimpleURL _createActionURL (@NonNull final WebPageExecutionContext aWPEC,
                                              @NonNull final CollectorRun aRun,
                                              @NonNull final String sAction)
  {
    return aWPEC.getSelfHref ().add (CPageParam.PARAM_ACTION, sAction).add (CPageParam.PARAM_OBJECT, aRun.getID ());
  }

  @Override
  @Nullable
  protected CollectorRun getSelectedObject (@NonNull final WebPageExecutionContext aWPEC, @Nullable final String sID)
  {
    final long nID = StringParser.parseLong (sID, -1);
    return nID < 0 ? null : CollectorDBManager.getRunMgr ().getRunOfID (nID);
  }

  @Override
  protected boolean isActionAllowed (@NonNull final WebPageExecutionContext aWPEC,
                                     @NonNull final EWebPageFormAction eFormAction,
                                     @Nullable final CollectorRun aSelectedObject)
  {
    if (eFormAction.isView ())
      return true;
    // Runs are never changed or deleted by hand
    if (eFormAction.isCreate ())
      return SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID);
    if (eFormAction == EWebPageFormAction.CUSTOM && aWPEC.hasAction (ACTION_HAND_OVER_ANYWAY))
      return aSelectedObject != null &&
             SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID) &&
             _getWaitReason (aSelectedObject) != null;
    if (eFormAction == EWebPageFormAction.CUSTOM && aWPEC.hasAction (ACTION_BUILD_ANYWAY))
      return aSelectedObject != null &&
             SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID) &&
             _getBuildBlockReason (aSelectedObject) != null;
    return false;
  }

  @Override
  protected void modifyViewToolbar (@NonNull final WebPageExecutionContext aWPEC,
                                    @NonNull final CollectorRun aSelectedObject,
                                    @NonNull final BootstrapButtonToolbar aToolbar)
  {
    if (SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID) && _getWaitReason (aSelectedObject) != null)
      aToolbar.addChild (new BootstrapButton ().addChild ("Hand over anyway")
                                               .setOnClick (_createActionURL (aWPEC,
                                                                              aSelectedObject,
                                                                              ACTION_HAND_OVER_ANYWAY))
                                               .setIcon (EDefaultIcon.YES));
    if (SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID) && _getBuildBlockReason (aSelectedObject) != null)
      aToolbar.addChild (new BootstrapButton ().addChild ("Build anyway")
                                               .setOnClick (_createActionURL (aWPEC, aSelectedObject, ACTION_BUILD_ANYWAY))
                                               .setIcon (EDefaultIcon.YES));
  }

  @Override
  protected void showSelectedObject (@NonNull final WebPageExecutionContext aWPEC,
                                     @NonNull final CollectorRun aSelectedObject)
  {
    final HCNodeList aNodeList = aWPEC.getNodeList ();
    final Locale aDisplayLocale = aWPEC.getDisplayLocale ();

    aNodeList.addChild (getUIHandler ().createActionHeader ("Run " + _getRunName (aSelectedObject)));

    final BootstrapViewForm aForm = new BootstrapViewForm ();
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Period")
                                                 .setCtrl (aSelectedObject.getPeriod ().toString ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Report type")
                                                 .setCtrl (_getReportTypeName (aSelectedObject.getReportType ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Generation")
                                                 .setCtrl (Integer.toString (aSelectedObject.getGeneration ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("State").setCtrl (aSelectedObject.getState ().getID ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Create only (hold)?")
                                                 .setCtrl (EPhotonCoreText.getYesOrNo (aSelectedObject.isHold (),
                                                                                       aDisplayLocale)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Items")
                                                 .setCtrl (aSelectedObject.getItemCount () == null ? "-"
                                                                                                   : aSelectedObject.getItemCount ()
                                                                                                                    .toString ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Items received until")
                                                 .setCtrl (_getDT (aSelectedObject.getItemsUntilDT ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Report ID")
                                                 .setCtrl (StringHelper.getNotEmpty (aSelectedObject.getReportID (),
                                                                                     "-")));
    final String sBlockReason = _getBuildBlockReason (aSelectedObject);
    if (sBlockReason != null)
    {
      final String sText = "The build waits: " + sBlockReason;
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Waiting")
                                                   .setCtrl (CompletenessHelper.isBlockAnError (aSelectedObject,
                                                                                                OffsetDateTime.now (ZoneOffset.UTC)) ? error (sText)
                                                                                                                                     : warn (sText)));
    }
    if (aSelectedObject.getCompletenessOverrideBy () != null)
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Build released by")
                                                   .setCtrl (aSelectedObject.getCompletenessOverrideBy ()));
    if (StringHelper.isNotEmpty (aSelectedObject.getCompletenessWarning ()))
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Completeness check")
                                                   .setCtrl (new HCPre ().addChild (aSelectedObject.getCompletenessWarning ())));
    final String sWaitReason = _getWaitReason (aSelectedObject);
    if (sWaitReason != null)
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Waiting")
                                                   .setCtrl ("The hand-over waits: " + sWaitReason));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Sending profile")
                                                 .setCtrl (StringHelper.getNotEmpty (aSelectedObject.getSendingProfile (),
                                                                                     "-")));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Message ID")
                                                 .setCtrl (StringHelper.getNotEmpty (aSelectedObject.getSbdhInstanceID (),
                                                                                     "-")));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Handed over")
                                                 .setCtrl (_getDT (aSelectedObject.getSubmittedDT ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Sending report ID")
                                                 .setCtrl (StringHelper.getNotEmpty (aSelectedObject.getSendingReportID (),
                                                                                     "-")));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Delivery status")
                                                 .setCtrl (_getDeliveryStatus (aSelectedObject) +
                                                           (aSelectedObject.getDeliveryStatusDT () != null ? ", queried " +
                                                                                                             _getDT (aSelectedObject.getDeliveryStatusDT ())
                                                                                                           : "")));
    if (aSelectedObject.getReleaseConfirmedBy () != null)
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Released by")
                                                   .setCtrl (aSelectedObject.getReleaseConfirmedBy ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Failed attempts")
                                                 .setCtrl (Integer.toString (aSelectedObject.getAttemptCount ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Next attempt")
                                                 .setCtrl (_getDT (aSelectedObject.getNextAttemptDT ())));
    if (StringHelper.isNotEmpty (aSelectedObject.getLastError ()))
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Last error")
                                                   .setCtrl (new HCPre ().addChild (aSelectedObject.getLastError ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Held by instance")
                                                 .setCtrl (aSelectedObject.getLeaseOwner () == null ? "-"
                                                                                                    : aSelectedObject.getLeaseOwner () +
                                                                                                      " until " +
                                                                                                      _getDT (aSelectedObject.getLeaseUntil ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Created")
                                                 .setCtrl (_getDT (aSelectedObject.getCreatedDT ()) +
                                                           " by '" +
                                                           aSelectedObject.getCreatedBy () +
                                                           "'"));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Completed")
                                                 .setCtrl (_getDT (aSelectedObject.getCompletedDT ())));
    aNodeList.addChild (aForm);
  }

  @Override
  protected void showInputForm (@NonNull final WebPageExecutionContext aWPEC,
                                @Nullable final CollectorRun aSelectedObject,
                                @NonNull final BootstrapForm aForm,
                                final boolean bFormSubmitted,
                                @NonNull final EWebPageFormAction eFormAction,
                                @NonNull final FormErrorList aFormErrors)
  {
    aForm.addChild (getUIHandler ().createActionHeader ("Create report"));
    aForm.addChild (info ("The worker creates, validates and stores the report within the next worker interval. " +
                          "A new generation can be created here only after the latest one is INVALID or FAILED."));

    final YearMonth aPreviousMonth = YearMonth.now (Clock.systemUTC ()).minusMonths (1);
    aForm.addFormGroup (new BootstrapFormGroup ().setLabelMandatory ("Period")
                                                 .setCtrl (new HCEdit (new RequestField (FIELD_PERIOD,
                                                                                         aPreviousMonth.toString ())).setMaxLength (7))
                                                 .setHelpText ("The reporting month as YYYY-MM, e.g. " +
                                                               aPreviousMonth +
                                                               ". The month must be over (UTC).")
                                                 .setErrorList (aFormErrors.getListOfField (FIELD_PERIOD)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("TSR")
                                                 .setCtrl (new HCCheckBox (new RequestFieldBoolean (FIELD_TSR, true)))
                                                 .setHelpText ("Create the Transaction Statistics Report")
                                                 .setErrorList (aFormErrors.getListOfField (FIELD_TSR)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("EUSR")
                                                 .setCtrl (new HCCheckBox (new RequestFieldBoolean (FIELD_EUSR, true)))
                                                 .setHelpText ("Create the End User Statistics Report")
                                                 .setErrorList (aFormErrors.getListOfField (FIELD_EUSR)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Create only (hold)?")
                                                 .setCtrl (new HCCheckBox (new RequestFieldBoolean (FIELD_HOLD, false)))
                                                 .setHelpText ("Stop after the report was created until an operator releases the run")
                                                 .setErrorList (aFormErrors.getListOfField (FIELD_HOLD)));
  }

  @Override
  protected void validateAndSaveInputParameters (@NonNull final WebPageExecutionContext aWPEC,
                                                 @Nullable final CollectorRun aSelectedObject,
                                                 @NonNull final FormErrorList aFormErrors,
                                                 @NonNull final EWebPageFormAction eFormAction)
  {
    final IRunManager aRunMgr = CollectorDBManager.getRunMgr ();
    final String sPeriod = aWPEC.params ().getAsStringTrimmed (FIELD_PERIOD);
    final boolean bTSR = aWPEC.params ().isCheckBoxChecked (FIELD_TSR, false);
    final boolean bEUSR = aWPEC.params ().isCheckBoxChecked (FIELD_EUSR, false);
    final boolean bHold = aWPEC.params ().isCheckBoxChecked (FIELD_HOLD, false);

    YearMonth aPeriod = null;
    if (StringHelper.isEmpty (sPeriod))
      aFormErrors.addFieldError (FIELD_PERIOD, "The period must not be empty.");
    else
    {
      try
      {
        aPeriod = YearMonth.parse (sPeriod);
        if (!RunPlanningHelper.isPeriodOver (aPeriod, Clock.systemUTC ()))
          aFormErrors.addFieldError (FIELD_PERIOD, "The period " + aPeriod + " is not over yet.");
      }
      catch (final DateTimeParseException ex)
      {
        aFormErrors.addFieldError (FIELD_PERIOD, "The period must have the format YYYY-MM.");
      }
    }

    if (!bTSR && !bEUSR)
      aFormErrors.addFieldError (FIELD_TSR, "Select at least one report.");

    final ICommonsList <EPeppolReportType> aReportTypes = new CommonsArrayList <> ();
    if (bTSR)
      aReportTypes.add (EPeppolReportType.TSR_V10);
    if (bEUSR)
      aReportTypes.add (EPeppolReportType.EUSR_V11);

    final ICommonsList <Integer> aGenerations = new CommonsArrayList <> ();
    if (aPeriod != null && aFormErrors.isEmpty ())
    {
      final ICommonsList <CollectorRun> aRunsOfPeriod = aRunMgr.getAllRunsOfPeriod (aPeriod);
      for (final EPeppolReportType eReportType : aReportTypes)
      {
        final CollectorRun aLatest = RunPlanningHelper.getLatestRun (aRunsOfPeriod, eReportType);
        final int nGeneration = RunPlanningHelper.getNextManualGeneration (aLatest);
        if (nGeneration == 0)
          aFormErrors.addFieldError (eReportType == EPeppolReportType.TSR_V10 ? FIELD_TSR : FIELD_EUSR,
                                     "The run " +
                                                                                                        _getRunName (aLatest) +
                                                                                                        " is in state " +
                                                                                                        aLatest.getState ()
                                                                                                               .getID () +
                                                                                                        ".");
        aGenerations.add (Integer.valueOf (nGeneration));
      }
    }

    if (aFormErrors.isEmpty ())
    {
      final String sUserID = aWPEC.getLoggedInUserID ();
      final ICommonsList <String> aCreated = new CommonsArrayList <> ();
      for (int i = 0; i < aReportTypes.size (); ++i)
      {
        final EPeppolReportType eReportType = aReportTypes.get (i);
        final int nGeneration = aGenerations.get (i).intValue ();
        if (aRunMgr.createRunIfAbsent (aPeriod, eReportType, nGeneration, bHold, sUserID).isChanged ())
        {
          LOGGER.info ("User '" +
                       sUserID +
                       "' created the run " +
                       eReportType.getID () +
                       " " +
                       aPeriod +
                       " generation " +
                       nGeneration +
                       (bHold ? " (hold)" : ""));
          aCreated.add (_getReportTypeName (eReportType) + " generation " + nGeneration);
        }
      }
      if (aCreated.size () == aReportTypes.size ())
        aWPEC.postRedirectGetInternal (success ("The runs of " +
                                                aPeriod +
                                                " were created: " +
                                                StringImplode.imploder ().source (aCreated).separator (", ").build () +
                                                ". The worker creates the reports."));
      else
        aWPEC.postRedirectGetInternal (error ("Not all runs of " +
                                              aPeriod +
                                              " could be created - another user may have created them at the same time. Created: " +
                                              (aCreated.isEmpty () ? "none"
                                                                   : StringImplode.imploder ()
                                                                                  .source (aCreated)
                                                                                  .separator (", ")
                                                                                  .build ())));
    }
  }

  @Override
  protected void showListOfExistingObjects (@NonNull final WebPageExecutionContext aWPEC)
  {
    final Locale aDisplayLocale = aWPEC.getDisplayLocale ();
    final HCNodeList aNodeList = aWPEC.getNodeList ();

    aNodeList.addChild (info ("Every report of a period is a run. The worker of an instance creates, validates and stores the report of a run in state PLANNED " +
                              "(an INVALID report is never sent) and hands it over with the sending profile '" +
                              CollectorSendingManager.getProfileID () +
                              "'. The delivery status is that of the Access Point; a run stays HANDED_OVER whatever it is."));

    if (isActionAllowed (aWPEC, EWebPageFormAction.CREATE, null))
    {
      final BootstrapButtonToolbar aToolbar = new BootstrapButtonToolbar (aWPEC);
      aToolbar.addChild (new BootstrapButton ().addChild ("Create report")
                                               .setOnClick (createCreateURL (aWPEC))
                                               .setIcon (EDefaultIcon.NEW));
      aNodeList.addChild (aToolbar);
    }

    final HCTable aTable = new HCTable (new DTCol ("Period").setInitialSorting (ESortOrder.DESCENDING),
                                        new DTCol ("Report"),
                                        new DTCol ("Generation"),
                                        new DTCol ("State"),
                                        new DTCol ("Hold?"),
                                        new DTCol ("Items"),
                                        new DTCol ("Delivery status"),
                                        new DTCol ("Failed attempts"),
                                        new DTCol ("Created"),
                                        new BootstrapDTColAction (aDisplayLocale)).setID (getID ());
    for (final CollectorRun aRun : CollectorDBManager.getRunMgr ().getAllRuns (MAX_RUNS_SHOWN))
    {
      final HCRow aRow = aTable.addBodyRow ();
      aRow.addCell (new HCA (createViewURL (aWPEC, aRun)).addChild (aRun.getPeriod ().toString ()));
      aRow.addCell (_getReportTypeName (aRun.getReportType ()));
      aRow.addCell (Integer.toString (aRun.getGeneration ()));
      aRow.addCell (aRun.getState ().getID ());
      aRow.addCell (EPhotonCoreText.getYesOrNo (aRun.isHold (), aDisplayLocale));
      aRow.addCell (aRun.getItemCount () == null ? "-" : aRun.getItemCount ().toString ());
      aRow.addCell (_getDeliveryStatus (aRun));
      aRow.addCell (Integer.toString (aRun.getAttemptCount ()));
      aRow.addCell (_getDT (aRun.getCreatedDT ()));
      aRow.addCell (createEmptyAction ());
    }

    final DataTables aDataTables = BootstrapDataTables.createDefaultDataTables (aWPEC, aTable);
    aNodeList.addChild (aTable).addChild (aDataTables);
  }
}
