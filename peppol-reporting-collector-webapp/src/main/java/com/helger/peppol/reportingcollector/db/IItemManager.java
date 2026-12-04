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
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.state.ESuccess;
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
   * @return The result, or <code>null</code> if storing failed and nothing was stored (e.g. database
   *         not reachable). An item ID that occurs twice in one envelope is a duplicate the second
   *         time.
   */
  @Nullable
  StoreItemsResult storeItems (@NonNull @Nonempty String sSourceID, @NonNull List <CollectorItem> aItems);

  /**
   * @return The number of stored items of all sources.
   */
  long getItemCount ();

  /**
   * Pass every item with an exchange date in the provided range to the consumer, while the result is
   * read. This is the read access of the report creation (<code>IPeppolReportingItemReader</code>).
   *
   * @param aStartDateIncl
   *        The first day, inclusive, UTC. May not be <code>null</code>.
   * @param aEndDateIncl
   *        The last day, inclusive, UTC. May not be <code>null</code>.
   * @param aConsumer
   *        The consumer of the items. May not be <code>null</code>.
   * @return {@link ESuccess#FAILURE} if the items could not be read completely.
   */
  @NonNull
  ESuccess forEachItem (@NonNull LocalDate aStartDateIncl,
                        @NonNull LocalDate aEndDateIncl,
                        @NonNull Consumer <? super PeppolReportingItem> aConsumer);
}
