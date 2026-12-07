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

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.function.Supplier;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.state.EChange;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.db.jdbc.callback.ConstantPreparedStatementDataProvider;
import com.helger.db.jdbc.executor.DBExecutor;
import com.helger.db.jdbc.executor.DBResultRow;
import com.helger.peppol.reportingcollector.db.CollectorDBException;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.domain.CollectorSource;

/**
 * JDBC implementation of {@link ISourceManager}.
 *
 * @author Philip Helger
 */
public class SourceManagerJdbc extends AbstractCollectorJdbcManager implements ISourceManager
{
  private static final Logger LOGGER = LoggerFactory.getLogger (SourceManagerJdbc.class);
  private static final String COLS = "source_id, display_name, token_hash, enabled, created_dt, last_submission_dt, last_exchange_dt, own_reporting_off_dt, own_reporting_off_by";

  private final String m_sTableName;

  public SourceManagerJdbc (@NonNull final Supplier <? extends DBExecutor> aDBExecSupplier,
                            @NonNull final String sTableNamePrefix,
                            @NonNull final Clock aClock)
  {
    super (aDBExecSupplier, sTableNamePrefix, aClock);
    m_sTableName = getTableName ("rc_source");
  }

  @NonNull
  private static CollectorSource _toSource (@NonNull final DBResultRow aRow)
  {
    return new CollectorSource (aRow.getAsString (0),
                                aRow.getAsString (1),
                                aRow.getAsString (2),
                                aRow.getAsBoolean (3),
                                fromDB (aRow.getAsLocalDateTime (4)),
                                fromDB (aRow.getAsLocalDateTime (5)),
                                fromDB (aRow.getAsLocalDateTime (6)),
                                fromDB (aRow.getAsLocalDateTime (7)),
                                aRow.getAsString (8));
  }

  @Nullable
  private CollectorSource _getSingle (@NonNull final String sWhereColumn, @NonNull final String sValue)
  {
    final ICommonsList <DBResultRow> aRows = newExecutor ().queryAll ("SELECT " +
                                                                      COLS +
                                                                      " FROM " +
                                                                      m_sTableName +
                                                                      " WHERE " +
                                                                      sWhereColumn +
                                                                      "=?",
                                                                      new ConstantPreparedStatementDataProvider (sValue));
    if (aRows == null)
      throw new CollectorDBException ("Failed to read the source by " + sWhereColumn + " - see the preceding log");
    if (aRows.isEmpty ())
      return null;
    return _toSource (aRows.getFirstOrNull ());
  }

