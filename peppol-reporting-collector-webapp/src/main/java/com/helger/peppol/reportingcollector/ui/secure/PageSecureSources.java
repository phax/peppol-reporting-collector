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
import java.util.UUID;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.compare.ESortOrder;
import com.helger.base.string.StringHelper;
import com.helger.html.hc.html.forms.HCCheckBox;
import com.helger.html.hc.html.forms.HCEdit;
import com.helger.html.hc.html.grouping.HCLI;
import com.helger.html.hc.html.grouping.HCOL;
import com.helger.html.hc.html.grouping.HCPre;
import com.helger.html.hc.html.tabular.HCRow;
import com.helger.html.hc.html.tabular.HCTable;
import com.helger.html.hc.html.textlevel.HCA;
import com.helger.html.hc.html.textlevel.HCCode;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.html.hc.impl.HCTextNode;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;
import com.helger.peppol.reportingcollector.ingest.IngestController;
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
 * The sources (Access Point deployments) with their tokens and the mandatory checklist (ADR 0005,
 * Ingest API page, Q23). Every user may see the sources; only administrators may create and change
 * them. A token is shown exactly once, directly in the response, and never stored.
 *
 * @author Philip Helger
 */
public final class PageSecureSources extends AbstractBootstrapWebPageForm <CollectorSource, WebPageExecutionContext>
{
  private static final Logger LOGGER = LoggerFactory.getLogger (PageSecureSources.class);

