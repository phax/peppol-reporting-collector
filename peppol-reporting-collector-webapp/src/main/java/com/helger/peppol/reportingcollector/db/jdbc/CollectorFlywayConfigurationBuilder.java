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

import org.jspecify.annotations.NonNull;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.config.IConfig;
import com.helger.db.api.config.IJdbcConfiguration;
import com.helger.db.flyway.FlywayConfigurationBuilderConfig;

/**
 * The Flyway configuration of the collector tables, with the keys
 * <code>peppol.collector.flyway.*</code>. The connection falls back to the JDBC configuration, the
 * schema is created by default, and the history table has an own name, so that it never collides
 * with the one of the report storage.
 *
 * @author Philip Helger
 */
public class CollectorFlywayConfigurationBuilder extends FlywayConfigurationBuilderConfig
{
  /** The Flyway configuration prefix */
  public static final String FLYWAY_CONFIG_PREFIX = "peppol.collector.flyway.";
  /** The default name of the Flyway history table */
  public static final String DEFAULT_HISTORY_TABLE = "flyway_schema_history_collector";

  public CollectorFlywayConfigurationBuilder (@NonNull final IConfig aConfig,
                                              @NonNull final IJdbcConfiguration aJdbcConfig)
  {
    super (aConfig, FLYWAY_CONFIG_PREFIX);
    ValueEnforcer.notNull (aJdbcConfig, "JdbcConfig");

    // Fallback to the JDBC configuration
    if (jdbcUrl () == null)
      jdbcUrl (aJdbcConfig.getJdbcUrl ());
    if (jdbcUser () == null)
      jdbcUser (aJdbcConfig.getJdbcUser ());
    if (jdbcPassword () == null)
      jdbcPassword (aJdbcConfig.getJdbcPassword ());

    // Defaults of the collector
    if (!aConfig.containsConfiguredValue (getConfigKeySchemaCreate ()))
      schemaCreate (true);
    if (historyTable () == null)
      historyTable (DEFAULT_HISTORY_TABLE);
  }
}
