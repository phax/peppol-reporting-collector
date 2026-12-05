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
package com.helger.peppol.reportingcollector.sending.phossap;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A minimal stand-in for the outbound API of phoss AP, for the tests: it records the requests and
 * answers with the configured status code and body. Like phoss AP, every submit with a new SBDH
 * instance ID creates a transaction, whose status the status API returns.
 *
 * @author Philip Helger
 */
public final class FakePhossAP implements AutoCloseable
{
  public static final String TOKEN = "test-token-123";

  /**
   * One request received.
   *
   * @param method
   *        HTTP method
   * @param uri
   *        The raw request URI (path and query, still encoded)
   * @param token
   *        The X-Token header
   * @param contentType
   *        The Content-Type header
   * @param body
   *        The request body
   */
  public record Request (String method, String uri, String token, String contentType, String body)
  {}

  private final HttpServer m_aServer;
  private final ICommonsList <Request> m_aRequests = new CommonsArrayList <> ();
  private final ICommonsMap <String, String> m_aStatus = new CommonsHashMap <> ();
  private int m_nSubmitCode = 200;
  private String m_sSubmitBody = "{\"phase4Version\":\"4.0.0\",\"overallSuccess\":true}";
  private int m_nStatusCode = 200;

  public FakePhossAP () throws IOException
  {
    m_aServer = HttpServer.create (new InetSocketAddress ("localhost", 0), 0);
    m_aServer.createContext ("/api/outbound/", this::_handle);
    m_aServer.start ();
  }

  private static void _send (@NonNull final HttpExchange aExchange, final int nCode, @NonNull final String sBody)
                                                                                                                throws IOException
  {
    final byte [] aBytes = sBody.getBytes (StandardCharsets.UTF_8);
    aExchange.getResponseHeaders ().set ("Content-Type", "application/json");
    aExchange.sendResponseHeaders (nCode, aBytes.length == 0 ? -1 : aBytes.length);
    try (final OutputStream aOS = aExchange.getResponseBody ())
    {
      aOS.write (aBytes);
    }
  }

  @Nullable
  private static String _getQueryParam (@NonNull final String sRawQuery, @NonNull final String sName)
  {
    for (final String sPart : sRawQuery.split ("&"))
      if (sPart.startsWith (sName + "="))
        return sPart.substring (sName.length () + 1);
    return null;
  }

  private void _handle (@NonNull final HttpExchange aExchange) throws IOException
  {
    final String sBody;
    try (final InputStream aIS = aExchange.getRequestBody ())
    {
      sBody = new String (aIS.readAllBytes (), StandardCharsets.UTF_8);
    }
    final String sURI = aExchange.getRequestURI ().getRawPath () +
                        (aExchange.getRequestURI ().getRawQuery () != null ? "?" +
                                                                            aExchange.getRequestURI ()
                                                                                     .getRawQuery ()
                                                                           : "");
    final Request aRequest = new Request (aExchange.getRequestMethod (),
                                          sURI,
                                          aExchange.getRequestHeaders ().getFirst ("X-Token"),
                                          aExchange.getRequestHeaders ().getFirst ("Content-Type"),
                                          sBody);
    final int nCode;
    final String sAnswer;
    synchronized (this)
    {
      m_aRequests.add (aRequest);
      final String sPath = aExchange.getRequestURI ().getRawPath ();
      if (!TOKEN.equals (aRequest.token ()))
      {
        nCode = 401;
        sAnswer = "";
      }
      else
        if (sPath.startsWith ("/api/outbound/submit/"))
        {
          nCode = m_nSubmitCode;
          sAnswer = m_sSubmitBody;
          final String sSbdhInstanceID = _getQueryParam (aExchange.getRequestURI ().getRawQuery (), "sbdhInstanceID");
          if ((nCode == 200 || nCode == 422) && sSbdhInstanceID != null && sAnswer.contains ("phase4Version"))
            m_aStatus.put (sSbdhInstanceID, nCode == 200 ? "sent" : "failed");
        }
        else
          if (sPath.startsWith ("/api/outbound/status/"))
          {
            final String sID = sPath.substring ("/api/outbound/status/".length ());
            final String sStatus = m_aStatus.get (sID);
            if (m_nStatusCode != 200)
            {
              nCode = m_nStatusCode;
              sAnswer = "Internal error";
            }
            else
              if (sStatus == null)
              {
                nCode = 404;
                sAnswer = "";
              }
              else
              {
                nCode = 200;
                sAnswer = "{\"id\":\"tx-1\",\"sbdhInstanceID\":\"" + sID + "\",\"status\":\"" + sStatus + "\"}";
              }
          }
          else
          {
            nCode = 404;
            sAnswer = "";
          }
    }
    _send (aExchange, nCode, sAnswer);
  }

  /**
   * @return The base URL of the fake AP, without trailing slash.
   */
  @NonNull
  public String getBaseURL ()
  {
    return "http://localhost:" + m_aServer.getAddress ().getPort ();
  }

  @NonNull
  public synchronized ICommonsList <Request> getAllRequests ()
  {
    return m_aRequests.getClone ();
  }

  public synchronized void setSubmitAnswer (final int nCode, @NonNull final String sBody)
  {
    m_nSubmitCode = nCode;
    m_sSubmitBody = sBody;
  }

  public synchronized void setStatusCode (final int nCode)
  {
    m_nStatusCode = nCode;
  }

  public synchronized void setTransactionStatus (@NonNull final String sSbdhInstanceID, @NonNull final String sStatus)
  {
    m_aStatus.put (sSbdhInstanceID, sStatus);
  }

  /**
   * @return The configuration keys of the profile <code>phoss-ap</code> for this fake AP, below the
   *         provided prefix.
   */
  @NonNull
  public Map <String, String> getConfig (@NonNull final String sKeyPrefix)
  {
    final ICommonsMap <String, String> ret = new CommonsHashMap <> ();
    ret.put (sKeyPrefix + "url", getBaseURL () + "/");
    ret.put (sKeyPrefix + "token", TOKEN);
    return ret;
  }

  public void close ()
  {
    m_aServer.stop (0);
  }
}
