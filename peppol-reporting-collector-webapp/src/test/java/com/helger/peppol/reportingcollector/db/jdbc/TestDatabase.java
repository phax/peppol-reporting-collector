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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

import org.jspecify.annotations.NonNull;

import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.config.Config;
import com.helger.config.ConfigFactory;
import com.helger.config.IConfig;
import com.helger.config.source.MultiConfigurationValueProvider;
import com.helger.config.source.appl.ConfigurationSourceFunction;

/**
 * A database for one test class: the connection of the application configuration (the PostgreSQL of
 * <code>unittest-db-docker-compose.yml</code>), but own schemas for the collector tables and the
 * report storage, which {@link #close()} drops again.
 *
 * @author Philip Helger
 */
public final class TestDatabase implements AutoCloseable
{
  private final IConfig m_aConfig;
  private final String m_sCollectorSchema;
  private final String m_sReportSchema;
  private final CollectorJdbcDatabase m_aDatabase;

  public TestDatabase (@NonNull final Clock aClock)
  {
    final String sSuffix = UUID.randomUUID ().toString ().replace ("-", "").substring (0, 12).toLowerCase (Locale.ROOT);
    m_sCollectorSchema = "test_collector_" + sSuffix;
    m_sReportSchema = "test_report_" + sSuffix;

    final ICommonsMap <String, String> aOverrides = new CommonsHashMap <> ();
    aOverrides.put (CollectorJdbcConfiguration.CONFIG_PREFIX + "schema", m_sCollectorSchema);
    aOverrides.put ("peppol.report.jdbc.schema", m_sReportSchema);
    final IConfig aBase = ConfigFactory.getDefaultConfig ();
    final MultiConfigurationValueProvider aVP = new MultiConfigurationValueProvider ();
    aVP.addConfigurationSource (new ConfigurationSourceFunction (sKey -> aOverrides.containsKey (sKey) ? aOverrides.get (sKey)
                                                                                                       : aBase.getAsString (sKey)));
    m_aConfig = Config.create (aVP).setReplaceVariables (false);
    m_aDatabase = new CollectorJdbcDatabase (m_aConfig, aClock);
  }

  @NonNull
  public IConfig getConfig ()
  {
    return m_aConfig;
  }

  @NonNull
  public String getCollectorSchema ()
  {
    return m_sCollectorSchema;
  }

  @NonNull
  public CollectorJdbcDatabase getDatabase ()
  {
    return m_aDatabase;
  }

  /**
   * Run a plain SQL statement outside of the managers, e.g. to check the schema.
   *
   * @param sSQL
   *        The SQL to execute. May not be <code>null</code>.
   * @throws SQLException
   *         on error
   */
  public void executeRaw (@NonNull final String sSQL) throws SQLException
  {
    final CollectorJdbcConfiguration aJdbcConfig = new CollectorJdbcConfiguration (m_aConfig);
    try (final Connection aConnection = DriverManager.getConnection (aJdbcConfig.getJdbcUrl (),
                                                                     aJdbcConfig.getJdbcUser (),
                                                                     aJdbcConfig.getJdbcPassword ());
         final Statement aStatement = aConnection.createStatement ())
    {
      aStatement.execute (sSQL);
    }
  }

  public void close () throws SQLException
  {
    m_aDatabase.close ();
    executeRaw ("DROP SCHEMA IF EXISTS " + m_sCollectorSchema + " CASCADE");
    executeRaw ("DROP SCHEMA IF EXISTS " + m_sReportSchema + " CASCADE");
  }
}
