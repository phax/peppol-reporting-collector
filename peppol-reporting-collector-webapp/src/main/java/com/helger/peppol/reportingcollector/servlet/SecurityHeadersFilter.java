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

import org.jspecify.annotations.NonNull;

import com.helger.http.CHttpHeader;
import com.helger.peppol.reportingcollector.config.CollectorConfig;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Adds the standard security headers to every response, including the static resources and the
 * error pages: <code>X-Content-Type-Options</code>, <code>X-Frame-Options</code> and
 * <code>Referrer-Policy</code>. The header <code>Strict-Transport-Security</code> is only added if
 * it is enabled in the configuration and the request arrived via HTTPS (directly or, as indicated
 * by <code>X-Forwarded-Proto</code>, via a TLS terminating proxy). The Content-Security-Policy is
 * set by {@link AbstractApplicationXServletHandlerWithCSP} for the application pages.
 *
 * @author Philip Helger
 */
public final class SecurityHeadersFilter implements Filter
{
  public static final String VALUE_REFERRER_POLICY = "same-origin";

  private final boolean m_bHstsEnabled;
  private final long m_nHstsMaxAgeSeconds;

  /**
   * Constructor using the application configuration.
   */
  public SecurityHeadersFilter ()
  {
    this (CollectorConfig.isHstsEnabled (), CollectorConfig.getHstsMaxAgeSeconds ());
  }

  /**
   * Constructor.
   *
   * @param bHstsEnabled
   *        <code>true</code> to send the HSTS header for HTTPS requests.
   * @param nHstsMaxAgeSeconds
   *        The <code>max-age</code> of the HSTS header in seconds.
   */
  public SecurityHeadersFilter (final boolean bHstsEnabled, final long nHstsMaxAgeSeconds)
  {
    m_bHstsEnabled = bHstsEnabled;
    m_nHstsMaxAgeSeconds = nHstsMaxAgeSeconds;
  }

  private static boolean _isHttps (@NonNull final HttpServletRequest aRequest)
  {
    if (aRequest.isSecure ())
      return true;
    final String sForwardedProto = aRequest.getHeader (CHttpHeader.X_FORWARDED_PROTO);
    return sForwardedProto != null && "https".equalsIgnoreCase (sForwardedProto.trim ());
  }

  public void doFilter (@NonNull final ServletRequest aRequest,
                        @NonNull final ServletResponse aResponse,
                        @NonNull final FilterChain aChain) throws IOException, ServletException
  {
    if (aResponse instanceof final HttpServletResponse aHttpResponse)
    {
      aHttpResponse.setHeader (CHttpHeader.X_CONTENT_TYPE_OPTIONS, CHttpHeader.VALUE_NOSNIFF);
      aHttpResponse.setHeader (CHttpHeader.X_FRAME_OPTIONS, CHttpHeader.VALUE_DENY);
      aHttpResponse.setHeader (CHttpHeader.REFERRER_POLICY, VALUE_REFERRER_POLICY);
      if (m_bHstsEnabled && aRequest instanceof final HttpServletRequest aHttpRequest && _isHttps (aHttpRequest))
        aHttpResponse.setHeader (CHttpHeader.STRICT_TRANSPORT_SECURITY, "max-age=" + m_nHstsMaxAgeSeconds);
    }
    aChain.doFilter (aRequest, aResponse);
  }
}
