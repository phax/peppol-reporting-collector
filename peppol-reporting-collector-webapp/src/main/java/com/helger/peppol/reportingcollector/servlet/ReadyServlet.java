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

import com.helger.http.EHttpMethod;
import com.helger.xservlet.AbstractXServlet;

/**
 * The servlet to answer the readiness check: HTTP 200 and <code>{"ready":true}</code> if the
 * application can currently serve requests, HTTP 503 and <code>{"ready":false}</code> otherwise. It
 * needs no authentication and does not disclose why the application is not ready.
 *
 * @author Philip Helger
 * @see AppReadiness
 */
public final class ReadyServlet extends AbstractXServlet
{
  public static final String SERVLET_DEFAULT_NAME = "ready";
  public static final String SERVLET_DEFAULT_PATH = '/' + SERVLET_DEFAULT_NAME;

  public ReadyServlet ()
  {
    handlerRegistry ().registerHandler (EHttpMethod.GET, new ReadyXServletHandler ());
    handlerRegistry ().unregisterHandler (EHttpMethod.OPTIONS);
  }
}
