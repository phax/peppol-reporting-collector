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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.domain.CollectorSource;

/**
 * Access to the sources (<code>rc_source</code>).
 *
 * @author Philip Helger
 */
public interface ISourceManager
{
  /**
   * Create a new enabled source.
   *
   * @param sSourceID
   *        The source ID. May neither be <code>null</code> nor empty.
   * @param sDisplayName
   *        The display name. May not be <code>null</code>.
   * @param sTokenHash
   *        The hex encoded SHA-256 hash of the token. May neither be <code>null</code> nor empty.
   * @return The created source or <code>null</code> if it could not be created, e.g. because the
   *         source ID or the token hash is already in use.
   */
  @Nullable
  CollectorSource createSource (@NonNull @Nonempty String sSourceID,
                                @NonNull String sDisplayName,
                                @NonNull @Nonempty String sTokenHash);

  /**
   * @param sSourceID
   *        The source ID to look up. May be <code>null</code>.
   * @return The source or <code>null</code> if there is none.
   */
  @Nullable
  CollectorSource getSourceOfID (@Nullable String sSourceID);

  /**
   * @param sTokenHash
   *        The token hash to look up. May be <code>null</code>.
   * @return The source or <code>null</code> if there is none.
   */
  @Nullable
  CollectorSource getSourceOfTokenHash (@Nullable String sTokenHash);

  /**
   * @return All sources, ordered by source ID. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <CollectorSource> getAllSources ();
}
