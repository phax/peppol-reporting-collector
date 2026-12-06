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
package com.helger.peppol.reportingcollector.ui;

import java.time.Duration;

import org.jspecify.annotations.NonNull;

import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.photon.bootstrap5.uictrls.ext.BootstrapLoginManager;
import com.helger.web.scope.IRequestWebScopeWithoutResponse;

/**
 * The login manager of the secure application.
 *
 * @author Philip Helger
 */
public final class AppLoginManager extends BootstrapLoginManager
{
  /** The waiting time after a failed login, multiplied with the number of consecutive failures */
  public static final Duration FAILED_LOGIN_WAITING_TIME = Duration.ofSeconds (1);

  public AppLoginManager ()
  {
    super (CApp.getApplicationTitle () + " - Login");
    setRequiredRoleIDs (CApp.REQUIRED_ROLE_IDS_VIEWER);
    // Every consecutive failed login of a user (or of an IP address for an unknown user) waits one
    // second longer
    setFailedLoginWaitingTime (FAILED_LOGIN_WAITING_TIME);
  }

  /**
   * The per-IP throttling of failed logins uses the transport level address only. The forwarding
   * headers are set by the client and would let an attacker choose a new address for every try.
   * Behind a trusted proxy, <code>server.forward-headers-strategy=native</code> makes the servlet
   * container set the client address from the proxy headers.
   */
  @Override
  protected String getRemoteAddressForThrottling (@NonNull final IRequestWebScopeWithoutResponse aRequestScope)
  {
    return aRequestScope.getRemoteAddr ();
  }
}
