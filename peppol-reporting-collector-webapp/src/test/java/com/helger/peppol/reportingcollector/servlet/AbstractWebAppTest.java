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

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.helger.peppol.reportingcollector.CollectorApplication;

/**
 * Base class for tests that run against the complete web application on a random port. All
 * subclasses share one Spring context and therefore one ph-oton data directory.
 *
 * @author Philip Helger
 */
@SpringBootTest (classes = CollectorApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractWebAppTest
{
  /** The Seat ID of the test deployment */
  public static final String SEAT_ID = "POP000123";

  static
  {
    try
    {
      // The ph-oton data path must be set before the context starts
      System.setProperty ("global.datapath",
                          Files.createTempDirectory ("peppol-reporting-collector-test").toString () + "/");
      // The Seat ID is mandatory (startup check "seat-id")
      System.setProperty ("peppol.collector.seatid", SEAT_ID);
      // Mandatory for the sending (startup check "sending"); the AP is never called by these tests
      System.setProperty ("peppol.collector.countrycode", "AT");
      System.setProperty ("peppol.collector.sending.phoss-ap.url", "http://localhost:1");
      System.setProperty ("peppol.collector.sending.phoss-ap.token", "test-token");
      // The tests process the runs themselves
      System.setProperty ("peppol.collector.worker.enabled", "false");
      // The tests create the runs themselves
      System.setProperty ("peppol.collector.schedule.enabled", "false");
      // The database of the web application tests is kept; nothing is deleted by the retention job
      System.setProperty ("peppol.collector.retention.item-months", "0");
    }
    catch (final IOException ex)
    {
      throw new IllegalStateException (ex);
    }
  }

  @LocalServerPort
  private int m_nPort;

  private final List <HttpClient> m_aLoggedInClients = new ArrayList <> ();

  /**
   * @return The port the web application listens on.
   */
  protected final int getPort ()
  {
    return m_nPort;
  }

  /**
   * A user that is logged in cannot log in a second time. All tests share one application, so every
   * session created by {@link #login(String, String)} is logged out after the test.
   */
  @AfterEach
  public final void logoutAllClients () throws Exception
  {
    for (final HttpClient aClient : m_aLoggedInClients)
      get (aClient, "/logout");
    m_aLoggedInClients.clear ();
  }

  /**
   * @return A new HTTP client with its own cookie store (= its own session) that does not follow
   *         redirects.
   */
  protected static HttpClient createClient ()
  {
    return HttpClient.newBuilder ()
                     .cookieHandler (new CookieManager ())
                     .followRedirects (HttpClient.Redirect.NEVER)
                     .build ();
  }

  protected final HttpResponse <String> get (final HttpClient aClient, final String sPath) throws Exception
  {
    return aClient.send (HttpRequest.newBuilder (URI.create ("http://localhost:" + m_nPort + sPath)).GET ().build (),
                         HttpResponse.BodyHandlers.ofString ());
  }

  protected final HttpResponse <String> post (final HttpClient aClient,
                                              final String sPath,
                                              final String sFormBody) throws Exception
  {
    return aClient.send (HttpRequest.newBuilder (URI.create ("http://localhost:" + m_nPort + sPath))
                                    .header ("Content-Type", "application/x-www-form-urlencoded")
                                    .POST (HttpRequest.BodyPublishers.ofString (sFormBody))
                                    .build (), HttpResponse.BodyHandlers.ofString ());
  }

  /**
   * @return A new HTTP client with a session that is logged in to the secure application.
   */
  protected final HttpClient login (final String sLoginName, final String sPassword) throws Exception
  {
    final HttpClient ret = createClient ();
    post (ret,
          "/secure",
          "login-action=validate-login-credentials&userid=" +
                     URLEncoder.encode (sLoginName, StandardCharsets.UTF_8) +
                     "&password=" +
                     URLEncoder.encode (sPassword, StandardCharsets.UTF_8));
    m_aLoggedInClients.add (ret);
    return ret;
  }
}
