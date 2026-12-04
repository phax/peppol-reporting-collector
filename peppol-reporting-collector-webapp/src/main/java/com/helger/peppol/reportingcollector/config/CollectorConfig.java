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
package com.helger.peppol.reportingcollector.config;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.debug.GlobalDebug;
import com.helger.config.ConfigFactory;
import com.helger.config.IConfig;

/**
 * Typed access to the configuration as contained in the <code>application.properties</code> file,
 * in system properties or in environment variables (ADR 0013).
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorConfig
{
  /** The default <code>max-age</code> of the HSTS header: one year */
  public static final long DEFAULT_HSTS_MAX_AGE_SECONDS = 31_536_000L;

  private CollectorConfig ()
  {}

  @NonNull
  public static IConfig getConfig ()
  {
    return ConfigFactory.getDefaultConfig ();
  }

  @Nullable
  public static String getGlobalDebug ()
  {
    return getConfig ().getAsString ("global.debug");
  }

  @Nullable
  public static String getGlobalProduction ()
  {
    return getConfig ().getAsString ("global.production");
  }

  @Nullable
  public static String getDataPath ()
  {
    return getConfig ().getAsString ("global.datapath");
  }

  public static boolean isCheckFileAccess ()
  {
    return getConfig ().getAsBoolean ("webapp.checkfileaccess", false);
  }

  public static boolean isTestVersion ()
  {
    return getConfig ().getAsBoolean ("webapp.testversion", GlobalDebug.isDebugMode ());
  }

  /**
   * @return The initial password of the predefined administrator user, as used when the user is
   *         created the first time. May be <code>null</code> or empty if not configured.
   */
  @Nullable
  public static String getInitialAdminPassword ()
  {
    return getConfig ().getAsString ("peppol.collector.admin.initial-password");
  }

  /**
   * @return <code>true</code> if the application must refuse to start in production mode
   *         (<code>global.production=true</code>) as long as the predefined administrator still has
   *         the default password. Defaults to <code>true</code>.
   */
  public static boolean isRefuseDefaultAdminPasswordInProduction ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.admin.refuse-default-password-in-production", true);
  }

  /**
   * @return <code>true</code> if the header <code>Strict-Transport-Security</code> should be sent.
   *         Defaults to <code>false</code>, because the header is only valid over HTTPS and should
   *         only be sent if the application is reachable via HTTPS only (e.g. behind a TLS
   *         terminating proxy).
   */
  public static boolean isHstsEnabled ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.security.hsts.enabled", false);
  }

  /**
   * @return The <code>max-age</code> in seconds of the HSTS header. Defaults to one year.
   */
  public static long getHstsMaxAgeSeconds ()
  {
    final long ret = getConfig ().getAsLong ("peppol.collector.security.hsts.max-age-seconds",
                                             DEFAULT_HSTS_MAX_AGE_SECONDS);
    return ret >= 0 ? ret : DEFAULT_HSTS_MAX_AGE_SECONDS;
  }
}