  private static final String FIELD_SOURCE_ID = "sourceid";
  private static final String FIELD_DISPLAY_NAME = "displayname";
  private static final String FIELD_ENABLED = "enabled";
  private static final String ACTION_ROTATE_TOKEN = "rotate-token";
  private static final String ACTION_CONFIRM_OWN_REPORTING_OFF = "confirm-own-reporting-off";
  private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT);

  public PageSecureSources (@NonNull @Nonempty final String sID)
  {
    super (sID, "Sources");
    addCustomHandler (ACTION_ROTATE_TOKEN,
                      new AbstractBootstrapWebPageActionHandlerWithQuery <CollectorSource, WebPageExecutionContext> (true,
                                                                                                                     ACTION_ROTATE_TOKEN,
                                                                                                                     "rotate-token-form")
                      {
                        @Override
                        protected void showQuery (@NonNull final WebPageExecutionContext aWPEC,
                                                  @NonNull final BootstrapForm aForm,
                                                  @Nullable final CollectorSource aSelectedObject)
                        {
                          aForm.addChild (question ("Replace the token of the source '" +
                                                    aSelectedObject.getSourceID () +
                                                    "'? The current token stops working at once, and the Access Point gets HTTP 401 until the new token is configured there."));
                        }

                        @Override
                        protected void performAction (@NonNull final WebPageExecutionContext aWPEC,
                                                      @Nullable final CollectorSource aSelectedObject)
                        {
                          final String sToken = SourceTokenHelper.createToken ();
                          if (CollectorDBManager.getSourceMgr ()
                                                .rotateToken (aSelectedObject.getSourceID (),
                                                              SourceTokenHelper.getTokenHash (sToken))
                                                .isChanged ())
                          {
                            LOGGER.info ("The token of source '" + aSelectedObject.getSourceID () + "' was replaced");
                            aWPEC.getNodeList ()
                                 .addChild (_createTokenBox (aSelectedObject.getSourceID (), sToken, false));
                          }
                          else
                            aWPEC.getNodeList ()
                                 .addChild (error ("Failed to replace the token of the source '" +
                                                   aSelectedObject.getSourceID () +
                                                   "'."));
                        }
                      });
    addCustomHandler (ACTION_CONFIRM_OWN_REPORTING_OFF,
                      new AbstractBootstrapWebPageActionHandlerWithQuery <CollectorSource, WebPageExecutionContext> (true,
                                                                                                                     ACTION_CONFIRM_OWN_REPORTING_OFF,
                                                                                                                     "confirm-own-reporting-off-form")
                      {
                        @Override
                        protected void showQuery (@NonNull final WebPageExecutionContext aWPEC,
                                                  @NonNull final BootstrapForm aForm,
                                                  @Nullable final CollectorSource aSelectedObject)
                        {
                          aForm.addChild (question ("Do you confirm that the source '" +
                                                    aSelectedObject.getSourceID () +
                                                    "' creates and sends no TSR and EUSR itself any more (phoss AP: 'peppol.reporting.schedule.enabled=false')? " +
                                                    "OpenPeppol only uses the latest report it receives, so a report sent by the source itself silently replaces the complete report of the collector."));
                        }

                        @Override
                        protected void performAction (@NonNull final WebPageExecutionContext aWPEC,
                                                      @Nullable final CollectorSource aSelectedObject)
                        {
                          final String sUserID = aWPEC.getLoggedInUserID ();
                          if (StringHelper.isNotEmpty (sUserID) &&
                              CollectorDBManager.getSourceMgr ()
                                                .confirmOwnReportingOff (aSelectedObject.getSourceID (), sUserID)
                                                .isChanged ())
                          {
                            LOGGER.info ("User '" +
                                         sUserID +
                                         "' confirmed that source '" +
                                         aSelectedObject.getSourceID () +
                                         "' creates no reports itself");
                            aWPEC.postRedirectGetInternal (success ("The confirmation for the source '" +
                                                                    aSelectedObject.getSourceID () +
                                                                    "' was saved."));
                          }
                          else
                            aWPEC.postRedirectGetInternal (error ("Failed to save the confirmation for the source '" +
                                                                  aSelectedObject.getSourceID () +
                                                                  "'."));
                        }
                      });
  }

  @NonNull
  private static ISimpleURL _createActionURL (@NonNull final WebPageExecutionContext aWPEC,
                                              @NonNull final CollectorSource aSource,
                                              @NonNull final String sAction)
  {
    return aWPEC.getSelfHref ().add (CPageParam.PARAM_ACTION, sAction).add (CPageParam.PARAM_OBJECT, aSource.getID ());
  }

  @NonNull
  private static String _getDT (@Nullable final OffsetDateTime aDT)
  {
    return aDT == null ? "never" : DTF.format (aDT.withOffsetSameInstant (ZoneOffset.UTC));
  }

  /**
   * @return The properties for a phoss AP that sends to this collector. The URL is not known to the
   *         application (reverse proxy), so only the path is filled in.
   */
  @NonNull
  private static String _getAPConfiguration (@NonNull final String sSourceID, @Nullable final String sToken)
  {
    final String sSeatID = CollectorConfig.getSeatID ();
    return "peppol.reporting.backend=httpclient\n" +
           "peppol.reporting.httpclient.url=https://<host of the collector>" +
           IngestController.PATH +
           "\n" +
           "peppol.reporting.httpclient.token=" +
           (sToken != null ? sToken : "<token of the source>") +
           "\n" +
           "peppol.reporting.httpclient.seatid=" +
           (StringHelper.isNotEmpty (sSeatID) ? sSeatID : "<Seat ID>") +
           "\n" +
           "peppol.reporting.httpclient.sourceid=" +
           sSourceID +
           "\n" +
           "# phoss AP only: no local report creation and sending\n" +
           "peppol.reporting.schedule.enabled=false\n";
  }

  @NonNull
  private HCNodeList _createTokenBox (@NonNull final String sSourceID,
                                      @NonNull final String sToken,
                                      final boolean bCreated)
  {
    final HCNodeList ret = new HCNodeList ();
    ret.addChild (success ((bCreated ? "The source '" + sSourceID + "' was created."
                                     : "The token of the source '" + sSourceID + "' was replaced.") +
                           " The token is shown only now and cannot be shown again - store it in the configuration of the Access Point:"));
    ret.addChild (new HCPre ().addChild (_getAPConfiguration (sSourceID, sToken)));
    return ret;
  }

  @Override
  @Nullable
  protected CollectorSource getSelectedObject (@NonNull final WebPageExecutionContext aWPEC, @Nullable final String sID)
  {
    return CollectorDBManager.getSourceMgr ().getSourceOfID (sID);
  }

  @Override
  protected boolean isActionAllowed (@NonNull final WebPageExecutionContext aWPEC,
                                     @NonNull final EWebPageFormAction eFormAction,
                                     @Nullable final CollectorSource aSelectedObject)
  {
    if (eFormAction.isView ())
      return true;
    // There is no delete: the stored items refer to the source
    if (eFormAction.isDelete () || eFormAction.isUndelete () || eFormAction.isCopy ())
      return false;
    if (eFormAction == EWebPageFormAction.CUSTOM &&
        aWPEC.hasAction (ACTION_CONFIRM_OWN_REPORTING_OFF) &&
        aSelectedObject != null &&
        aSelectedObject.isOwnReportingOffConfirmed ())
      return false;
    // Create, edit, replace the token and confirm the checklist
    return SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID);
  }

  @NonNull
  private static HCOL _createChecklist (@NonNull final CollectorSource aSource)
  {
    final HCOL ret = new HCOL ();
    final HCLI aFirst = new HCLI ().addChild ("Own report creation and sending switched off (phoss AP: ")
                                   .addChild (new HCCode ().addChild ("peppol.reporting.schedule.enabled=false"))
                                   .addChild ("; other AP products: their equivalent) - ");
    ret.addItem (aFirst);
    aFirst.addChild (aSource.isOwnReportingOffConfirmed () ? "confirmed by '" +
                                                             aSource.getOwnReportingOffBy () +
                                                             "' on " +
                                                             _getDT (aSource.getOwnReportingOffDT ())
                                                           : "NOT confirmed yet");
    ret.addItem ("Reporting backend set to the collector, with Seat ID and source ID (see the configuration below)");
    ret.addItem ("Token stored in the configuration of the Access Point");
    ret.addItem ("A test transaction shows up in \"Last submission\" - " + _getDT (aSource.getLastSubmissionDT ()));
    return ret;
  }

  @Override
  protected void showSelectedObject (@NonNull final WebPageExecutionContext aWPEC,
                                     @NonNull final CollectorSource aSelectedObject)
  {
    final HCNodeList aNodeList = aWPEC.getNodeList ();
    final Locale aDisplayLocale = aWPEC.getDisplayLocale ();

    aNodeList.addChild (getUIHandler ().createActionHeader ("Source '" + aSelectedObject.getSourceID () + "'"));
    if (!aSelectedObject.isOwnReportingOffConfirmed ())
      aNodeList.addChild (error ("It is not confirmed yet that this source creates and sends no reports itself. " +
                                 "A report sent by the source silently replaces the complete report of the collector."));

    final BootstrapViewForm aForm = new BootstrapViewForm ();
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Source ID").setCtrl (aSelectedObject.getSourceID ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Display name")
                                                 .setCtrl (aSelectedObject.getDisplayName ()));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Enabled?")
                                                 .setCtrl (EPhotonCoreText.getYesOrNo (aSelectedObject.isEnabled (),
                                                                                       aDisplayLocale)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Created")
                                                 .setCtrl (_getDT (aSelectedObject.getCreatedDT ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Last submission")
                                                 .setCtrl (_getDT (aSelectedObject.getLastSubmissionDT ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Latest exchange date time")
                                                 .setCtrl (_getDT (aSelectedObject.getLastExchangeDT ())));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Stored items")
                                                 .setCtrl (Long.toString (CollectorDBManager.getItemMgr ()
                                                                                            .getItemCount (aSelectedObject.getSourceID ()))));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Checklist").setCtrl (_createChecklist (aSelectedObject)));
    aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Access Point configuration")
                                                 .setCtrl (new HCPre ().addChild (_getAPConfiguration (aSelectedObject.getSourceID (),
                                                                                                       null))));
    aNodeList.addChild (aForm);
  }

  @Override
  protected void modifyViewToolbar (@NonNull final WebPageExecutionContext aWPEC,
                                    @NonNull final CollectorSource aSelectedObject,
                                    @NonNull final BootstrapButtonToolbar aToolbar)
  {
    if (SecurityHelper.hasCurrentUserRole (CApp.ROLE_ADMIN_ID))
    {
      aToolbar.addChild (new BootstrapButton ().addChild ("Replace token")
                                               .setOnClick (_createActionURL (aWPEC,
                                                                              aSelectedObject,
                                                                              ACTION_ROTATE_TOKEN))
                                               .setIcon (EDefaultIcon.KEY));
      if (!aSelectedObject.isOwnReportingOffConfirmed ())
        aToolbar.addChild (new BootstrapButton ().addChild ("Confirm own reporting is off")
                                                 .setOnClick (_createActionURL (aWPEC,
                                                                                aSelectedObject,
                                                                                ACTION_CONFIRM_OWN_REPORTING_OFF))
                                                 .setIcon (EDefaultIcon.YES));
    }
  }

  @Override
  protected void showInputForm (@NonNull final WebPageExecutionContext aWPEC,
                                @Nullable final CollectorSource aSelectedObject,
                                @NonNull final BootstrapForm aForm,
                                final boolean bFormSubmitted,
                                @NonNull final EWebPageFormAction eFormAction,
                                @NonNull final FormErrorList aFormErrors)
  {
    final boolean bEdit = eFormAction.isEdit ();
    aForm.addChild (getUIHandler ().createActionHeader (bEdit ? "Edit source '" + aSelectedObject.getSourceID () + "'"
                                                              : "Create new source"));

    if (bEdit)
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Source ID").setCtrl (aSelectedObject.getSourceID ()));
    else
      aForm.addFormGroup (new BootstrapFormGroup ().setLabelMandatory ("Source ID")
                                                   .setCtrl (new HCEdit (new RequestField (FIELD_SOURCE_ID,
                                                                                           UUID.randomUUID ()
                                                                                               .toString ())).setMaxLength (CollectorSource.MAX_LEN_SOURCE_ID))
                                                   .setHelpText ("The ID the Access Point sends as 'peppol.reporting.httpclient.sourceid'. It cannot be changed later. At most " +
                                                                 CollectorSource.MAX_LEN_SOURCE_ID +
                                                                 " characters.")
                                                   .setErrorList (aFormErrors.getListOfField (FIELD_SOURCE_ID)));

    aForm.addFormGroup (new BootstrapFormGroup ().setLabelMandatory ("Display name")
                                                 .setCtrl (new HCEdit (new RequestField (FIELD_DISPLAY_NAME,
                                                                                         aSelectedObject != null ? aSelectedObject.getDisplayName ()
                                                                                                                 : null)).setMaxLength (CollectorSource.MAX_LEN_DISPLAY_NAME))
                                                 .setHelpText ("A name for humans, e.g. the name of the Access Point cluster")
                                                 .setErrorList (aFormErrors.getListOfField (FIELD_DISPLAY_NAME)));

    if (bEdit)
      aForm.addFormGroup (new BootstrapFormGroup ().setLabel ("Enabled?")
                                                   .setCtrl (new HCCheckBox (new RequestFieldBoolean (FIELD_ENABLED,
                                                                                                      aSelectedObject.isEnabled ())))
                                                   .setHelpText ("A disabled source gets HTTP 401 for every submission")
                                                   .setErrorList (aFormErrors.getListOfField (FIELD_ENABLED)));
  }

  @Override
  protected void validateAndSaveInputParameters (@NonNull final WebPageExecutionContext aWPEC,
                                                 @Nullable final CollectorSource aSelectedObject,
                                                 @NonNull final FormErrorList aFormErrors,
                                                 @NonNull final EWebPageFormAction eFormAction)
  {
    final boolean bEdit = eFormAction.isEdit ();
    final ISourceManager aSourceMgr = CollectorDBManager.getSourceMgr ();

    final String sSourceID = bEdit ? aSelectedObject.getSourceID ()
                                   : aWPEC.params ().getAsStringTrimmed (FIELD_SOURCE_ID);
    final String sDisplayName = aWPEC.params ().getAsStringTrimmed (FIELD_DISPLAY_NAME);
    final boolean bEnabled = bEdit ? aWPEC.params ().isCheckBoxChecked (FIELD_ENABLED, aSelectedObject.isEnabled ())
                                   : true;

    if (!bEdit)
    {
      if (StringHelper.isEmpty (sSourceID))
        aFormErrors.addFieldError (FIELD_SOURCE_ID, "The source ID must not be empty.");
      else
        if (sSourceID.length () > CollectorSource.MAX_LEN_SOURCE_ID)
          aFormErrors.addFieldError (FIELD_SOURCE_ID,
                                     "The source ID must not be longer than " +
                                                      CollectorSource.MAX_LEN_SOURCE_ID +
                                                      " characters.");
        else
          if (aSourceMgr.getSourceOfID (sSourceID) != null)
            aFormErrors.addFieldError (FIELD_SOURCE_ID, "Another source with this ID exists already.");
    }

    if (StringHelper.isEmpty (sDisplayName))
      aFormErrors.addFieldError (FIELD_DISPLAY_NAME, "The display name must not be empty.");
    else
      if (sDisplayName.length () > CollectorSource.MAX_LEN_DISPLAY_NAME)
        aFormErrors.addFieldError (FIELD_DISPLAY_NAME,
                                   "The display name must not be longer than " +
                                                       CollectorSource.MAX_LEN_DISPLAY_NAME +
                                                       " characters.");

    if (aFormErrors.isEmpty ())
    {
      if (bEdit)
      {
        if (aSourceMgr.updateSource (sSourceID, sDisplayName, bEnabled).isChanged ())
        {
          LOGGER.info ("Source '" + sSourceID + "' was changed: enabled=" + bEnabled);
          aWPEC.postRedirectGetInternal (success ("The source '" + sSourceID + "' was changed."));
        }
        else
          aWPEC.postRedirectGetInternal (error ("Failed to change the source '" + sSourceID + "'."));
      }
      else
      {
        final String sToken = SourceTokenHelper.createToken ();
        if (aSourceMgr.createSource (sSourceID, sDisplayName, SourceTokenHelper.getTokenHash (sToken)) != null)
        {
          LOGGER.info ("Source '" + sSourceID + "' was created");
          // Shown directly and not via the session, so that the token is not kept anywhere
          aWPEC.getNodeList ().addChild (_createTokenBox (sSourceID, sToken, true));
        }
        else
          aWPEC.getNodeList ().addChild (error ("Failed to create the source '" + sSourceID + "'."));
      }
    }
  }

  @Override
  protected void showListOfExistingObjects (@NonNull final WebPageExecutionContext aWPEC)
  {
    final Locale aDisplayLocale = aWPEC.getDisplayLocale ();
    final HCNodeList aNodeList = aWPEC.getNodeList ();

    aNodeList.addChild (info ("Every Access Point deployment that sends reporting items is a source with its own token. " +
                              "Every source must have its own report creation switched off."));

    if (isActionAllowed (aWPEC, EWebPageFormAction.CREATE, null))
    {
      final BootstrapButtonToolbar aToolbar = new BootstrapButtonToolbar (aWPEC);
      aToolbar.addChild (new BootstrapButton ().addChild ("Create new source")
                                               .setOnClick (createCreateURL (aWPEC))
                                               .setIcon (EDefaultIcon.NEW));
      aNodeList.addChild (aToolbar);
    }

    final HCTable aTable = new HCTable (new DTCol ("Source ID").setInitialSorting (ESortOrder.ASCENDING),
                                        new DTCol ("Display name"),
                                        new DTCol ("Enabled?"),
                                        new DTCol ("Own reporting off?"),
                                        new DTCol ("Last submission"),
                                        new DTCol ("Items"),
                                        new BootstrapDTColAction (aDisplayLocale)).setID (getID ());
    for (final CollectorSource aSource : CollectorDBManager.getSourceMgr ().getAllSources ())
    {
      final HCRow aRow = aTable.addBodyRow ();
      aRow.addCell (new HCA (createViewURL (aWPEC, aSource)).addChild (aSource.getSourceID ()));
      aRow.addCell (aSource.getDisplayName ());
      aRow.addCell (EPhotonCoreText.getYesOrNo (aSource.isEnabled (), aDisplayLocale));
      aRow.addCell (aSource.isOwnReportingOffConfirmed () ? EPhotonCoreText.getYesOrNo (true, aDisplayLocale)
                                                          : "NOT confirmed");
      aRow.addCell (_getDT (aSource.getLastSubmissionDT ()));
      aRow.addCell (Long.toString (CollectorDBManager.getItemMgr ().getItemCount (aSource.getSourceID ())));
      if (isActionAllowed (aWPEC, EWebPageFormAction.EDIT, aSource))
        aRow.addCell (createEditLink (aWPEC, aSource, "Edit " + aSource.getSourceID ()),
                      new HCTextNode (" "),
                      new HCA (_createActionURL (aWPEC, aSource, ACTION_ROTATE_TOKEN)).setTitle (
                                                                                                 "Replace the token of " +
                                                                                                 aSource.getSourceID ())
                                                                                      .addChild (EDefaultIcon.KEY.getAsNode ()));
      else
        aRow.addCell (createEmptyAction ());
    }

    final DataTables aDataTables = BootstrapDataTables.createDefaultDataTables (aWPEC, aTable);
    aNodeList.addChild (aTable).addChild (aDataTables);
  }
}
