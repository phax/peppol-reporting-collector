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

import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.config.Config;
import com.helger.config.IConfig;
import com.helger.config.source.MultiConfigurationValueProvider;
import com.helger.config.source.appl.ConfigurationSourceFunction;
import com.helger.db.api.config.IJdbcConfiguration;
import com.helger.db.flyway.IFlywayConfiguration;
import com.helger.peppol.reportingsupport.sql.PeppolReportFlywayConfigurationBuilder;
import com.helger.peppol.reportingsupport.sql.PeppolReportJdbcConfiguration;

/**
 * Creates the configuration for the SQL report storage of peppol-reporting-support. Its keys
 * <code>peppol.report.jdbc.*</code> and <code>peppol.report.flyway.*</code> default to the
 * connection of the collector with the schema <code>report</code> (ADR 0008); every key that is
 * configured explicitly wins.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportStorageConfig
{
  /** The default schema of the report storage */
  public static final String DEFAULT_SCHEMA = "report";

  private ReportStorageConfig ()
  {}

  private static void _putIfNotNull (@NonNull final Map <String, String> aMap,
                                     @NonNull final String sKey,
                                     @Nullable final String sValue)
  {
    if (sValue != null)
      aMap.put (sKey, sValue);
  }

  /**
   * @param aConfig
   *        The configuration of the collector. May not be <code>null</code>.
   * @param aJdbcConfig
   *        The JDBC configuration of the collector. May not be <code>null</code>.
   * @param aFlywayConfig
   *        The Flyway configuration of the collector. May not be <code>null</code>.
   * @return The configuration to pass to <code>PeppolReportSQLHandler</code>. Never
   *         <code>null</code>.
   */
  @NonNull
  public static IConfig create (@NonNull final IConfig aConfig,
                                @NonNull final IJdbcConfiguration aJdbcConfig,
                                @NonNull final IFlywayConfiguration aFlywayConfig)
  {
    ValueEnforcer.notNull (aConfig, "Config");
    ValueEnforcer.notNull (aJdbcConfig, "JdbcConfig");
    ValueEnforcer.notNull (aFlywayConfig, "FlywayConfig");

    final String sJdbc = PeppolReportJdbcConfiguration.CONFIG_PREFIX;
    final String sFlyway = PeppolReportFlywayConfigurationBuilder.FLYWAY_CONFIG_PREFIX;
    final ICommonsMap <String, String> aDefaults = new CommonsHashMap <> ();
    _putIfNotNull (aDefaults, sJdbc + "database-type", aJdbcConfig.getJdbcDatabaseType ());
    _putIfNotNull (aDefaults, sJdbc + "driver", aJdbcConfig.getJdbcDriver ());
    _putIfNotNull (aDefaults, sJdbc + "url", aJdbcConfig.getJdbcUrl ());
    _putIfNotNull (aDefaults, sJdbc + "user", aJdbcConfig.getJdbcUser ());
    _putIfNotNull (aDefaults, sJdbc + "password", aJdbcConfig.getJdbcPassword ());
    aDefaults.put (sJdbc + "schema", DEFAULT_SCHEMA);
    aDefaults.put (sFlyway + "enabled", Boolean.toString (aFlywayConfig.isFlywayEnabled ()));
    _putIfNotNull (aDefaults, sFlyway + "jdbc.url", aFlywayConfig.getFlywayJdbcUrl ());
    _putIfNotNull (aDefaults, sFlyway + "jdbc.user", aFlywayConfig.getFlywayJdbcUser ());
    _putIfNotNull (aDefaults, sFlyway + "jdbc.password", aFlywayConfig.getFlywayJdbcPassword ());
    aDefaults.put (sFlyway + "jdbc.schema-create", Boolean.toString (aFlywayConfig.isFlywaySchemaCreate ()));

    // One source: the explicitly configured value, else the default
    final MultiConfigurationValueProvider aVP = new MultiConfigurationValueProvider ();
    aVP.addConfigurationSource (new ConfigurationSourceFunction (sKey -> {
      final String sValue = aConfig.getAsString (sKey);
      return sValue != null ? sValue : aDefaults.get (sKey);
    }));
    // The values are resolved by the collector configuration already
    return Config.create (aVP).setReplaceVariables (false);
  }
}
