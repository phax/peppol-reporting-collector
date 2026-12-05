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
package com.helger.peppol.reportingcollector.run;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.backend.IPeppolReportingItemReader;
import com.helger.peppol.reporting.api.backend.PeppolReportingBackendException;
import com.helger.peppol.reportingcollector.db.IItemManager;

/**
 * The reader of the report creation on the stored items (<code>rc_item</code>, ADR 0006), so that
 * the reports are built with the same code as in phoss AP. Only items received at or before the
 * cut-off are read (ADR 0011).
 *
 * @author Philip Helger
 */
public final class CollectorItemReader implements IPeppolReportingItemReader
{
  private final IItemManager m_aItemMgr;
  private final OffsetDateTime m_aReceivedUntilIncl;

  /**
   * @param aItemMgr
   *        The item store. May not be <code>null</code>.
   * @param aReceivedUntilIncl
   *        Only items received at or before this time are read. May be <code>null</code> to read all
   *        items.
   */
  public CollectorItemReader (@NonNull final IItemManager aItemMgr, @Nullable final OffsetDateTime aReceivedUntilIncl)
  {
    ValueEnforcer.notNull (aItemMgr, "ItemMgr");
    m_aItemMgr = aItemMgr;
    m_aReceivedUntilIncl = aReceivedUntilIncl;
  }

  /**
   * @return The cut-off of this reader. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getReceivedUntilIncl ()
  {
    return m_aReceivedUntilIncl;
  }

  public void forEachReportingItem (@NonNull final LocalDate aStartDateIncl,
                                    @NonNull final LocalDate aEndDateIncl,
                                    @NonNull final Consumer <? super PeppolReportingItem> aConsumer) throws PeppolReportingBackendException
  {
    if (m_aItemMgr.forEachItem (aStartDateIncl, aEndDateIncl, m_aReceivedUntilIncl, aConsumer).isFailure ())
      throw new PeppolReportingBackendException ("Failed to read the reporting items between " +
                                                 aStartDateIncl +
                                                 " and " +
                                                 aEndDateIncl +
                                                 " - see the preceding log");
  }
}
