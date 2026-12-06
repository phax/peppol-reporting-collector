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

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.error.ErrorPage;
import org.springframework.boot.web.error.ErrorPageRegistrar;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;

import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.photon.bootstrap5.stub.init.PhotonStubServletInitializer;

import jakarta.servlet.Servlet;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletRegistration;

/**
 * Registers the ph-oton listener, filters and servlets in the embedded servlet container. This
 * replaces the <code>web.xml</code> of a classic ph-oton web application and the
 * <code>ServletContainerInitializer</code> of the ph-oton stub (ADR 0002).<br>
 * The order matters: the application listener must be registered before the listener of the ph-oton
 * stub, which is added as a side effect of
 * {@link PhotonStubServletInitializer#registerServlets(jakarta.servlet.ServletContext)}.
 *
 * @author Philip Helger
 */
@Configuration (proxyBeanMethods = false)
public class PhotonServletConfiguration
{
  private static final Logger LOGGER = LoggerFactory.getLogger (PhotonServletConfiguration.class);

  /**
   * The ph-oton stub servlets that are not registered: "/api/*" belongs to the ingest API (Spring
   * MVC); the user upload and user stream would let anybody upload and serve files (e.g. an SVG with
   * a script) without login; the go servlet has no mappings in the application.
   */
  public static final List <String> DISABLED_STUB_SERVLETS = List.of (PhotonStubServletInitializer.SERVLET_NAME_API,
                                                                                            PhotonStubServletInitializer.SERVLET_NAME_USER_UPLOAD,
                                                                                            PhotonStubServletInitializer.SERVLET_NAME_USER_STREAM,
                                                                                            PhotonStubServletInitializer.SERVLET_NAME_GO);

  @Bean
  @Order (Ordered.HIGHEST_PRECEDENCE)
  public ServletListenerRegistrationBean <AppWebAppListener> appWebAppListener ()
  {
    return new ServletListenerRegistrationBean <> (new AppWebAppListener ());
  }

  @Bean
  @Order (Ordered.HIGHEST_PRECEDENCE + 1)
  public ServletContextInitializer photonStubServletInitializer ()
  {
    return aSC -> {
      final String sDisabled = aSC.getInitParameter (PhotonStubServletInitializer.INIT_PARAMETER_DISABLED_SERVLETS);
      if (StringHelper.isEmpty (sDisabled))
        aSC.setInitParameter (PhotonStubServletInitializer.INIT_PARAMETER_DISABLED_SERVLETS,
                              StringImplode.getImploded (',', DISABLED_STUB_SERVLETS));
      else
        for (final String sName : DISABLED_STUB_SERVLETS)
          if (!PhotonStubServletInitializer.getDisabledServletNames (aSC).contains (sName))
            throw new IllegalStateException ("The context parameter '" +
                                             PhotonStubServletInitializer.INIT_PARAMETER_DISABLED_SERVLETS +
                                             "' must contain '" +
                                             sName +
                                             "'");
      LOGGER.info ("Registering the ph-oton stub servlets via Spring Boot");
      PhotonStubServletInitializer.registerServlets (aSC);
    };
  }

  /**
   * Adds the standard security headers to all responses; runs before everything else.
   */
  @Bean
  public FilterRegistrationBean <SecurityHeadersFilter> securityHeadersFilter ()
  {
    final FilterRegistrationBean <SecurityHeadersFilter> ret = new FilterRegistrationBean <> (new SecurityHeadersFilter ());
    ret.addUrlPatterns ("/*");
    ret.setOrder (Ordered.HIGHEST_PRECEDENCE);
    return ret;
  }

  @Bean
  public FilterRegistrationBean <SecureLoginFilter> secureLoginFilter ()
  {
    final FilterRegistrationBean <SecureLoginFilter> ret = new FilterRegistrationBean <> (new SecureLoginFilter ());
    // "/ajax/*" serves the Ajax functions of the ph-oton pages, e.g. of the statistics page
    ret.addUrlPatterns ("/secure/*", "/secureajax/*", "/secureaction/*", "/ajax/*");
    return ret;
  }

  private static void _addServlet (final ServletContext aSC,
                                   final String sName,
                                   final Class <? extends Servlet> aServletClass,
                                   final String sUrlPattern)
  {
    final ServletRegistration.Dynamic aReg = aSC.addServlet (sName, aServletClass);
    aReg.setAsyncSupported (true);
    aReg.addMapping (sUrlPattern);
  }

  /**
   * The application servlets are registered by class and not as Spring beans on purpose: ph-oton
   * servlets require the global scope in their constructor, which is only created by the
   * {@link AppWebAppListener} when the servlet context is started. Spring would create bean
   * instances too early ("No global scope object has been set!"). When registered by class, the
   * servlet container creates the instance on the first use, after the listener ran.
   */
  @Bean
  @Order (Ordered.HIGHEST_PRECEDENCE + 2)
  public ServletContextInitializer appServletInitializer ()
  {
    return aSC -> {
      _addServlet (aSC, "SecureApplicationServlet", SecureApplicationServlet.class, "/secure/*");
      _addServlet (aSC, "PublicApplicationServlet", PublicApplicationServlet.class, "/public/*");
      // The empty pattern is the exact match of the context root
      _addServlet (aSC, "AppRootServlet", AppRootServlet.class, "");
      _addServlet (aSC, "AppErrorServlet", AppErrorServlet.class, "/error/*");
      // The CSPReportingServlet is not registered: the pages use ECSPMode.CSP_ON, which sends no report
      // URI, and the servlet reads request bodies without a size limit
      // Health check: no login required
      _addServlet (aSC, "PingPongServlet", PingPongServlet.class, PingPongServlet.SERVLET_DEFAULT_PATH);
      _addServlet (aSC, "ReadyServlet", ReadyServlet.class, ReadyServlet.SERVLET_DEFAULT_PATH);
    };
  }

  @Bean
  public ErrorPageRegistrar errorPageRegistrar ()
  {
    return aRegistry -> aRegistry.addErrorPages (new ErrorPage (HttpStatus.FORBIDDEN, "/error/403"),
                                                 new ErrorPage (HttpStatus.NOT_FOUND, "/error/404"));
  }
}
