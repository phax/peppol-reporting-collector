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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.state.ESuccess;
import com.helger.collection.commons.ICommonsMap;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reportingcollector.domain.CollectorItem;

/**
 * Access to the reporting items (<code>rc_item</code>). Items are only ever inserted; they are
 * deleted by the retention job only (ADR 0006).
 *
 * @author Philip Helger
 */
public interface IItemManager
{
  /**
   * Store the items of one envelope in one transaction: all or nothing. An item whose (source ID,
   * item ID) is already stored is skipped and reported as duplicate; the first stored entry wins
   * (Q9).
   *
   * @param sSourceID
   *        The ID of the existing source the items come from. May neither be <code>null</code> nor
   *        empty.
   * @param aItems
   *        The items of the envelope. May not be <code>null</code>.
   * @return The result, or <code>null</code> if storing failed and nothing was stored (e.g.
   *         database not reachable). An item ID that occurs twice in one envelope is a duplicate
   *         the second time.
   */
  @Nullable
  StoreItemsResult storeItems (@NonNull @Nonempty String sSourceID, @NonNull List <CollectorItem> aItems);

  /**
   * @return The number of stored items of all sources.
   */
  long getItemCount ();

  /**
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @return The number of stored items of the source.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  long getItemCount (@Nullable String sSourceID);

  /**
   * Read stored items of one source, e.g. to compare duplicates with what is stored (Q9).
   *
   * @param sSourceID
   *        The source ID. May neither be <code>null</code> nor empty.
   * @param aItemIDs
   *        The item IDs to read. May not be <code>null</code>.
   * @return A map from item ID to the stored item; item IDs that are not stored are missing. Never
   *         <code>null</code>.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsMap <String, CollectorItem> getAllItems (@NonNull @Nonempty String sSourceID,
                                                   @NonNull Collection <String> aItemIDs);

  /**
   * Get the highest receive time of the items with an exchange date in the provided range. This is
   * the cut-off of a report: everything received later is a late item (ADR 0011).
   *
   * @param aStartDateIncl
   *        The first day, inclusive, UTC. May not be <code>null</code>.
   * @param aEndDateIncl
   *        The last day, inclusive, UTC. May not be <code>null</code>.
   * @return The highest receive time, or <code>null</code> if there is no item in the range.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  @Nullable
  OffsetDateTime getMaxReceivedDT (@NonNull LocalDate aStartDateIncl, @NonNull LocalDate aEndDateIncl);

  /**
   * Count the items with an exchange date in the provided range that were received after the
   * provided time: the late items of a report (ADR 0011).
   *
   * @param aStartDateIncl
   *        The first day, inclusive, UTC. May not be <code>null</code>.
   * @param aEndDateIncl
   *        The last day, inclusive, UTC. May not be <code>null</code>.
   * @param aReceivedAfterExcl
   *        Only items received after this time are counted. <code>null</code> counts every item of
   *        the range - for a report that was built from no items.
   * @return The number of items, &ge; 0.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  long getItemCountReceivedAfter (@NonNull LocalDate aStartDateIncl,
                                  @NonNull LocalDate aEndDateIncl,
                                  @Nullable OffsetDateTime aReceivedAfterExcl);

  /**
   * Delete the items with an exchange date in the provided range. Only the retention job does this
   * (ADR 0006).
   *
   * @param aStartDateIncl
   *        The first day, inclusive, UTC. May not be <code>null</code>.
   * @param aEndDateIncl
   *        The last day, inclusive, UTC. May not be <code>null</code>.
   * @return The number of deleted items, &ge; 0.
   * @throws CollectorDBException
   *         if the items could not be deleted
   */
  long deleteItems (@NonNull LocalDate aStartDateIncl, @NonNull LocalDate aEndDateIncl);

  /**
   * Pass every item with an exchange date in the provided range to the consumer, while the result
   * is read. This is the read access of the report creation
   * (<code>IPeppolReportingItemReader</code>).
   *
   * @param aStartDateIncl
   *        The first day, inclusive, UTC. May not be <code>null</code>.
   * @param aEndDateIncl
   *        The last day, inclusive, UTC. May not be <code>null</code>.
   * @param aReceivedUntilIncl
   *        Only items received at or before this time are passed on. May be <code>null</code> to
   *        pass on all items of the range.
   * @param aConsumer
   *        The consumer of the items. May not be <code>null</code>.
   * @return {@link ESuccess#FAILURE} if the items could not be read completely.
   */
  @NonNull
  ESuccess forEachItem (@NonNull LocalDate aStartDateIncl,
                        @NonNull LocalDate aEndDateIncl,
                        @Nullable OffsetDateTime aReceivedUntilIncl,
                        @NonNull Consumer <? super PeppolReportingItem> aConsumer);
}
