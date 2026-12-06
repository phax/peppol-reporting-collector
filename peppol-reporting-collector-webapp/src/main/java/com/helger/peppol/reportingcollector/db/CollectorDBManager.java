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
package com.helger.peppol.reportingcollector.db;

import java.time.Clock;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.UsedViaReflection;
import com.helger.base.exception.InitializationException;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.jdbc.CollectorJdbcDatabase;
import com.helger.peppol.reportingsupport.IPeppolReportStorage;
import com.helger.peppol.reportingsupport.IPeppolReportStorageReader;
import com.helger.scope.IScope;
import com.helger.scope.singleton.AbstractGlobalSingleton;

/**
 * The database of the running application, created when the web application starts and closed when
 * it stops. It gives access to all managers.
 *
 * @author Philip Helger
 */
public final class CollectorDBManager extends AbstractGlobalSingleton
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorDBManager.class);

  private CollectorJdbcDatabase m_aDatabase;

  /**
   * @deprecated Only called via reflection
   */
  @Deprecated (forRemoval = false)
  @UsedViaReflection
  public CollectorDBManager ()
  {}

  @Override
  protected void onAfterInstantiation (@NonNull final IScope aScope)
  {
    try
    {
      m_aDatabase = new CollectorJdbcDatabase (CollectorConfig.getConfig (), Clock.systemUTC ());
    }
    catch (final RuntimeException ex)
    {
      throw new InitializationException ("Failed to initialise the database of the collector", ex);
    }
  }

  @Override
  protected void onBeforeDestroy (@NonNull final IScope aScopeToBeDestroyed)
  {
    if (m_aDatabase != null)
    {
      m_aDatabase.close ();
      m_aDatabase = null;
    }
    else
      LOGGER.warn ("The database of the collector was never initialised");
  }

  @NonNull
  public static CollectorDBManager getInstance ()
  {
    return getGlobalSingleton (CollectorDBManager.class);
  }

  /**
   * @return <code>true</code> if the database answers a trivial query now (readiness check).
   */
  public static boolean isDatabaseReachable ()
  {
    return getInstance ().m_aDatabase.isReachable ();
  }

  @NonNull
  public static ISourceManager getSourceMgr ()
  {
    return getInstance ().m_aDatabase.getSourceMgr ();
  }

  @NonNull
  public static IItemManager getItemMgr ()
  {
    return getInstance ().m_aDatabase.getItemMgr ();
  }

  @NonNull
  public static IRunManager getRunMgr ()
  {
    return getInstance ().m_aDatabase.getRunMgr ();
  }

  @NonNull
  public static IPeppolReportStorage getReportStorage ()
  {
    return getInstance ().m_aDatabase.getReportStorage ();
  }

  @NonNull
  public static IPeppolReportStorageReader getReportStorageReader ()
  {
    return getInstance ().m_aDatabase.getReportStorage ();
  }
}
