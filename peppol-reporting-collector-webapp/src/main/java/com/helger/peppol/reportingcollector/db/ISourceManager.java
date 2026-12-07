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

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.state.EChange;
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
   * @throws CollectorDBException
   *         if the database could not be read
   */
  @Nullable
  CollectorSource getSourceOfID (@Nullable String sSourceID);

  /**
   * @param sTokenHash
   *        The token hash to look up. May be <code>null</code>.
   * @return The source or <code>null</code> if there is none.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  @Nullable
  CollectorSource getSourceOfTokenHash (@Nullable String sTokenHash);

  /**
   * @return All sources, ordered by source ID. Never <code>null</code>.
   * @throws CollectorDBException
   *         if the database could not be read
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <CollectorSource> getAllSources ();

  /**
   * Change the display name and the enabled state of a source. A disabled source gets HTTP 401.
   *
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @param sDisplayName
   *        The new display name. May not be <code>null</code>.
   * @param bEnabled
   *        The new enabled state.
   * @return {@link EChange#CHANGED} if the source exists and was updated.
   */
  @NonNull
  EChange updateSource (@Nullable String sSourceID, @NonNull String sDisplayName, boolean bEnabled);

  /**
   * Replace the token of a source. The old token is invalid at once (ADR 0005).
   *
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @param sNewTokenHash
   *        The hex encoded SHA-256 hash of the new token. May neither be <code>null</code> nor
   *        empty.
   * @return {@link EChange#CHANGED} if the source exists and was updated.
   */
  @NonNull
  EChange rotateToken (@Nullable String sSourceID, @NonNull @Nonempty String sNewTokenHash);

  /**
   * Remember that the operator confirmed that the source creates and sends no reports itself (Q23).
   * A confirmation that exists already is kept.
   *
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @param sUserID
   *        The ID of the user who confirmed. May neither be <code>null</code> nor empty.
   * @return {@link EChange#CHANGED} if the source exists and was not confirmed before.
   */
  @NonNull
  EChange confirmOwnReportingOff (@Nullable String sSourceID, @NonNull @Nonempty String sUserID);

  /**
   * Remember an accepted envelope of the source: the submission time is set to now, and the latest
   * exchange date time is raised to the provided one if that is later.
   *
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @param aMaxExchangeDT
   *        The latest exchange date time of the stored items. May be <code>null</code> if no item
   *        was stored.
   * @return {@link EChange#CHANGED} if the source exists and was updated.
   */
  @NonNull
  EChange updateLastSubmission (@Nullable String sSourceID, @Nullable OffsetDateTime aMaxExchangeDT);

  /**
   * Remember that the notification handlers were told that the source is silent. The update is
   * only made if the source is enabled, is silent (last submission before the provided limit, or
   * none) and was not notified since its last submission - so that exactly one instance notifies.
   * The next submission resets it, and so does enabling a disabled source.
   *
   * @param sSourceID
   *        The source ID. May be <code>null</code>.
   * @param aSilentBefore
   *        A source whose last submission is before this time is silent. May not be
   *        <code>null</code>.
   * @return {@link EChange#CHANGED} if the caller has to notify.
   */
  @NonNull
  EChange markSilenceNotified (@Nullable String sSourceID, @NonNull OffsetDateTime aSilentBefore);
}
