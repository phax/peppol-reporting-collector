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

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.photon.audit.IAuditManager;
import com.helger.photon.bootstrap5.pages.BootstrapPagesMenuConfigurator;
import com.helger.photon.bootstrap5.pages.security.BasePageSecurityChangePassword;
import com.helger.photon.bootstrap5.pages.security.BasePageSecurityRoleManagement;
import com.helger.photon.bootstrap5.pages.security.BasePageSecurityUserGroupManagement;
import com.helger.photon.bootstrap5.pages.security.BasePageSecurityUserManagement;
import com.helger.photon.bootstrap5.pages.settings.BasePageSettingsGlobal;
import com.helger.photon.bootstrap5.pages.settings.BasePageSettingsHTML;
import com.helger.photon.bootstrap5.pages.settings.BasePageSettingsSystemMessage;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoCACerts;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoEnvironmentVariables;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoNetwork;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoRequest;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoSecurity;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoSystemProperties;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoThirdPartyLibraries;
import com.helger.photon.bootstrap5.pages.sysinfo.BasePageSysInfoThreads;
import com.helger.photon.core.menu.IMenuItemPage;
import com.helger.photon.core.menu.IMenuObjectFilter;
import com.helger.photon.core.menu.IMenuTree;
import com.helger.photon.core.menu.filter.MenuObjectFilterUserHasRole;
import com.helger.photon.mgrs.PhotonBasicManager;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.uicore.page.EWebPageText;
import com.helger.photon.uicore.page.system.BasePageShowChildren;

/**
 * The menu of the secure application. The access to a menu item that has a display filter is
 * checked when the page is selected, so the filters also protect against direct URL access.
 *
 * @author Philip Helger
 */
@Immutable
public final class MenuSecure
{
  private MenuSecure ()
  {}

