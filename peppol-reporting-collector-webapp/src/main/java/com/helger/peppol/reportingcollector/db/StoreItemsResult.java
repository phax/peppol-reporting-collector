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

import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * The result of storing the items of one envelope: how many were inserted and which item IDs were
 * already stored before (ADR 0006).
 *
 * @author Philip Helger
 */
@Immutable
public final class StoreItemsResult
{
  private final int m_nInsertedCount;
  private final ICommonsList <String> m_aDuplicateItemIDs;

  public StoreItemsResult (@Nonnegative final int nInsertedCount, @NonNull final List <String> aDuplicateItemIDs)
  {
    ValueEnforcer.isGE0 (nInsertedCount, "InsertedCount");
    ValueEnforcer.notNull (aDuplicateItemIDs, "DuplicateItemIDs");
    m_nInsertedCount = nInsertedCount;
    m_aDuplicateItemIDs = new CommonsArrayList <> (aDuplicateItemIDs);
  }

  /**
   * @return The number of newly stored items.
   */
  @Nonnegative
  public int getInsertedCount ()
  {
    return m_nInsertedCount;
  }

  /**
   * @return The number of items that were already stored.
   */
  @Nonnegative
  public int getDuplicateCount ()
  {
    return m_aDuplicateItemIDs.size ();
  }

  /**
   * @return The item IDs that were already stored, in the order of the envelope. Never
   *         <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <String> getAllDuplicateItemIDs ()
  {
    return m_aDuplicateItemIDs.getClone ();
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("InsertedCount", m_nInsertedCount)
                                       .append ("DuplicateItemIDs", m_aDuplicateItemIDs)
                                       .getToString ();
  }
}
