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
package com.helger.peppol.reportingcollector.servlet;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.debug.GlobalDebug;
import com.helger.base.string.StringHelper;
import com.helger.html.hc.config.HCSettings;
import com.helger.http.EHttpReferrerPolicy;
import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.notification.CollectorNotificationManager;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.peppol.reportingcollector.startup.CollectorStartupCheckRunner;
import com.helger.peppol.reportingcollector.ui.pub.MenuPublic;
import com.helger.peppol.reportingcollector.ui.secure.MenuSecure;
import com.helger.photon.bootstrap5.servlet.WebAppListenerBootstrap;
import com.helger.photon.core.appid.CApplicationID;
import com.helger.photon.core.appid.PhotonGlobalState;
import com.helger.photon.core.locale.ILocaleManager;
import com.helger.photon.core.menu.MenuTree;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.role.IRoleManager;
import com.helger.photon.security.user.IUserManager;
import com.helger.photon.security.usergroup.IUserGroupManager;
import com.helger.servlet.response.EXFrameOptionType;
import com.helger.servlet.response.UnifiedResponseDefaultSettings;

import jakarta.servlet.ServletContext;

/**
 * This listener is invoked during the servlet context initialisation. It is registered by the
 * Spring Boot configuration, see {@link PhotonServletConfiguration}.
 *
 * @author Philip Helger
 */
public final class AppWebAppListener extends WebAppListenerBootstrap
{
  private static final Logger LOGGER = LoggerFactory.getLogger (AppWebAppListener.class);

  /**
   * @param bDefaultPassword
   *        <code>true</code> if the predefined administrator still has the default password.
   * @param bProductionMode
   *        <code>true</code> if the application runs in production mode.
   * @param bRefuseConfigured
   *        <code>true</code> if the refusal is enabled in the configuration.
   * @return <code>true</code> if the start of the application must be refused.
   */
  @VisibleForTesting
  static boolean shouldRefuseStart (final boolean bDefaultPassword,
                                    final boolean bProductionMode,
                                    final boolean bRefuseConfigured)
  {
    return bDefaultPassword && bProductionMode && bRefuseConfigured;
  }

  @Override
  protected String getInitParameterDebug (@NonNull final ServletContext aSC)
  {
    return CollectorConfig.getGlobalDebug ();
  }

  @Override
  protected String getInitParameterProduction (@NonNull final ServletContext aSC)
  {
    return CollectorConfig.getGlobalProduction ();
  }

  @Override
  protected String getDataPath (@NonNull final ServletContext aSC)
  {
    return CollectorConfig.getDataPath ();
  }

  @Override
  protected boolean shouldCheckFileAccess (@NonNull final ServletContext aSC)
  {
    return CollectorConfig.isCheckFileAccess ();
  }

  @Override
  protected void initGlobalSettings ()
  {
    // This is required to match the CSP declarations
    HCSettings.setUseNonceInScript (true);
    HCSettings.setUseNonceInStyle (true);

    // Default headers of every response created by ph-oton; the SecurityHeadersFilter sets the same
    // values for all other responses (static resources of the container, error pages)
    UnifiedResponseDefaultSettings.setAllowMimeSniffing (false);
    UnifiedResponseDefaultSettings.setXFrameOptions (EXFrameOptionType.DENY, null);
    UnifiedResponseDefaultSettings.setReferrerPolicy (EHttpReferrerPolicy.SAME_ORIGIN);
    // The default HSTS header of ph-oton is sent even for plain HTTP; the SecurityHeadersFilter
    // sends it for HTTPS requests only and only if enabled in the configuration
    UnifiedResponseDefaultSettings.removeStrictTransportSecurity ();
  }

  @Override
  protected void initLocales (@NonNull final ILocaleManager aLocaleMgr)
  {
    // English only (Q12)
    aLocaleMgr.registerLocale (CApp.DEFAULT_LOCALE);
    aLocaleMgr.setDefaultLocale (CApp.DEFAULT_LOCALE);
  }

  @Override
  protected void initMenu ()
  {
    {
      final MenuTree aMenuTree = new MenuTree ();
      MenuPublic.init (aMenuTree);
      PhotonGlobalState.state (CApplicationID.APP_ID_PUBLIC).setMenuTree (aMenuTree);
    }
    {
      final MenuTree aMenuTree = new MenuTree ();
      MenuSecure.init (aMenuTree);
      PhotonGlobalState.state (CApplicationID.APP_ID_SECURE).setMenuTree (aMenuTree);
    }
  }

