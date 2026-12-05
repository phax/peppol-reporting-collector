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
import java.time.Clock;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.servlet.AbstractWebAppTest;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.user.IUser;
import com.helger.photon.security.user.IUserManager;

/**
 * Test class for class {@link PageSecureRuns}.
 *
 * @author Philip Helger
 */
public final class PageSecureRunsTest extends AbstractWebAppTest
{
  private static final String VIEWER_LOGIN = "runs-viewer@example.org";
  private static final String PASSWORD = "Test-Passw0rd-3";
  private static final String PAGE = "/secure?menuitem=" + CMenuSecure.MENU_RUNS;
  private static final Pattern HIDDEN_INPUT = Pattern.compile ("<input[^>]*type=\"hidden\"[^>]*>");
  private static final Pattern ATTR_NAME = Pattern.compile ("name=\"([^\"]*)\"");
  private static final Pattern ATTR_VALUE = Pattern.compile ("value=\"([^\"]*)\"");

  private YearMonth m_aPeriod;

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

    // The database of the web application tests is kept, so use a period without runs
    final IRunManager aRunMgr = CollectorDBManager.getRunMgr ();
    YearMonth aPeriod = YearMonth.of (ThreadLocalRandom.current ().nextInt (1000, 2000), 1);
    while (aRunMgr.getAllRunsOfPeriod (aPeriod).isNotEmpty ())
      aPeriod = aPeriod.plusMonths (1);
    m_aPeriod = aPeriod;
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

  private HttpResponse <String> _submitCreate (final HttpClient aClient,
                                               final String sPeriod,
                                               final boolean bTSR,
                                               final boolean bEUSR,
                                               final boolean bHold) throws Exception
  {
    final Map <String, String> aFields = _getHiddenFields (get (aClient, PAGE + "&action=create").body ());
    aFields.put ("period", sPeriod);
    if (bTSR)
      aFields.put ("tsr", "true");
    if (bEUSR)
      aFields.put ("eusr", "true");
    if (bHold)
      aFields.put ("hold", "true");
    return post (aClient, PAGE, _formBody (aFields));
  }

  @Test
  public void testViewerSeesButCannotCreate () throws Exception
  {
    assertTrue (CollectorDBManager.getRunMgr ()
                                  .createRunIfAbsent (m_aPeriod,
                                                      EPeppolReportType.TSR_V10,
                                                      1,
                                                      false,
                                                      CollectorRun.CREATED_BY_SCHEDULER)
                                  .isChanged ());
    final CollectorRun aRun = CollectorDBManager.getRunMgr ().getRun (m_aPeriod, EPeppolReportType.TSR_V10, 1);

    final HttpClient aClient = login (VIEWER_LOGIN, PASSWORD);
    final HttpResponse <String> aList = get (aClient, PAGE);
    assertEquals (200, aList.statusCode ());
    assertTrue (aList.body ().contains (m_aPeriod.toString ()));
    assertFalse (aList.body ().contains ("Create report"));

    final HttpResponse <String> aView = get (aClient, PAGE + "&action=view&object=" + aRun.getID ());
    assertTrue (aView.body ().contains ("Run TSR 1.0 " + m_aPeriod + " generation 1"), aView.body ());

    // The direct URL shows the list only
    assertFalse (get (aClient, PAGE + "&action=create").body ().contains ("Create report</"));
  }

  @Test
  public void testAdministratorCreatesRuns () throws Exception
  {
    final IRunManager aRunMgr = CollectorDBManager.getRunMgr ();
    final HttpClient aClient = login (CApp.USER_ADMINISTRATOR_LOGINNAME, CApp.USER_ADMINISTRATOR_PASSWORD);
    assertTrue (get (aClient, PAGE).body ().contains ("Create report"));

    // Invalid input
    assertTrue (_submitCreate (aClient, "11/2026", true, true, false).body ()
                                                                     .contains ("The period must have the format YYYY-MM."));
    final YearMonth aCurrent = YearMonth.now (Clock.systemUTC ());
    assertTrue (_submitCreate (aClient, aCurrent.toString (), true, true, false).body ().contains ("is not over yet"));
    assertTrue (_submitCreate (aClient, m_aPeriod.toString (), false, false, false).body ()
                                                                                   .contains ("Select at least one report."));
    assertTrue (aRunMgr.getAllRunsOfPeriod (m_aPeriod).isEmpty ());

    // Both reports
    final HttpResponse <String> aCreated = _submitCreate (aClient, m_aPeriod.toString (), true, true, true);
    // Post-redirect-get: the message is shown on the page redirected to
    assertEquals (303, aCreated.statusCode ());
    final HttpResponse <String> aRedirected = get (aClient, aCreated.headers ().firstValue ("location").orElseThrow ());
    assertTrue (aRedirected.body ()
                           .contains ("The runs of " +
                                      m_aPeriod +
                                      " were created: TSR 1.0 generation 1, EUSR 1.1 generation 1."),
                aRedirected.body ());
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      final CollectorRun aRun = aRunMgr.getRun (m_aPeriod, eReportType, 1);
      assertNotNull (aRun, eReportType.getID ());
      assertEquals (ERunState.PLANNED, aRun.getState ());
      assertTrue (aRun.isHold ());
      assertEquals (CApp.USER_ADMINISTRATOR_ID, aRun.getCreatedBy ());
    }

    // A second time is refused while the runs are active
    assertTrue (_submitCreate (aClient, m_aPeriod.toString (), true, false, false).body ()
                                                                                  .contains ("The run TSR 1.0 " +
                                                                                             m_aPeriod +
                                                                                             " generation 1 is in state PLANNED."));
    assertEquals (2, aRunMgr.getAllRunsOfPeriod (m_aPeriod).size ());
  }
}