  /**
   * Same as {@link BootstrapPagesMenuConfigurator#addSecurityItems} but without the user token
   * management, because the application has no API that uses user tokens.
   */
  private static void _addSecurityItems (@NonNull final IMenuTree aMenuTree,
                                         @NonNull final IMenuItemPage aParent,
                                         @NonNull final IMenuObjectFilter aFilter)
  {
    final IMenuItemPage aSecurity = aMenuTree.createItem (aParent,
                                                          new BasePageShowChildren <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SECURITY,
                                                                                       EWebPageText.PAGE_NAME_SECURITY.getAsMLT (),
                                                                                       aMenuTree))
                                             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSecurity,
                          new BasePageSecurityUserManagement <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SECURITY_USER).setDefaultUserLocale (CApp.DEFAULT_LOCALE))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSecurity,
                          new BasePageSecurityUserGroupManagement <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SECURITY_USER_GROUP))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSecurity,
                          new BasePageSecurityRoleManagement <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SECURITY_ROLE))
             .setDisplayFilter (aFilter);
  }

  /**
   * Same as {@link BootstrapPagesMenuConfigurator#addSettingsItems} but without the log level page
   * (the application logs with Logback, the page only supports Log4J 2) and without the SMTP
   * settings (the application does not send emails).
   */
  private static void _addSettingsItems (@NonNull final IMenuTree aMenuTree,
                                         @NonNull final IMenuItemPage aParent,
                                         @NonNull final IMenuObjectFilter aFilter)
  {
    final IMenuItemPage aSettings = aMenuTree.createItem (aParent,
                                                          new BasePageShowChildren <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SETTINGS,
                                                                                       EWebPageText.PAGE_NAME_SETTINGS.getAsMLT (),
                                                                                       aMenuTree))
                                             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSettings,
                          new BasePageSettingsGlobal <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SETTINGS_GLOBAL))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSettings,
                          new BasePageSettingsHTML <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SETTINGS_HTML))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSettings,
                          new BasePageSettingsSystemMessage <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SETTINGS_SYSTEMMESSAGE))
             .setDisplayFilter (aFilter);
  }

  /**
   * Same as {@link BootstrapPagesMenuConfigurator#addSysInfoItems} but without the servlet context
   * page. That page fails in the embedded Tomcat: the servlet context that ph-oton gets in the web
   * app listener does not permit <code>getServletRegistrations</code> (Servlet spec 4.4).
   */
  private static void _addSysInfoItems (@NonNull final IMenuTree aMenuTree,
                                        @NonNull final IMenuItemPage aParent,
                                        @NonNull final IMenuObjectFilter aFilter)
  {
    final IMenuItemPage aSysInfo = aMenuTree.createItem (aParent,
                                                         new BasePageShowChildren <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO,
                                                                                      EWebPageText.PAGE_NAME_SYSINFO.getAsMLT (),
                                                                                      aMenuTree))
                                            .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoCACerts <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_CACERTS))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoEnvironmentVariables <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_ENVVARS))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoNetwork <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_NETWORK))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoRequest <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_REQUEST))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoSecurity <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_SECURITY))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoSystemProperties <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_SYSPROPS))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoThirdPartyLibraries <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_THIRDPARTYLIBS))
             .setDisplayFilter (aFilter);
    aMenuTree.createItem (aSysInfo,
                          new BasePageSysInfoThreads <> (BootstrapPagesMenuConfigurator.MENU_ADMIN_SYSINFO_THREADS))
             .setDisplayFilter (aFilter);
  }

  public static void init (@NonNull final IMenuTree aMenuTree)
  {
    // Every user that can log in has the viewer role, see AppLoginManager
    final IMenuObjectFilter aFilterAdmin = new MenuObjectFilterUserHasRole (CApp.ROLE_ADMIN_ID);

    aMenuTree.createRootItem (new PageSecureStart (CMenuSecure.MENU_START));
    // Visible to every user; changes need the admin role, see the pages
    aMenuTree.createRootItem (new PageSecureSources (CMenuSecure.MENU_SOURCES));
    aMenuTree.createRootItem (new PageSecureRuns (CMenuSecure.MENU_RUNS));

    // Account of the current user
    {
      final IMenuItemPage aAccount = aMenuTree.createRootItem (new BasePageShowChildren <> (CMenuSecure.MENU_ACCOUNT,
                                                                                            "Account",
                                                                                            aMenuTree));
      aMenuTree.createItem (aAccount, new BasePageSecurityChangePassword <> (CMenuSecure.MENU_ACCOUNT_CHANGE_PASSWORD));
    }

    // Administration
    {
      final IMenuItemPage aAdmin = aMenuTree.createRootItem (new BasePageShowChildren <> (CMenuSecure.MENU_ADMIN,
                                                                                          "Administration",
                                                                                          aMenuTree))
                                            .setDisplayFilter (aFilterAdmin);

      _addSecurityItems (aMenuTree, aAdmin, aFilterAdmin);

      // Failed mails are not added, because the application does not send e-mails
      final IAuditManager aAuditMgr = PhotonSecurityManager.getAuditMgr ();
      BootstrapPagesMenuConfigurator.addMonitoringItems (aMenuTree,
                                                         aAdmin,
                                                         aFilterAdmin,
                                                         aAuditMgr,
                                                         null,
                                                         PhotonSecurityManager.getLockMgr (),
                                                         PhotonBasicManager.getSystemMigrationMgr ());
      _addSysInfoItems (aMenuTree, aAdmin, aFilterAdmin);
      BootstrapPagesMenuConfigurator.addAppInfoItems (aMenuTree, aAdmin, aFilterAdmin);
      BootstrapPagesMenuConfigurator.addDataItems (aMenuTree, aAdmin, aFilterAdmin);
      BootstrapPagesMenuConfigurator.addUtilsItems (aMenuTree, aAdmin, aFilterAdmin);
      _addSettingsItems (aMenuTree, aAdmin, aFilterAdmin);
    }

    // Default menu item
    aMenuTree.setDefaultMenuItemID (CMenuSecure.MENU_START);
  }
}
