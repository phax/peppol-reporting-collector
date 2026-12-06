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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import com.helger.base.concurrent.ThreadHelper;

/**
 * Phase 0 smoke test: the ph-oton parts are wired into the embedded servlet container, and the
 * security headers are set on every response.
 *
 * @author Philip Helger
 */
public final class PhotonServletConfigurationTest extends AbstractWebAppTest
{
  @Test
  public void testRootRedirectsToPublic () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/");
    assertTrue (aResp.statusCode () >= 300 && aResp.statusCode () < 400, "Status " + aResp.statusCode ());
    assertTrue (aResp.headers ().firstValue ("Location").orElse ("").contains ("/public"));
  }

  @Test
  public void testPublicPage () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/public");
    assertEquals (200, aResp.statusCode ());
    assertTrue (aResp.body ().contains ("creates the monthly TSR and EUSR"));
  }

  @Test
  public void testSecurePageShowsLoginOnly () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/secure");
    assertEquals (200, aResp.statusCode ());
    assertTrue (aResp.body ().contains ("validate-login-credentials"));
    assertFalse (aResp.body ().contains ("Welcome to the Peppol Reporting Collector"));
  }

  @Test
  public void testStaticResourceStream () throws Exception
  {
    assertEquals (200, get (createClient (), "/stream/ph-oton/uicore-jquery.min.js").statusCode ());
  }

  @Test
  public void testPingNeedsNoLogin () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/ping");
    assertEquals (200, aResp.statusCode ());
    assertEquals ("pong", aResp.body ());
    assertTrue (aResp.headers ().firstValue ("Content-Type").orElse ("").startsWith ("text/plain"));
    // Same as phorm-uploader: no caching at all
    assertEquals ("no-cache, no-store, must-revalidate, proxy-revalidate",
                  aResp.headers ().firstValue ("Cache-Control").orElse (null));
  }

  @Test
  public void testReadyNeedsNoLoginAndDisclosesNothing () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/ready");
    assertEquals (200, aResp.statusCode ());
    assertEquals ("{\"ready\":true}", aResp.body ());
    assertTrue (aResp.headers ().firstValue ("Content-Type").orElse ("").startsWith ("application/json"));
    assertTrue (aResp.headers ().firstValue ("Cache-Control").orElse ("").contains ("no-cache"));
  }

  @Test
  public void testAppReadiness ()
  {
    assertTrue (AppReadiness.areAllChecksSuccessful ());
    assertTrue (AppReadiness.isReady ());
    // A check that takes too long or fails means "not ready"
    final ExecutorService aExecutor = Executors.newCachedThreadPool ();
    try
    {
      assertFalse (AppReadiness.runWithTimeout (aExecutor, () -> {
        ThreadHelper.sleep (Duration.ofSeconds (2));
        return Boolean.TRUE;
      }, Duration.ofMillis (100)));
      assertFalse (AppReadiness.runWithTimeout (aExecutor, () -> {
        throw new IllegalStateException ("test");
      }, Duration.ofSeconds (1)));
      assertTrue (AppReadiness.runWithTimeout (aExecutor, () -> Boolean.TRUE, Duration.ofSeconds (1)));
    }
    finally
    {
      aExecutor.shutdownNow ();
    }
  }

  /**
   * An unknown path is answered with 404, or with a redirect to the error page of the UI that names
   * the 404.
   */
  private static void _assertNotFound (final HttpResponse <String> aResp)
  {
    final String sLocation = aResp.headers ().firstValue ("Location").orElse ("");
    assertTrue (aResp.statusCode () == 404 || aResp.statusCode () == 302 && sLocation.contains ("httpStatusCode=404"),
                aResp.uri () + ": " + aResp.statusCode () + " " + sLocation);
  }

  @Test
  public void testDisabledStubServlets () throws Exception
  {
    final HttpClient aClient = createClient ();
    // No upload and no download of user files, no go servlet, no CSP reporting
    final HttpResponse <String> aUpload = aClient.send (HttpRequest.newBuilder (URI.create ("http://localhost:" +
                                                                                           getPort () +
                                                                                           "/userUpload"))
                                                                  .header ("Content-Type",
                                                                           "multipart/form-data; boundary=x")
                                                                  .POST (HttpRequest.BodyPublishers.ofString ("--x--\r\n"))
                                                                  .build (),
                                                       HttpResponse.BodyHandlers.ofString ());
    _assertNotFound (aUpload);
    for (final String sPath : new String [] { "/user/x/1.svg", "/go/x", "/cspreporting" })
      _assertNotFound (get (aClient, sPath));

    // Ajax functions need a login
    final HttpResponse <String> aAjax = get (aClient, "/ajax/fun1");
    assertTrue (aAjax.body ().contains ("validate-login-credentials"), aAjax.body ());
  }

  @Test
  public void testPagesAreNotCachedAndCookieIsSameSite () throws Exception
  {
    final HttpResponse <String> aResp = get (createClient (), "/public");
    assertTrue (aResp.headers ().firstValue ("Cache-Control").orElse ("").contains ("no-store"),
                aResp.headers ().toString ());
    for (final String sCookie : aResp.headers ().allValues ("Set-Cookie"))
      if (sCookie.startsWith ("JSESSIONID"))
        assertTrue (sCookie.contains ("SameSite=Lax"), sCookie);
  }

  @Test
  public void testPingOnlyAnswersGet () throws Exception
  {
    final HttpClient aClient = createClient ();
    for (final String sMethod : new String [] { "POST", "PUT", "DELETE", "OPTIONS" })
    {
      final HttpResponse <String> aResp = aClient.send (HttpRequest.newBuilder (URI.create ("http://localhost:" +
                                                                                            getPort () +
                                                                                            "/ping"))
                                                                   .method (sMethod,
                                                                            HttpRequest.BodyPublishers.noBody ())
                                                                   .build (), HttpResponse.BodyHandlers.ofString ());
      assertNotEquals (200, aResp.statusCode (), sMethod);
      assertNotEquals ("pong", aResp.body (), sMethod);
    }
  }

  @Test
  public void testSecurityHeaders () throws Exception
  {
    final HttpClient aClient = createClient ();
    for (final String sPath : new String [] { "/ping",
                                              "/ready",
                                              "/public",
                                              "/secure",
                                              "/stream/css/default.min.css",
                                              "/does-not-exist" })
    {
      final HttpResponse <String> aResp = get (aClient, sPath);
      assertEquals ("nosniff",
                    aResp.headers ().firstValue ("X-Content-Type-Options").orElse (null),
                    "X-Content-Type-Options of " + sPath);
      assertEquals ("DENY",
                    aResp.headers ().firstValue ("X-Frame-Options").orElse (null),
                    "X-Frame-Options of " + sPath);
      assertEquals ("same-origin",
                    aResp.headers ().firstValue ("Referrer-Policy").orElse (null),
                    "Referrer-Policy of " + sPath);
      // Not enabled by default and never over plain HTTP
      assertNull (aResp.headers ().firstValue ("Strict-Transport-Security").orElse (null));
    }

    // The CSP of the application pages
    final String sCSP = get (aClient, "/public").headers ().firstValue ("Content-Security-Policy").orElse ("");
    assertTrue (sCSP.contains ("frame-ancestors 'none'"), sCSP);
    assertTrue (sCSP.contains ("form-action 'self'"), sCSP);
    assertTrue (sCSP.contains ("base-uri 'self'"), sCSP);
  }

  @Test
  public void testDefaultPasswordRefusalDecision ()
  {
    assertTrue (AppWebAppListener.shouldRefuseStart (true, true, true));
    assertFalse (AppWebAppListener.shouldRefuseStart (false, true, true));
    assertFalse (AppWebAppListener.shouldRefuseStart (true, false, true));
    assertFalse (AppWebAppListener.shouldRefuseStart (true, true, false));
  }
}
