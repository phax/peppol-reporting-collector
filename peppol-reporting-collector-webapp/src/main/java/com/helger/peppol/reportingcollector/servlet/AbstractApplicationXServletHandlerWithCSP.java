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

import com.helger.http.CHttpHeader;
import com.helger.http.csp.CSPDirective;
import com.helger.http.csp.CSPPolicy;
import com.helger.http.csp.CSPSourceList;
import com.helger.http.csp.ECSPMode;
import com.helger.photon.app.csrf.CSRFSessionManager;
import com.helger.photon.core.servlet.AbstractApplicationXServletHandler;
import com.helger.servlet.response.UnifiedResponse;
import com.helger.web.scope.IRequestWebScopeWithoutResponse;

/**
 * CSP enabled application servlet handler
 *
 * @author Philip Helger
 */
public abstract class AbstractApplicationXServletHandlerWithCSP extends AbstractApplicationXServletHandler
{
  private final ECSPMode m_eCSPMode;

  protected AbstractApplicationXServletHandlerWithCSP (@NonNull final ECSPMode eCSPMode)
  {
    m_eCSPMode = eCSPMode;
  }

  @Override
  public void handleRequest (final IRequestWebScopeWithoutResponse aRequestScope,
                             final UnifiedResponse aUnifiedResponse) throws Exception
  {
    final CSPSourceList aScriptSrcList = new CSPSourceList ().addKeywordSelf ()
                                                             .addNonce (CSRFSessionManager.getInstance ().getNonce ())
                                                             .addKeywordReportSample ();
    final CSPSourceList aStyleSrcList = new CSPSourceList ().addKeywordSelf ()
                                                            .addNonce (CSRFSessionManager.getInstance ().getNonce ())
                                                            .addKeywordReportSample ();
    // Required for inline style attributes of ph-oton controls
    final CSPSourceList aStyleSrcAttrList = new CSPSourceList ().addKeywordSelf ().addKeywordUnsafeInline ();
    // Allow data images for Bootstrap 5
    final CSPSourceList aImgSrcList = new CSPSourceList ().addKeywordSelf ().addHost ("data:");
    final CSPSourceList aConnectSrcList = new CSPSourceList ().addKeywordSelf ();
    final CSPSourceList aFontSrcList = new CSPSourceList ().addKeywordSelf ();

    final CSPPolicy aPolicy = new CSPPolicy ();
    aPolicy.addDirective (CSPDirective.createDefaultSrc (new CSPSourceList ().addKeywordNone ()))
           .addDirective (CSPDirective.createScriptSrc (aScriptSrcList))
           .addDirective (CSPDirective.createStyleSrc (aStyleSrcList))
           .addDirective (CSPDirective.createStyleSrcAttr (aStyleSrcAttrList))
           .addDirective (CSPDirective.createImgSrc (aImgSrcList))
           .addDirective (CSPDirective.createConnectSrc (aConnectSrcList))
           .addDirective (CSPDirective.createFontSrc (aFontSrcList))
           // No framing (clickjacking), forms only post to this application, no foreign base URI
           .addDirective (CSPDirective.createFrameAncestors (new CSPSourceList ().addKeywordNone ()))
           .addDirective (CSPDirective.createFormAction (new CSPSourceList ().addKeywordSelf ()))
           .addDirective (CSPDirective.createBaseURI ("'self'"));

    if (m_eCSPMode.isReporting ())
    {
      // Report only if enabled - avoid spamming
      aPolicy.addDirective (CSPDirective.createReportURI (aRequestScope.getContextPath () +
                                                          CSPReportingServlet.SERVLET_DEFAULT_PATH));
    }

    // Default
    aUnifiedResponse.addCustomResponseHeader (m_eCSPMode.isReportingOnly () ? CHttpHeader.CONTENT_SECURITY_POLICY_REPORT_ONLY
                                                                            : CHttpHeader.CONTENT_SECURITY_POLICY,
                                              aPolicy.getAsString ());
    // The pages show personal and secret data (e.g. a token once): never cache them
    aUnifiedResponse.disableCaching ();

    super.handleRequest (aRequestScope, aUnifiedResponse);
  }
}
