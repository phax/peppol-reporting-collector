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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.numeric.mutable.MutableInt;
import com.helger.base.state.ESuccess;
import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.db.api.EDatabaseSystemType;
import com.helger.db.api.helper.DBValueHelper;
import com.helger.db.jdbc.callback.ConstantPreparedStatementDataProvider;
import com.helger.db.jdbc.callback.IResultSetRowCallback;
import com.helger.db.jdbc.executor.DBExecutor;
import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.StoreItemsResult;
import com.helger.peppol.reportingcollector.domain.CollectorItem;

/**
 * JDBC implementation of {@link IItemManager}. The duplicate-skipping insert is database specific
 * (ADR 0006).
 *
 * @author Philip Helger
 */
public class ItemManagerJdbc extends AbstractCollectorJdbcManager implements IItemManager
{
  private static final Logger LOGGER = LoggerFactory.getLogger (ItemManagerJdbc.class);
  private static final String INSERT_COLS = "source_id, item_id, received_dt, exchangedt, sending, c2id, c3id, dtscheme, dtvalue, procscheme, procvalue, tp, c1cc, c4cc, enduserid, item_version";

  private final String m_sTableName;
  private final String m_sInsertSQL;

  public ItemManagerJdbc (@NonNull final Supplier <? extends DBExecutor> aDBExecSupplier,
                          @NonNull final String sTableNamePrefix,
                          @NonNull final Clock aClock,
                          @NonNull final EDatabaseSystemType eDBType)
  {
    super (aDBExecSupplier, sTableNamePrefix, aClock);
    ValueEnforcer.notNull (eDBType, "DBType");
    m_sTableName = getTableName ("rc_item");
    m_sInsertSQL = switch (eDBType)
    {
      // 1 affected row = inserted, 0 = the key exists already; a concurrent insert of the same key
      // waits for the other transaction and then also reports 0
      case POSTGRESQL -> "INSERT INTO " +
                         m_sTableName +
                         " (" +
                         INSERT_COLS +
                         ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (source_id, item_id) DO NOTHING";
      default -> throw new IllegalArgumentException ("The database type " +
                                                     eDBType.getID () +
                                                     " is not supported for items");
    };
  }

  @NonNull
  private static ConstantPreparedStatementDataProvider _toInsertParams (@NonNull final String sSourceID,
                                                                       @NonNull final OffsetDateTime aReceivedDT,
                                                                       @NonNull final CollectorItem aCollectorItem)
  {
    final PeppolReportingItem aItem = aCollectorItem.getItem ();
    // The lengths are checked when the envelope is read; trimming is the backstop, as in
    // peppol-reporting-backend-sql
    return new ConstantPreparedStatementDataProvider (sSourceID,
                                                      aCollectorItem.getItemID (),
                                                      toDB (aReceivedDT),
                                                      toDB (aItem.getExchangeDTUTC ()),
                                                      Boolean.valueOf (aItem.isSending ()),
                                                      DBValueHelper.getTrimmedToLength (aItem.getC2ID (),
                                                                                        PeppolReportingItem.MAX_LEN_C2_ID),
                                                      DBValueHelper.getTrimmedToLength (aItem.getC3ID (),
                                                                                        PeppolReportingItem.MAX_LEN_C3_ID),
                                                      DBValueHelper.getTrimmedToLength (aItem.getDocTypeIDScheme (),
                                                                                        PeppolReportingItem.MAX_LEN_DOCTYPE_SCHEME),
                                                      DBValueHelper.getTrimmedToLength (aItem.getDocTypeIDValue (),
                                                                                        PeppolReportingItem.MAX_LEN_DOCTYPE_VALUE),
                                                      DBValueHelper.getTrimmedToLength (aItem.getProcessIDScheme (),
                                                                                        PeppolReportingItem.MAX_LEN_PROCESS_SCHEME),
                                                      DBValueHelper.getTrimmedToLength (aItem.getProcessIDValue (),
                                                                                        PeppolReportingItem.MAX_LEN_PROCESS_VALUE),
                                                      DBValueHelper.getTrimmedToLength (aItem.getTransportProtocol (),
                                                                                        PeppolReportingItem.MAX_LEN_TRANSPORT_PROTOCOL),
                                                      DBValueHelper.getTrimmedToLength (aItem.getC1CountryCode (),
                                                                                        PeppolReportingItem.MAX_LEN_C1_COUNTRY_CODE),
                                                      DBValueHelper.getTrimmedToLength (aItem.getC4CountryCode (),
                                                                                        PeppolReportingItem.MAX_LEN_C4_COUNTRY_CODE),
                                                      DBValueHelper.getTrimmedToLength (aItem.getEndUserID (),
                                                                                        PeppolReportingItem.MAX_LEN_END_USER_ID),
                                                      Integer.valueOf (aCollectorItem.getItemVersion ()));
  }

