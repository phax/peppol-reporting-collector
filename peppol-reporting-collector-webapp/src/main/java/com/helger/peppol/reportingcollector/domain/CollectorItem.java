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
package com.helger.peppol.reportingcollector.domain;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.PeppolReportingItemWithID;

/**
 * One reporting item of an envelope, as it is stored in <code>rc_item</code>: the item ID of the
 * source, the item itself and the JSON version it was received in.
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorItem
{
  /** The limit of peppol-reporting, never an own number (U1) */
  public static final int MAX_LEN_ITEM_ID = PeppolReportingItemWithID.MAX_LEN_ITEM_ID;

  private final String m_sItemID;
  private final PeppolReportingItem m_aItem;
  private final int m_nItemVersion;

  public CollectorItem (@NonNull @Nonempty final String sItemID,
                        @NonNull final PeppolReportingItem aItem,
                        final int nItemVersion)
  {
    ValueEnforcer.notEmpty (sItemID, "ItemID");
    ValueEnforcer.isTrue (sItemID.length () <= MAX_LEN_ITEM_ID,
                          () -> "ItemID is longer than " + MAX_LEN_ITEM_ID + " characters");
    ValueEnforcer.notNull (aItem, "Item");
    ValueEnforcer.isGT0 (nItemVersion, "ItemVersion");
    m_sItemID = sItemID;
    m_aItem = aItem;
    m_nItemVersion = nItemVersion;
  }

  @NonNull
  @Nonempty
  public String getItemID ()
  {
    return m_sItemID;
  }

  @NonNull
  public PeppolReportingItem getItem ()
  {
    return m_aItem;
  }

  public int getItemVersion ()
  {
    return m_nItemVersion;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("ItemID", m_sItemID)
                                       .append ("Item", m_aItem)
                                       .append ("ItemVersion", m_nItemVersion)
                                       .getToString ();
  }
}
