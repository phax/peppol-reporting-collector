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
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.string.StringHelper;
import com.helger.config.IConfig;
import com.helger.db.api.CJDBC_MySQL;
import com.helger.db.api.CJDBC_PostgreSQL;
import com.helger.db.api.EDatabaseSystemType;
import com.helger.db.api.config.JdbcConfigurationConfig;

/**
 * The JDBC configuration of the collector tables, with the keys
 * <code>peppol.collector.jdbc.*</code> (wiki page "Configuration"). Differences to the generic
 * ph-db configuration:
 * <ul>
 * <li>The database type is read from <code>peppol.collector.database-type</code>, because it also
 * selects MongoDB.</li>
 * <li>The JDBC driver defaults to the driver of the database type.</li>
 * <li>The schema defaults to <code>collector</code>.</li>
 * </ul>
 *
 * @author Philip Helger
 */
@Immutable
public class CollectorJdbcConfiguration extends JdbcConfigurationConfig
{
  /** The JDBC configuration prefix */
  public static final String CONFIG_PREFIX = "peppol.collector.jdbc.";
  /** The configuration key of the database type */
  public static final String CONFIG_KEY_DATABASE_TYPE = "peppol.collector.database-type";
  /** The default schema of the collector tables */
  public static final String DEFAULT_SCHEMA = "collector";

  public CollectorJdbcConfiguration (@NonNull final IConfig aConfig)
  {
    super (aConfig, CONFIG_PREFIX);
  }

  @Override
  @Nullable
  public String getJdbcDatabaseType ()
  {
    return getConfig ().getAsString (CONFIG_KEY_DATABASE_TYPE);
  }

  @Override
  @Nullable
  public String getJdbcDriver ()
  {
    final String ret = super.getJdbcDriver ();
    if (StringHelper.isNotEmpty (ret))
      return ret;

    final EDatabaseSystemType eDBType = getJdbcDatabaseSystemType ();
    if (eDBType == null)
      return null;
    return switch (eDBType)
    {
      case POSTGRESQL -> CJDBC_PostgreSQL.DEFAULT_JDBC_DRIVER_CLASS_NAME;
      case MYSQL -> CJDBC_MySQL.DEFAULT_JDBC_DRIVER_CLASS_NAME_V8;
      default -> null;
    };
  }

  @Override
  @Nullable
  public String getJdbcSchema ()
  {
    final String ret = super.getJdbcSchema ();
    return ret != null ? ret : DEFAULT_SCHEMA;
  }
}