  @Nullable
  public StoreItemsResult storeItems (@NonNull @Nonempty final String sSourceID,
                                      @NonNull final List <CollectorItem> aItems)
  {
    ValueEnforcer.notEmpty (sSourceID, "SourceID");
    ValueEnforcer.noNullValue (aItems, "Items");

    final OffsetDateTime aReceivedDT = now ();
    final MutableInt aInserted = new MutableInt (0);
    final ICommonsList <String> aDuplicateItemIDs = new CommonsArrayList <> ();

    final DBExecutor aExecutor = newExecutor ();
    final ESuccess eSuccess = aExecutor.performInTransaction ( () -> {
      for (final CollectorItem aItem : aItems)
      {
        final long nAffected = aExecutor.insertOrUpdateOrDelete (m_sInsertSQL,
                                                                 _toInsertParams (sSourceID, aReceivedDT, aItem));
        if (nAffected == 1)
          aInserted.inc ();
        else
          if (nAffected == 0)
            aDuplicateItemIDs.add (aItem.getItemID ());
          else
          {
            // An error - the executor already marked the transaction for rollback
            throw new IllegalStateException ("Failed to store item '" +
                                             aItem.getItemID () +
                                             "' of source '" +
                                             sSourceID +
                                             "' (" +
                                             nAffected +
                                             ")");
          }
      }
    });
    if (eSuccess.isFailure ())
    {
      LOGGER.warn ("Failed to store the " +
                   aItems.size () +
                   " items of source '" +
                   sSourceID +
                   "' - nothing was stored, see the preceding log");
      return null;
    }
    return new StoreItemsResult (aInserted.intValue (), aDuplicateItemIDs);
  }

  public long getItemCount ()
  {
    return newExecutor ().queryCount ("SELECT COUNT(*) FROM " + m_sTableName);
  }

  @NonNull
  public ESuccess forEachItem (@NonNull final LocalDate aStartDateIncl,
                               @NonNull final LocalDate aEndDateIncl,
                               @NonNull final Consumer <? super PeppolReportingItem> aConsumer)
  {
    ValueEnforcer.notNull (aStartDateIncl, "StartDateIncl");
    ValueEnforcer.notNull (aEndDateIncl, "EndDateIncl");
    ValueEnforcer.isTrue ( () -> !aEndDateIncl.isBefore (aStartDateIncl), "EndDateIncl must not be before StartDateIncl");
    ValueEnforcer.notNull (aConsumer, "Consumer");

    // Map each row while the ResultSet is open and pass it on directly. The DBExecutor turns all
    // exceptions into a failure, so remember the one of the consumer to re-throw it afterwards.
    final Wrapper <RuntimeException> aConsumerEx = new Wrapper <> ();
    final IResultSetRowCallback aRowCallback = aRow -> {
      if (aConsumerEx.isSet ())
        return;
      final PeppolReportingItem aItem = PeppolReportingItem.builder ()
                                                           .exchangeDateTimeInUTC (aRow.getAsLocalDateTime (0))
                                                           .direction (aRow.getAsBoolean (1) ? EReportingDirection.SENDING
                                                                                             : EReportingDirection.RECEIVING)
                                                           .c2ID (aRow.getAsString (2))
                                                           .c3ID (aRow.getAsString (3))
                                                           .docTypeIDScheme (aRow.getAsString (4))
                                                           .docTypeIDValue (aRow.getAsString (5))
                                                           .processIDScheme (aRow.getAsString (6))
                                                           .processIDValue (aRow.getAsString (7))
                                                           .transportProtocol (aRow.getAsString (8))
                                                           .c1CountryCode (aRow.getAsString (9))
                                                           .c4CountryCode (aRow.getAsString (10))
                                                           .endUserID (aRow.getAsString (11))
                                                           .build ();
      try
      {
        aConsumer.accept (aItem);
      }
      catch (final RuntimeException ex)
      {
        aConsumerEx.set (ex);
      }
    };
    final ESuccess ret = newExecutor ().queryAll ("SELECT exchangedt, sending, c2id, c3id, dtscheme, dtvalue, procscheme, procvalue, tp, c1cc, c4cc, enduserid FROM " +
                                                  m_sTableName +
                                                  " WHERE exchangedt >= ? AND exchangedt < ?",
                                                  new ConstantPreparedStatementDataProvider (DBValueHelper.toTimestamp (aStartDateIncl.atStartOfDay ()),
                                                                                             DBValueHelper.toTimestamp (aEndDateIncl.plusDays (1)
                                                                                                                                    .atStartOfDay ())),
                                                  aRowCallback);
    if (aConsumerEx.isSet ())
      throw aConsumerEx.get ();
    return ret;
  }
}
