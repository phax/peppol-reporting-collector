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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.ui.secure.CMenuSecure;
import com.helger.photon.core.appid.CApplicationID;
import com.helger.photon.core.appid.PhotonGlobalState;
import com.helger.photon.core.menu.IMenuItemPage;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.user.IUser;
import com.helger.photon.security.user.IUserManager;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Tests that the secure application is only accessible after login and that the administration
 * pages are only accessible for administrators.
 *
 * @author Philip Helger
 */
public final class SecureAccessTest extends AbstractWebAppTest
{
  private static final String VIEWER_LOGIN = "viewer@example.org";
  private static final String OPERATOR_LOGIN = "operator@example.org";
  private static final String PASSWORD = "Test-Passw0rd-1";

  /** Text of the start page, that is also shown if a menu item is not accessible */
  private static final String START_PAGE_TEXT = "Welcome to the Peppol Reporting Collector";
  /** Text that is only contained in a page of a logged in user */
  private static final String LOGGED_IN_TEXT = "Logged in as";
  /** Text that is contained in the login screen */
  private static final String LOGIN_SCREEN_TEXT = "validate-login-credentials";

  @BeforeEach
  public void createUsers ()
  {
    final IUserManager aUserMgr = PhotonSecurityManager.getUserMgr ();
    if (aUserMgr.getUserOfLoginName (VIEWER_LOGIN) == null)
    {
      final IUser aViewer = aUserMgr.createNewUser (VIEWER_LOGIN,
                                                    VIEWER_LOGIN,
                                                    PASSWORD,
                                                    null,
                                                    null,
                                                    null,
                                                    CApp.DEFAULT_LOCALE,
                                                    null,
                                                    false);
      assertNotNull (aViewer);
      PhotonSecurityManager.getUserGroupMgr ().assignUserToUserGroup (CApp.USERGROUP_VIEWERS_ID, aViewer.getID ());
    }
    if (aUserMgr.getUserOfLoginName (OPERATOR_LOGIN) == null)
    {
      final IUser aOperator = aUserMgr.createNewUser (OPERATOR_LOGIN,
                                                      OPERATOR_LOGIN,
                                                      PASSWORD,
                                                      null,
                                                      null,
                                                      null,
                                                      CApp.DEFAULT_LOCALE,
                                                      null,
                                                      false);
      assertNotNull (aOperator);
      PhotonSecurityManager.getUserGroupMgr ().assignUserToUserGroup (CApp.USERGROUP_OPERATORS_ID, aOperator.getID ());
    }
  }

  /**
   * @return The IDs of all menu items of the secure application that need the admin role: all except
   *         start, account, sources and runs
   */
  private static List <String> _getAdminPageIDs ()
  {
    final List <String> ret = new ArrayList <> ();
    PhotonGlobalState.state (CApplicationID.APP_ID_SECURE).getMenuTree ().iterateAllMenuObjects (aObj -> {
      if (aObj instanceof final IMenuItemPage aPage &&
          !aPage.getID ().startsWith ("start") &&
          !aPage.getID ().startsWith ("account") &&
          !aPage.getID ().equals (CMenuSecure.MENU_SOURCES) &&
          !aPage.getID ().equals (CMenuSecure.MENU_RUNS))
        ret.add (aObj.getID ());
    });
    return ret;
  }

  private static String _url (final String sMenuItemID)
  {
    return "/secure?menuitem=" + sMenuItemID;
  }

  @Test
  public void testAdminPageIDsAreFound ()
  {
    final List <String> aIDs = _getAdminPageIDs ();
    // Admin itself + 6 groups + all pages
    assertTrue (aIDs.contains (CMenuSecure.MENU_ADMIN));
    assertTrue (aIDs.contains ("admin_security_user"));
    assertTrue (aIDs.size () > 40, "Only " + aIDs.size () + " admin pages");
  }

