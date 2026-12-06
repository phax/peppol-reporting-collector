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
package com.helger.peppol.reportingcollector.db.jdbc;

import java.io.IOException;
import java.time.Clock;
import java.util.EnumSet;
import java.util.Set;

import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.migration.JavaMigration;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringImplode;
import com.helger.config.IConfig;
import com.helger.db.api.EDatabaseSystemType;
import com.helger.db.api.helper.DBSystemHelper;
import com.helger.db.flyway.FlywayConfiguration;
import com.helger.db.flyway.FlywayMigrationRunner;
import com.helger.db.jdbc.DataSourceProviderFromJdbcConfiguration;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingsupport.sql.PeppolReportSQLHandler;
import com.helger.peppol.reportingsupport.sql.PeppolReportStorageSQL;

/**
 * The SQL store of the collector: runs the Flyway migration of the collector tables, creates the
 * data source and the managers, and sets up the SQL report storage of peppol-reporting-support in
 * its own schema with its own migration (ADR 0007, ADR 0008). Close it on shutdown.
 *
 * @author Philip Helger
 */
public final class CollectorJdbcDatabase implements AutoCloseable
{
  /** The SQL databases supported so far: PostgreSQL in slice 1, MySQL follows in phase 9 */
  public static final Set <EDatabaseSystemType> SUPPORTED_DB_TYPES = EnumSet.of (EDatabaseSystemType.POSTGRESQL);

  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorJdbcDatabase.class);

  private final CollectorJdbcConfiguration m_aJdbcConfig;
  private final DataSourceProviderFromJdbcConfiguration m_aDSP;
  private final SourceManagerJdbc m_aSourceMgr;
  private final ItemManagerJdbc m_aItemMgr;
  private final RunManagerJdbc m_aRunMgr;
  private final PeppolReportSQLHandler m_aReportSQLHandler;
  private final PeppolReportStorageSQL m_aReportStorage;

  /**
   * @param aConfig
   *        The configuration to read. May not be <code>null</code>.
   * @param aClock
   *        The clock of all time stamps. May not be <code>null</code>.
   * @throws IllegalStateException
   *         if the database type is missing or not supported
   */
  public CollectorJdbcDatabase (@NonNull final IConfig aConfig, @NonNull final Clock aClock)
  {
    ValueEnforcer.notNull (aConfig, "Config");
    ValueEnforcer.notNull (aClock, "Clock");

    m_aJdbcConfig = new CollectorJdbcConfiguration (aConfig);
    final EDatabaseSystemType eDBType = m_aJdbcConfig.getJdbcDatabaseSystemType ();
    if (eDBType == null || !SUPPORTED_DB_TYPES.contains (eDBType))
      throw new IllegalStateException (getInvalidDatabaseTypeMessage (m_aJdbcConfig.getJdbcDatabaseType ()));

    // Collector tables
    final FlywayConfiguration aFlywayConfig = new CollectorFlywayConfigurationBuilder (aConfig, m_aJdbcConfig).build ();
    if (aFlywayConfig.isFlywayEnabled ())
      FlywayMigrationRunner.runFlyway (m_aJdbcConfig,
                                       aFlywayConfig,
                                       "db/collector-" + eDBType.getID (),
                                       (JavaMigration []) null,
                                       (Callback []) null);
    else
      LOGGER.warn ("The Flyway migration of the collector tables is disabled according to the configuration");

    m_aDSP = new DataSourceProviderFromJdbcConfiguration (m_aJdbcConfig);
    final String sTableNamePrefix = DBSystemHelper.getTableNamePrefix (eDBType, m_aJdbcConfig.getJdbcSchema ());
    m_aSourceMgr = new SourceManagerJdbc (this::_newExecutor, sTableNamePrefix, aClock);
    m_aItemMgr = new ItemManagerJdbc (this::_newExecutor, sTableNamePrefix, aClock, eDBType);
    m_aRunMgr = new RunManagerJdbc (this::_newExecutor, sTableNamePrefix, aClock, eDBType);

    // Report storage of peppol-reporting-support, with its own Flyway migration
    m_aReportSQLHandler = new PeppolReportSQLHandler (ReportStorageConfig.create (aConfig,
                                                                                  m_aJdbcConfig,
                                                                                  aFlywayConfig));
    m_aReportStorage = new PeppolReportStorageSQL (m_aReportSQLHandler, m_aReportSQLHandler.getTableNamePrefix ());

    LOGGER.info ("The " + eDBType.getDisplayName () + " database of the collector is ready");
  }

  @NonNull
  private CollectorDBExecutor _newExecutor ()
  {
    return new CollectorDBExecutor (m_aDSP, m_aJdbcConfig);
  }

  /**
   * @param sConfiguredDBType
   *        The configured database type as is. May be <code>null</code>.
   * @return The error message for a missing or unsupported database type. Never <code>null</code>.
   */
  @NonNull
  public static String getInvalidDatabaseTypeMessage (@Nullable final String sConfiguredDBType)
  {
    return "The configuration property '" +
           CollectorJdbcConfiguration.CONFIG_KEY_DATABASE_TYPE +
           "' MUST be one of " +
           StringImplode.imploder ().source (SUPPORTED_DB_TYPES, EDatabaseSystemType::getID).separator (", ").build () +
           " - provided value is '" +
           sConfiguredDBType +
           "'";
  }

  /**
   * @return <code>true</code> if the database answers a trivial query now.
   */
  public boolean isReachable ()
  {
    return _newExecutor ().queryCount ("SELECT 1") == 1;
  }

  @NonNull
  public ISourceManager getSourceMgr ()
  {
    return m_aSourceMgr;
  }

  @NonNull
  public IItemManager getItemMgr ()
  {
    return m_aItemMgr;
  }

  @NonNull
  public IRunManager getRunMgr ()
  {
    return m_aRunMgr;
  }

  @NonNull
  public PeppolReportStorageSQL getReportStorage ()
  {
    return m_aReportStorage;
  }

  public void close ()
  {
    LOGGER.info ("Closing the database of the collector");
    m_aReportSQLHandler.close ();
    try
    {
      m_aDSP.close ();
    }
    catch (final IOException ex)
    {
      LOGGER.error ("Failed to close the data source of the collector", ex);
    }
  }
}
