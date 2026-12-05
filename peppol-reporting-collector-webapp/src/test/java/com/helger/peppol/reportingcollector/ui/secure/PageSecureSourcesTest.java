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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;
import com.helger.peppol.reportingcollector.servlet.AbstractWebAppTest;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.user.IUser;
import com.helger.photon.security.user.IUserManager;

/**
 * Test class for class {@link PageSecureSources}: everybody may see the sources, only
 * administrators may change them, and a new token is shown once.
 *
 * @author Philip Helger
 */
public final class PageSecureSourcesTest extends AbstractWebAppTest
{
  private static final String VIEWER_LOGIN = "sources-viewer@example.org";
  private static final String PASSWORD = "Test-Passw0rd-2";
  private static final String PAGE = "/secure?menuitem=" + CMenuSecure.MENU_SOURCES;
  private static final Pattern HIDDEN_INPUT = Pattern.compile ("<input[^>]*type=\"hidden\"[^>]*>");
  private static final Pattern ATTR_NAME = Pattern.compile ("name=\"([^\"]*)\"");
  private static final Pattern ATTR_VALUE = Pattern.compile ("value=\"([^\"]*)\"");
  private static final Pattern TOKEN_LINE = Pattern.compile ("peppol\\.reporting\\.httpclient\\.token=([A-Za-z0-9_-]{43})");

  private String m_sSourceID;

  @BeforeEach
  public void createData ()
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
    m_sSourceID = "ui-" + SourceTokenHelper.createToken ().substring (0, 12);
    assertNotNull (CollectorDBManager.getSourceMgr ()
                                     .createSource (m_sSourceID,
                                                    "UI test source",
                                                    SourceTokenHelper.getTokenHash (SourceTokenHelper.createToken ())));
  }

  /**
   * @return All hidden fields of the page, e.g. the CSRF nonce and the action of a form.
   */
  private static Map <String, String> _getHiddenFields (final String sHTML)
  {
    final Map <String, String> ret = new LinkedHashMap <> ();
    final Matcher aInputs = HIDDEN_INPUT.matcher (sHTML);
    while (aInputs.find ())
    {
      final Matcher aName = ATTR_NAME.matcher (aInputs.group ());
      final Matcher aValue = ATTR_VALUE.matcher (aInputs.group ());
      if (aName.find ())
        ret.put (aName.group (1), aValue.find () ? aValue.group (1) : "");
    }
    return ret;
  }

  private static String _formBody (final Map <String, String> aFields)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final Map.Entry <String, String> aEntry : aFields.entrySet ())
    {
      if (aSB.length () > 0)
        aSB.append ('&');
      aSB.append (URLEncoder.encode (aEntry.getKey (), StandardCharsets.UTF_8))
         .append ('=')
         .append (URLEncoder.encode (aEntry.getValue (), StandardCharsets.UTF_8));
    }
    return aSB.toString ();
  }

  @Test
  public void testViewerSeesButCannotChange () throws Exception
  {
    final HttpClient aClient = login (VIEWER_LOGIN, PASSWORD);

    final HttpResponse <String> aList = get (aClient, PAGE);
    assertEquals (200, aList.statusCode ());
    assertTrue (aList.body ().contains (m_sSourceID));
    assertFalse (aList.body ().contains ("Create new source"));

    final HttpResponse <String> aView = get (aClient, PAGE + "&action=view&object=" + m_sSourceID);
    assertTrue (aView.body ().contains ("NOT confirmed yet"));
    assertTrue (aView.body ().contains ("peppol.reporting.httpclient.sourceid=" + m_sSourceID));
    assertFalse (aView.body ().contains ("Replace token"));

    // Direct URLs of the admin actions show the list only
    assertFalse (get (aClient, PAGE + "&action=create").body ().contains ("Create new source</"));
    assertFalse (get (aClient, PAGE + "&action=rotate-token&object=" + m_sSourceID).body ()
                                                                                   .contains ("Replace the token of the source"));
  }

  @Test
  public void testAdministratorCreatesSourceAndSeesTokenOnce () throws Exception
  {
    final HttpClient aClient = login (CApp.USER_ADMINISTRATOR_LOGINNAME, CApp.USER_ADMINISTRATOR_PASSWORD);
    assertTrue (get (aClient, PAGE).body ().contains ("Create new source"));

    // Create
    final HttpResponse <String> aForm = get (aClient, PAGE + "&action=create");
    final Map <String, String> aFields = _getHiddenFields (aForm.body ());
    final String sNewSourceID = "ui-new-" + SourceTokenHelper.createToken ().substring (0, 8);
    aFields.put ("sourceid", sNewSourceID);
    aFields.put ("displayname", "Created in the UI");
    final HttpResponse <String> aCreated = post (aClient, PAGE, _formBody (aFields));
    assertTrue (aCreated.body ().contains ("The token is shown only now"), aCreated.body ());

    final Matcher aToken = TOKEN_LINE.matcher (aCreated.body ());
    assertTrue (aToken.find ());
    final CollectorSource aSource = CollectorDBManager.getSourceMgr ().getSourceOfID (sNewSourceID);
    assertNotNull (aSource);
    assertEquals ("Created in the UI", aSource.getDisplayName ());
    // Only the hash is stored
    assertEquals (SourceTokenHelper.getTokenHash (aToken.group (1)), aSource.getTokenHash ());
    assertFalse (get (aClient, PAGE + "&action=view&object=" + sNewSourceID).body ().contains (aToken.group (1)));

    // Confirm the checklist
    final HttpResponse <String> aQuery = get (aClient,
                                              PAGE + "&action=confirm-own-reporting-off&object=" + sNewSourceID);
    post (aClient, PAGE, _formBody (_getHiddenFields (aQuery.body ())));
    assertEquals (CApp.USER_ADMINISTRATOR_ID,
                  CollectorDBManager.getSourceMgr ().getSourceOfID (sNewSourceID).getOwnReportingOffBy ());

    // Replace the token
    final HttpResponse <String> aRotateQuery = get (aClient, PAGE + "&action=rotate-token&object=" + sNewSourceID);
    final HttpResponse <String> aRotated = post (aClient, PAGE, _formBody (_getHiddenFields (aRotateQuery.body ())));
    final Matcher aNewToken = TOKEN_LINE.matcher (aRotated.body ());
    assertTrue (aNewToken.find (), aRotated.body ());
    assertEquals (SourceTokenHelper.getTokenHash (aNewToken.group (1)),
                  CollectorDBManager.getSourceMgr ().getSourceOfID (sNewSourceID).getTokenHash ());
  }
}