  @Test
  public void testAnonymousAccessShowsLoginOnly () throws Exception
  {
    final HttpClient aClient = createClient ();
    final List <String> aPaths = new ArrayList <> ();
    aPaths.add ("/secure");
    aPaths.add ("/secure/");
    aPaths.add ("/secureajax/anything");
    aPaths.add ("/secureaction/anything");
    for (final String sID : _getAdminPageIDs ())
      aPaths.add (_url (sID));
    aPaths.add (_url (CMenuSecure.MENU_START));
    aPaths.add (_url (CMenuSecure.MENU_ACCOUNT_CHANGE_PASSWORD));

    for (final String sPath : aPaths)
    {
      final HttpResponse <String> aResp = get (aClient, sPath);
      assertFalse (aResp.body ().contains (LOGGED_IN_TEXT), sPath);
      assertFalse (aResp.body ().contains (START_PAGE_TEXT), sPath);
      assertTrue (aResp.body ().contains (LOGIN_SCREEN_TEXT) || aResp.statusCode () >= 300, sPath);
    }
  }

  @Test
  public void testWrongPasswordDoesNotLogin () throws Exception
  {
    final HttpClient aClient = login (VIEWER_LOGIN, PASSWORD + "x");
    final HttpResponse <String> aResp = get (aClient, "/secure");
    assertFalse (aResp.body ().contains (LOGGED_IN_TEXT));
    assertTrue (aResp.body ().contains (LOGIN_SCREEN_TEXT));
  }

  @Test
  public void testViewerAndOperatorCannotOpenAdminPages () throws Exception
  {
    for (final String sLogin : new String [] { VIEWER_LOGIN, OPERATOR_LOGIN })
    {
      final HttpClient aClient = login (sLogin, PASSWORD);

      // Logged in
      final HttpResponse <String> aStart = get (aClient, "/secure");
      assertEquals (200, aStart.statusCode ());
      assertTrue (aStart.body ().contains (LOGGED_IN_TEXT), sLogin);
      assertTrue (aStart.body ().contains (START_PAGE_TEXT), sLogin);
      // No link to the administration
      assertFalse (aStart.body ().contains (_url (CMenuSecure.MENU_ADMIN).substring (8)), sLogin);
      assertFalse (aStart.body ().contains ("Administration"), sLogin);

      // The own account is accessible
      final HttpResponse <String> aAccount = get (aClient, _url (CMenuSecure.MENU_ACCOUNT_CHANGE_PASSWORD));
      assertEquals (200, aAccount.statusCode ());
      assertFalse (aAccount.body ().contains (START_PAGE_TEXT), sLogin);

      // All admin pages are not shown (ph-oton falls back to another page the user may see, e.g.
      // the last selected one)
      for (final String sID : _getAdminPageIDs ())
      {
        final HttpResponse <String> aResp = get (aClient, _url (sID));
        assertTrue (aResp.body ().contains (LOGGED_IN_TEXT), sLogin + " " + sID);
        assertFalse (aResp.body ().contains ("Administration"), sLogin + " " + sID);
      }
    }
  }

  @Test
  public void testAdministratorCanOpenAllAdminPages () throws Exception
  {
    final HttpClient aClient = login (CApp.USER_ADMINISTRATOR_LOGINNAME, CApp.USER_ADMINISTRATOR_PASSWORD);

    final HttpResponse <String> aStart = get (aClient, "/secure");
    assertTrue (aStart.body ().contains (LOGGED_IN_TEXT));
    assertTrue (aStart.body ().contains ("Administration"));
    // The version of the build is shown
    assertTrue (aStart.body ().contains ("Version " + CCollectorVersion.BUILD_VERSION));
    // The default password is still in use in this test
    assertTrue (aStart.body ().contains ("default password"));

    // A page that fails to render is answered with HTTP 200 and an internal error that is only
    // logged
    final Logger aErrorLogger = (Logger) LoggerFactory.getLogger ("com.helger.photon.core.interror.InternalErrorHandler");
    final ListAppender <ILoggingEvent> aAppender = new ListAppender <> ();
    aAppender.start ();
    aErrorLogger.addAppender (aAppender);
    try
    {
      for (final String sID : _getAdminPageIDs ())
      {
        final HttpResponse <String> aResp = get (aClient, _url (sID));
        assertEquals (200, aResp.statusCode (), sID);
        assertTrue (aResp.body ().contains (LOGGED_IN_TEXT), sID);
        assertFalse (aResp.body ().contains (START_PAGE_TEXT), sID);
        assertEquals (0, aAppender.list.size (), "Internal error when rendering " + sID);
      }
    }
    finally
    {
      aErrorLogger.detachAppender (aAppender);
    }
  }
}