  @NonNull
  private EChange _update (@NonNull final String sSourceID,
                           @NonNull final String sWhat,
                           @NonNull final String sSetClause,
                           @Nullable final String sExtraCondition,
                           @NonNull final Object... aSetValues)
  {
    final Object [] aValues = new Object [aSetValues.length + 1];
    System.arraycopy (aSetValues, 0, aValues, 0, aSetValues.length);
    aValues[aSetValues.length] = sSourceID;
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET " +
                                                                 sSetClause +
                                                                 " WHERE source_id=?" +
                                                                 (sExtraCondition == null ? ""
                                                                                          : " AND " + sExtraCondition),
                                                                 new ConstantPreparedStatementDataProvider (aValues));
    if (nUpdated < 0)
      LOGGER.warn ("Failed to " + sWhat + " of source '" + sSourceID + "' - see the preceding log");
    return EChange.valueOf (nUpdated > 0);
  }

  @Nullable
  public CollectorSource createSource (@NonNull @Nonempty final String sSourceID,
                                       @NonNull final String sDisplayName,
                                       @NonNull @Nonempty final String sTokenHash)
  {
    ValueEnforcer.notEmpty (sSourceID, "SourceID");
    ValueEnforcer.isTrue (sSourceID.length () <= CollectorSource.MAX_LEN_SOURCE_ID,
                          () -> "SourceID is longer than " + CollectorSource.MAX_LEN_SOURCE_ID + " characters");
    ValueEnforcer.notNull (sDisplayName, "DisplayName");
    ValueEnforcer.isTrue (sDisplayName.length () <= CollectorSource.MAX_LEN_DISPLAY_NAME,
                          () -> "DisplayName is longer than " + CollectorSource.MAX_LEN_DISPLAY_NAME + " characters");
    ValueEnforcer.notEmpty (sTokenHash, "TokenHash");

    final OffsetDateTime aNow = now ();
    final long nCreated = newExecutor ().insertOrUpdateOrDelete ("INSERT INTO " +
                                                                 m_sTableName +
                                                                 " (source_id, display_name, token_hash, enabled, created_dt) VALUES (?, ?, ?, ?, ?)",
                                                                 new ConstantPreparedStatementDataProvider (sSourceID,
                                                                                                            sDisplayName,
                                                                                                            sTokenHash,
                                                                                                            Boolean.TRUE,
                                                                                                            toDB (aNow)));
    if (nCreated != 1)
    {
      LOGGER.warn ("Failed to create the source '" + sSourceID + "' - see the preceding log");
      return null;
    }
    return new CollectorSource (sSourceID, sDisplayName, sTokenHash, true, aNow, null, null, null, null);
  }

  @Nullable
  public CollectorSource getSourceOfID (@Nullable final String sSourceID)
  {
    if (StringHelper.isEmpty (sSourceID))
      return null;
    return _getSingle ("source_id", sSourceID);
  }

  @Nullable
  public CollectorSource getSourceOfTokenHash (@Nullable final String sTokenHash)
  {
    if (StringHelper.isEmpty (sTokenHash))
      return null;
    return _getSingle ("token_hash", sTokenHash);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <CollectorSource> getAllSources ()
  {
    final ICommonsList <DBResultRow> aRows = newExecutor ().queryAll ("SELECT " +
                                                                      COLS +
                                                                      " FROM " +
                                                                      m_sTableName +
                                                                      " ORDER BY source_id");
    final ICommonsList <CollectorSource> ret = new CommonsArrayList <> ();
    if (aRows == null)
      throw new CollectorDBException ("Failed to read all sources - see the preceding log");
    for (final DBResultRow aRow : aRows)
      ret.add (_toSource (aRow));
    return ret;
  }

  @NonNull
  public EChange updateSource (@Nullable final String sSourceID,
                               @NonNull final String sDisplayName,
                               final boolean bEnabled)
  {
    ValueEnforcer.notNull (sDisplayName, "DisplayName");
    ValueEnforcer.isTrue (sDisplayName.length () <= CollectorSource.MAX_LEN_DISPLAY_NAME,
                          () -> "DisplayName is longer than " + CollectorSource.MAX_LEN_DISPLAY_NAME + " characters");
    if (StringHelper.isEmpty (sSourceID))
      return EChange.UNCHANGED;
    // A source that is enabled again is notified again when it is silent; the reset comes first,
    // because MySQL uses the new value of a column assigned before
    return _update (sSourceID,
                    "update the settings",
                    "silence_notified_dt=CASE WHEN enabled THEN silence_notified_dt ELSE NULL END, display_name=?, enabled=?",
                    null,
                    sDisplayName,
                    Boolean.valueOf (bEnabled));
  }

  @NonNull
  public EChange rotateToken (@Nullable final String sSourceID, @NonNull @Nonempty final String sNewTokenHash)
  {
    ValueEnforcer.notEmpty (sNewTokenHash, "NewTokenHash");
    if (StringHelper.isEmpty (sSourceID))
      return EChange.UNCHANGED;
    return _update (sSourceID, "replace the token", "token_hash=?", null, sNewTokenHash);
  }

  @NonNull
  public EChange confirmOwnReportingOff (@Nullable final String sSourceID, @NonNull @Nonempty final String sUserID)
  {
    ValueEnforcer.notEmpty (sUserID, "UserID");
    ValueEnforcer.isTrue (sUserID.length () <= CollectorSource.MAX_LEN_USER_ID,
                          () -> "UserID is longer than " + CollectorSource.MAX_LEN_USER_ID + " characters");
    if (StringHelper.isEmpty (sSourceID))
      return EChange.UNCHANGED;
    // The first confirmation is kept
    return _update (sSourceID,
                    "confirm the switched off own reporting",
                    "own_reporting_off_dt=?, own_reporting_off_by=?",
                    "own_reporting_off_dt IS NULL",
                    toDB (now ()),
                    sUserID);
  }

  @NonNull
  public EChange updateLastSubmission (@Nullable final String sSourceID, @Nullable final OffsetDateTime aMaxExchangeDT)
  {
    if (StringHelper.isEmpty (sSourceID))
      return EChange.UNCHANGED;
    if (aMaxExchangeDT == null)
      return _update (sSourceID,
                      "update the last submission",
                      "last_submission_dt=?, silence_notified_dt=NULL",
                      null,
                      toDB (now ()));
    // The exchange date time only moves forward
    return _update (sSourceID,
                    "update the last submission",
                    "last_submission_dt=?, silence_notified_dt=NULL, last_exchange_dt=CASE WHEN last_exchange_dt IS NULL OR last_exchange_dt<? THEN ? ELSE last_exchange_dt END",
                    null,
                    toDB (now ()),
                    toDB (aMaxExchangeDT),
                    toDB (aMaxExchangeDT));
  }

  @NonNull
  public EChange markSilenceNotified (@Nullable final String sSourceID, @NonNull final OffsetDateTime aSilentBefore)
  {
    ValueEnforcer.notNull (aSilentBefore, "SilentBefore");
    if (StringHelper.isEmpty (sSourceID))
      return EChange.UNCHANGED;
    final Object [] aValues = { toDB (now ()), sSourceID, toDB (aSilentBefore) };
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET silence_notified_dt=?" +
                                                                 " WHERE source_id=? AND enabled AND silence_notified_dt IS NULL" +
                                                                 " AND (last_submission_dt IS NULL OR last_submission_dt<?)",
                                                                 new ConstantPreparedStatementDataProvider (aValues));
    if (nUpdated < 0)
      LOGGER.warn ("Failed to remember the silence notification of source '" + sSourceID + "' - see the preceding log");
    return EChange.valueOf (nUpdated > 0);
  }
}
