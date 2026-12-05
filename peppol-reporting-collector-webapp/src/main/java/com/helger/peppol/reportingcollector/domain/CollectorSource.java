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

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.id.IHasID;
import com.helger.base.tostring.ToStringGenerator;

/**
 * An Access Point deployment that submits reporting items (table <code>rc_source</code>). The token
 * itself is never part of it, only its hash (ADR 0005).
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorSource implements IHasID <String>
{
  public static final int MAX_LEN_SOURCE_ID = 64;
  public static final int MAX_LEN_DISPLAY_NAME = 255;
  public static final int MAX_LEN_USER_ID = 64;

  private final String m_sSourceID;
  private final String m_sDisplayName;
  private final String m_sTokenHash;
  private final boolean m_bEnabled;
  private final OffsetDateTime m_aCreatedDT;
  private final OffsetDateTime m_aLastSubmissionDT;
  private final OffsetDateTime m_aLastExchangeDT;
  private final OffsetDateTime m_aOwnReportingOffDT;
  private final String m_sOwnReportingOffBy;

  public CollectorSource (@NonNull @Nonempty final String sSourceID,
                          @NonNull final String sDisplayName,
                          @NonNull @Nonempty final String sTokenHash,
                          final boolean bEnabled,
                          @NonNull final OffsetDateTime aCreatedDT,
                          @Nullable final OffsetDateTime aLastSubmissionDT,
                          @Nullable final OffsetDateTime aLastExchangeDT,
                          @Nullable final OffsetDateTime aOwnReportingOffDT,
                          @Nullable final String sOwnReportingOffBy)
  {
    ValueEnforcer.notEmpty (sSourceID, "SourceID");
    ValueEnforcer.notNull (sDisplayName, "DisplayName");
    ValueEnforcer.notEmpty (sTokenHash, "TokenHash");
    ValueEnforcer.notNull (aCreatedDT, "CreatedDT");
    m_sSourceID = sSourceID;
    m_sDisplayName = sDisplayName;
    m_sTokenHash = sTokenHash;
    m_bEnabled = bEnabled;
    m_aCreatedDT = aCreatedDT;
    m_aLastSubmissionDT = aLastSubmissionDT;
    m_aLastExchangeDT = aLastExchangeDT;
    m_aOwnReportingOffDT = aOwnReportingOffDT;
    m_sOwnReportingOffBy = sOwnReportingOffBy;
  }

  @NonNull
  @Nonempty
  public String getSourceID ()
  {
    return m_sSourceID;
  }

  /**
   * @return The source ID, for the UI. Same as {@link #getSourceID()}.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sSourceID;
  }

  @NonNull
  public String getDisplayName ()
  {
    return m_sDisplayName;
  }

  /**
   * @return The hex encoded SHA-256 hash of the token. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getTokenHash ()
  {
    return m_sTokenHash;
  }

  public boolean isEnabled ()
  {
    return m_bEnabled;
  }

  @NonNull
  public OffsetDateTime getCreatedDT ()
  {
    return m_aCreatedDT;
  }

  @Nullable
  public OffsetDateTime getLastSubmissionDT ()
  {
    return m_aLastSubmissionDT;
  }

  @Nullable
  public OffsetDateTime getLastExchangeDT ()
  {
    return m_aLastExchangeDT;
  }

  /**
   * @return When the operator confirmed that the source creates and sends no reports itself (Q23).
   *         May be <code>null</code> if not yet confirmed.
   */
  @Nullable
  public OffsetDateTime getOwnReportingOffDT ()
  {
    return m_aOwnReportingOffDT;
  }

  @Nullable
  public String getOwnReportingOffBy ()
  {
    return m_sOwnReportingOffBy;
  }

  public boolean isOwnReportingOffConfirmed ()
  {
    return m_aOwnReportingOffDT != null;
  }

  @Override
  public String toString ()
  {
    // The token hash is not secret, but there is no need to log it
    return new ToStringGenerator (null).append ("SourceID", m_sSourceID)
                                       .append ("DisplayName", m_sDisplayName)
                                       .append ("Enabled", m_bEnabled)
                                       .append ("CreatedDT", m_aCreatedDT)
                                       .append ("LastSubmissionDT", m_aLastSubmissionDT)
                                       .append ("LastExchangeDT", m_aLastExchangeDT)
                                       .append ("OwnReportingOffDT", m_aOwnReportingOffDT)
                                       .append ("OwnReportingOffBy", m_sOwnReportingOffBy)
                                       .getToString ();
  }
}