  @Override
  protected void initSecurity ()
  {
    final IUserManager aUserMgr = PhotonSecurityManager.getUserMgr ();
    final IUserGroupManager aUserGroupMgr = PhotonSecurityManager.getUserGroupMgr ();
    final IRoleManager aRoleMgr = PhotonSecurityManager.getRoleMgr ();

    // Standard users
    if (!aUserMgr.containsWithID (CApp.USER_ADMINISTRATOR_ID))
    {
      // Use the configured initial password, if present
      final String sConfiguredPassword = CollectorConfig.getInitialAdminPassword ();
      final String sInitialPassword = StringHelper.isNotEmpty (sConfiguredPassword) ? sConfiguredPassword
                                                                                    : CApp.USER_ADMINISTRATOR_PASSWORD;
      final boolean bDisabled = false;
      aUserMgr.createPredefinedUser (CApp.USER_ADMINISTRATOR_ID,
                                     CApp.USER_ADMINISTRATOR_LOGINNAME,
                                     CApp.USER_ADMINISTRATOR_EMAIL,
                                     sInitialPassword,
                                     CApp.USER_ADMINISTRATOR_FIRSTNAME,
                                     CApp.USER_ADMINISTRATOR_LASTNAME,
                                     CApp.USER_ADMINISTRATOR_DESCRIPTION,
                                     CApp.USER_ADMINISTRATOR_LOCALE,
                                     CApp.USER_ADMINISTRATOR_CUSTOMATTRS,
                                     bDisabled);
    }

    // Create all roles
    if (!aRoleMgr.containsWithID (CApp.ROLE_VIEWER_ID))
      aRoleMgr.createPredefinedRole (CApp.ROLE_VIEWER_ID,
                                     CApp.ROLE_VIEWER_NAME,
                                     CApp.ROLE_VIEWER_DESCRIPTION,
                                     CApp.ROLE_VIEWER_CUSTOMATTRS);
    if (!aRoleMgr.containsWithID (CApp.ROLE_OPERATOR_ID))
      aRoleMgr.createPredefinedRole (CApp.ROLE_OPERATOR_ID,
                                     CApp.ROLE_OPERATOR_NAME,
                                     CApp.ROLE_OPERATOR_DESCRIPTION,
                                     CApp.ROLE_OPERATOR_CUSTOMATTRS);
    if (!aRoleMgr.containsWithID (CApp.ROLE_ADMIN_ID))
      aRoleMgr.createPredefinedRole (CApp.ROLE_ADMIN_ID,
                                     CApp.ROLE_ADMIN_NAME,
                                     CApp.ROLE_ADMIN_DESCRIPTION,
                                     CApp.ROLE_ADMIN_CUSTOMATTRS);

    // User group Administrators: all roles
    if (!aUserGroupMgr.containsWithID (CApp.USERGROUP_ADMINISTRATORS_ID))
    {
      aUserGroupMgr.createPredefinedUserGroup (CApp.USERGROUP_ADMINISTRATORS_ID,
                                               CApp.USERGROUP_ADMINISTRATORS_NAME,
                                               CApp.USERGROUP_ADMINISTRATORS_DESCRIPTION,
                                               CApp.USERGROUP_ADMINISTRATORS_CUSTOMATTRS);
      // Assign administrator user to administrators user group
      aUserGroupMgr.assignUserToUserGroup (CApp.USERGROUP_ADMINISTRATORS_ID, CApp.USER_ADMINISTRATOR_ID);
    }
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_ADMINISTRATORS_ID, CApp.ROLE_ADMIN_ID);
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_ADMINISTRATORS_ID, CApp.ROLE_OPERATOR_ID);
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_ADMINISTRATORS_ID, CApp.ROLE_VIEWER_ID);

    // User group Operators
    if (!aUserGroupMgr.containsWithID (CApp.USERGROUP_OPERATORS_ID))
      aUserGroupMgr.createPredefinedUserGroup (CApp.USERGROUP_OPERATORS_ID,
                                               CApp.USERGROUP_OPERATORS_NAME,
                                               CApp.USERGROUP_OPERATORS_DESCRIPTION,
                                               CApp.USERGROUP_OPERATORS_CUSTOMATTRS);
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_OPERATORS_ID, CApp.ROLE_OPERATOR_ID);
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_OPERATORS_ID, CApp.ROLE_VIEWER_ID);

    // User group Viewers
    if (!aUserGroupMgr.containsWithID (CApp.USERGROUP_VIEWERS_ID))
      aUserGroupMgr.createPredefinedUserGroup (CApp.USERGROUP_VIEWERS_ID,
                                               CApp.USERGROUP_VIEWERS_NAME,
                                               CApp.USERGROUP_VIEWERS_DESCRIPTION,
                                               CApp.USERGROUP_VIEWERS_CUSTOMATTRS);
    aUserGroupMgr.assignRoleToUserGroup (CApp.USERGROUP_VIEWERS_ID, CApp.ROLE_VIEWER_ID);

    // Also checked for an existing administrator user, because the password may never have been
    // changed
    final boolean bDefaultPassword = aUserMgr.areUserIDAndPasswordValid (CApp.USER_ADMINISTRATOR_ID,
                                                                         CApp.USER_ADMINISTRATOR_PASSWORD);
    if (shouldRefuseStart (bDefaultPassword,
                           GlobalDebug.isProductionMode (),
                           CollectorConfig.isRefuseDefaultAdminPasswordInProduction ()))
    {
      // Fail fast: the exception stops the initialisation of the servlet context
      final String sMsg = "Refusing to start in production mode: the predefined administrator user '" +
                          CApp.USER_ADMINISTRATOR_LOGINNAME +
                          "' still has the default password. Set the configuration property 'peppol.collector.admin.initial-password' before the first start or change the password in a non-production run. This check can be disabled with 'peppol.collector.admin.refuse-default-password-in-production=false'.";
      LOGGER.error (sMsg);
      throw new IllegalStateException (sMsg);
    }
    if (bDefaultPassword)
      LOGGER.warn ("The predefined administrator user '" +
                   CApp.USER_ADMINISTRATOR_LOGINNAME +
                   "' still has the default password. Change it after the first login or set the configuration property 'peppol.collector.admin.initial-password' before the first start.");
  }

  @Override
  protected void initManagers ()
  {
    LOGGER.info ("This is peppol-reporting-collector " +
                 CCollectorVersion.BUILD_VERSION +
                 " (built " +
                 CCollectorVersion.BUILD_TIMESTAMP +
                 ")");

    // Built-in checks and the checks of the extensions (ADR 0016); an error stops the start
    CollectorStartupCheckRunner.performAllChecksOrThrow ();

    // Database: migrations, collector tables and report storage
    CollectorDBManager.getInstance ();

    // The sending profile reads its configuration (ADR 0017)
    CollectorSendingManager.getInstance ();

    // The notification and lifecycle handlers of the extensions (ADR 0016)
    CollectorNotificationManager.initSPI ();
  }
}
