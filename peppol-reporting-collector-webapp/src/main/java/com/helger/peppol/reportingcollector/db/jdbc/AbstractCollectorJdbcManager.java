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

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.function.Supplier;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.db.api.helper.DBValueHelper;
import com.helger.db.jdbc.executor.DBExecutor;
import com.helger.db.jdbc.mgr.AbstractJDBCEnabledManager;

/**
 * Base class of all JDBC managers of the collector. All time stamps are stored as UTC without time
 * zone, as <code>peppol-reporting-backend-sql</code> does, and are bound as parameters: the
 * database clock is never used, so that all instances and the tests use the same clock.
 *
 * @author Philip Helger
 */
public abstract class AbstractCollectorJdbcManager extends AbstractJDBCEnabledManager
{
  private final String m_sTableNamePrefix;
  private final Clock m_aClock;

  protected AbstractCollectorJdbcManager (@NonNull final Supplier <? extends DBExecutor> aDBExecSupplier,
                                          @NonNull final String sTableNamePrefix,
                                          @NonNull final Clock aClock)
  {
    super (aDBExecSupplier);
    ValueEnforcer.notNull (sTableNamePrefix, "TableNamePrefix");
    ValueEnforcer.notNull (aClock, "Clock");
    m_sTableNamePrefix = sTableNamePrefix;
    m_aClock = aClock;
  }

  /**
   * @param sTableName
   *        The plain table name. May not be <code>null</code>.
   * @return The table name with the schema prefix. Never <code>null</code>.
   */
  @NonNull
  protected final String getTableName (@NonNull final String sTableName)
  {
    return m_sTableNamePrefix + sTableName;
  }

  /**
   * @return The current date time in UTC, truncated to milliseconds (the precision of the columns).
   *         Never <code>null</code>.
   */
  @NonNull
  protected final OffsetDateTime now ()
  {
    return OffsetDateTime.now (m_aClock).withOffsetSameInstant (ZoneOffset.UTC).truncatedTo (ChronoUnit.MILLIS);
  }

  /**
   * @param aDT
   *        The date time to convert. May be <code>null</code>.
   * @return The value to bind: the UTC wall time. May be <code>null</code>.
   */
  @Nullable
  protected static Timestamp toDB (@Nullable final OffsetDateTime aDT)
  {
    return aDT == null ? null
                       : DBValueHelper.toTimestamp (aDT.withOffsetSameInstant (ZoneOffset.UTC).toLocalDateTime ());
  }

  /**
   * @param aLDT
   *        The UTC wall time as read from the database. May be <code>null</code>.
   * @return The date time with UTC offset. May be <code>null</code>.
   */
  @Nullable
  protected static OffsetDateTime fromDB (@Nullable final LocalDateTime aLDT)
  {
    return aLDT == null ? null : aLDT.atOffset (ZoneOffset.UTC);
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("TableNamePrefix", m_sTableNamePrefix)
                                       .append ("Clock", m_aClock)
                                       .getToString ();
  }
}
