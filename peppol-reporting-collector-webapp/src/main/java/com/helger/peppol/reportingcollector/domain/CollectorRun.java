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
import java.time.YearMonth;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.builder.IBuilder;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.id.IHasID;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * One report run: one row of <code>rc_run</code> (ADR 0010). Use {@link #builder()} to create it.
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorRun implements IHasID <String>
{
  public static final int MAX_LEN_SENDING_PROFILE = 64;
  public static final int MAX_LEN_CREATED_BY = 64;
  public static final int MAX_LEN_SBDH_INSTANCE_ID = 64;
  public static final int MAX_LEN_RELEASE_CONFIRMED_BY = 64;
  public static final int MAX_LEN_COMPLETENESS_OVERRIDE_BY = 64;
  /** The creator of the runs created by the monthly schedule */
  public static final String CREATED_BY_SCHEDULER = "scheduler";

  private final long m_nID;
  private final YearMonth m_aPeriod;
  private final EPeppolReportType m_eReportType;
  private final int m_nGeneration;
  private final ERunState m_eState;
  private final String m_sSendingProfile;
  private final boolean m_bHold;
  private final Integer m_aItemCount;
  private final OffsetDateTime m_aItemsUntilDT;
  private final String m_sReportID;
  private final String m_sSendingReportID;
  private final EReportDeliveryStatus m_eDeliveryStatus;
  private final String m_sDeliveryStatusRaw;
  private final OffsetDateTime m_aDeliveryStatusDT;
  private final String m_sReleaseConfirmedBy;
  private final String m_sSbdhInstanceID;
  private final String m_sLeaseOwner;
  private final OffsetDateTime m_aLeaseUntil;
  private final int m_nAttemptCount;
  private final OffsetDateTime m_aNextAttemptDT;
  private final String m_sLastError;
  private final OffsetDateTime m_aCreatedDT;
  private final OffsetDateTime m_aSubmittedDT;
  private final OffsetDateTime m_aCompletedDT;
  private final String m_sCreatedBy;
  private final String m_sCompletenessWarning;
  private final String m_sCompletenessOverrideBy;

  CollectorRun (@NonNull final Builder aBuilder)
  {
    ValueEnforcer.notNull (aBuilder.m_aPeriod, "Period");
    ValueEnforcer.notNull (aBuilder.m_eReportType, "ReportType");
    ValueEnforcer.notNull (aBuilder.m_eState, "State");
    ValueEnforcer.notNull (aBuilder.m_aCreatedDT, "CreatedDT");
    ValueEnforcer.notNull (aBuilder.m_sCreatedBy, "CreatedBy");
    m_nID = aBuilder.m_nID;
    m_aPeriod = aBuilder.m_aPeriod;
    m_eReportType = aBuilder.m_eReportType;
    m_nGeneration = aBuilder.m_nGeneration;
    m_eState = aBuilder.m_eState;
    m_sSendingProfile = aBuilder.m_sSendingProfile;
    m_bHold = aBuilder.m_bHold;
    m_aItemCount = aBuilder.m_aItemCount;
    m_aItemsUntilDT = aBuilder.m_aItemsUntilDT;
    m_sReportID = aBuilder.m_sReportID;
    m_sSendingReportID = aBuilder.m_sSendingReportID;
    m_eDeliveryStatus = aBuilder.m_eDeliveryStatus;
    m_sDeliveryStatusRaw = aBuilder.m_sDeliveryStatusRaw;
    m_aDeliveryStatusDT = aBuilder.m_aDeliveryStatusDT;
    m_sReleaseConfirmedBy = aBuilder.m_sReleaseConfirmedBy;
    m_sSbdhInstanceID = aBuilder.m_sSbdhInstanceID;
    m_sLeaseOwner = aBuilder.m_sLeaseOwner;
    m_aLeaseUntil = aBuilder.m_aLeaseUntil;
    m_nAttemptCount = aBuilder.m_nAttemptCount;
    m_aNextAttemptDT = aBuilder.m_aNextAttemptDT;
    m_sLastError = aBuilder.m_sLastError;
    m_aCreatedDT = aBuilder.m_aCreatedDT;
    m_aSubmittedDT = aBuilder.m_aSubmittedDT;
    m_aCompletedDT = aBuilder.m_aCompletedDT;
    m_sCreatedBy = aBuilder.m_sCreatedBy;
    m_sCompletenessWarning = aBuilder.m_sCompletenessWarning;
    m_sCompletenessOverrideBy = aBuilder.m_sCompletenessOverrideBy;
  }

  /**
   * @return The technical ID of the run.
   */
  public long getRunID ()
  {
    return m_nID;
  }

  /**
   * @return The technical ID of the run as a string, e.g. for the UI. Never <code>null</code>.
   */
  @NonNull
  public String getID ()
  {
    return Long.toString (m_nID);
  }

  /**
   * @return The reporting period. Never <code>null</code>.
   */
  @NonNull
  public YearMonth getPeriod ()
  {
    return m_aPeriod;
  }

  /**
   * @return TSR or EUSR. Never <code>null</code>.
   */
  @NonNull
  public EPeppolReportType getReportType ()
  {
    return m_eReportType;
  }

  /**
   * @return 1 for the regular report, 2+ for replacements and retries.
   */
  public int getGeneration ()
  {
    return m_nGeneration;
  }

  /**
   * @return The identification of this run for the notification and lifecycle SPIs. Never
   *         <code>null</code>.
   */
  @NonNull
  public ReportRunInfo getAsRunInfo ()
  {
    return new ReportRunInfo (m_nID, m_eReportType.getID (), m_aPeriod, m_nGeneration);
  }

  /**
   * @return The current state. Never <code>null</code>.
   */
  @NonNull
  public ERunState getState ()
  {
    return m_eState;
  }

  /**
   * @return The ID of the sending profile, set when the run enters SUBMITTING. May be
   *         <code>null</code>.
   */
  @Nullable
  public String getSendingProfile ()
  {
    return m_sSendingProfile;
  }

  /**
   * @return Mode "create only": stop at CREATED until an operator releases the run.
   */
  public boolean isHold ()
  {
    return m_bHold;
  }

  /**
   * @return The number of items read for the report. May be <code>null</code>.
   */
  @Nullable
  public Integer getItemCount ()
  {
    return m_aItemCount;
  }

  /**
   * @return The highest receive time of the items included. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getItemsUntilDT ()
  {
    return m_aItemsUntilDT;
  }

  /**
   * @return The ID of the stored report in peppol-reporting-support. May be <code>null</code>.
   */
  @Nullable
  public String getReportID ()
  {
    return m_sReportID;
  }

  /**
   * @return The ID of the stored sending report in peppol-reporting-support. May be
   *         <code>null</code>.
   */
  @Nullable
  public String getSendingReportID ()
  {
    return m_sSendingReportID;
  }

  /**
   * @return The delivery status of the status query of the profile. May be <code>null</code>.
   */
  @Nullable
  public EReportDeliveryStatus getDeliveryStatus ()
  {
    return m_eDeliveryStatus;
  }

  /**
   * @return The own delivery status value of the AP. May be <code>null</code>.
   */
  @Nullable
  public String getDeliveryStatusRaw ()
  {
    return m_sDeliveryStatusRaw;
  }

  /**
   * @return The time of the last successful status query. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getDeliveryStatusDT ()
  {
    return m_aDeliveryStatusDT;
  }

  /**
   * @return The operator who confirmed or forced the hand-over of a replacement. May be
   *         <code>null</code>.
   */
  @Nullable
  public String getReleaseConfirmedBy ()
  {
    return m_sReleaseConfirmedBy;
  }

  /**
   * @return The message ID, created before the hand-over. May be <code>null</code>.
   */
  @Nullable
  public String getSbdhInstanceID ()
  {
    return m_sSbdhInstanceID;
  }

  /**
   * @return The instance holding the run. May be <code>null</code>.
   */
  @Nullable
  public String getLeaseOwner ()
  {
    return m_sLeaseOwner;
  }

  /**
   * @return The end of the lease. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getLeaseUntil ()
  {
    return m_aLeaseUntil;
  }

  /**
   * @return The number of failed attempts.
   */
  public int getAttemptCount ()
  {
    return m_nAttemptCount;
  }

  /**
   * @return The earliest time of the next attempt. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getNextAttemptDT ()
  {
    return m_aNextAttemptDT;
  }

  /**
   * @return The error of the last failed attempt. May be <code>null</code>.
   */
  @Nullable
  public String getLastError ()
  {
    return m_sLastError;
  }

  /**
   * @return The creation time. Never <code>null</code>.
   */
  @NonNull
  public OffsetDateTime getCreatedDT ()
  {
    return m_aCreatedDT;
  }

  /**
   * @return The time the run was handed over. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getSubmittedDT ()
  {
    return m_aSubmittedDT;
  }

  /**
   * @return The time the run reached a final state. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getCompletedDT ()
  {
    return m_aCompletedDT;
  }

  /**
   * @return "scheduler" or the ID of the UI user. Never <code>null</code>.
   */
  @NonNull
  public String getCreatedBy ()
  {
    return m_sCreatedBy;
  }

  /**
   * @return The finding of the completeness check before the build (ADR 0011): the silent sources,
   *         or why the build is blocked. May be <code>null</code>.
   */
  @Nullable
  public String getCompletenessWarning ()
  {
    return m_sCompletenessWarning;
  }

  /**
   * @return The operator who let the run be built although the completeness check blocks it. May
   *         be <code>null</code>.
   */
  @Nullable
  public String getCompletenessOverrideBy ()
  {
    return m_sCompletenessOverrideBy;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("ID", m_nID)
                                       .append ("Period", m_aPeriod)
                                       .append ("ReportType", m_eReportType)
                                       .append ("Generation", m_nGeneration)
                                       .append ("State", m_eState)
                                       .append ("SendingProfile", m_sSendingProfile)
                                       .append ("Hold", m_bHold)
                                       .append ("ItemCount", m_aItemCount)
                                       .append ("ItemsUntilDT", m_aItemsUntilDT)
                                       .append ("ReportID", m_sReportID)
                                       .append ("SendingReportID", m_sSendingReportID)
                                       .append ("DeliveryStatus", m_eDeliveryStatus)
                                       .append ("DeliveryStatusRaw", m_sDeliveryStatusRaw)
                                       .append ("DeliveryStatusDT", m_aDeliveryStatusDT)
                                       .append ("ReleaseConfirmedBy", m_sReleaseConfirmedBy)
                                       .append ("SbdhInstanceID", m_sSbdhInstanceID)
                                       .append ("LeaseOwner", m_sLeaseOwner)
                                       .append ("LeaseUntil", m_aLeaseUntil)
                                       .append ("AttemptCount", m_nAttemptCount)
                                       .append ("NextAttemptDT", m_aNextAttemptDT)
                                       .append ("LastError", m_sLastError)
                                       .append ("CreatedDT", m_aCreatedDT)
                                       .append ("SubmittedDT", m_aSubmittedDT)
                                       .append ("CompletedDT", m_aCompletedDT)
                                       .append ("CreatedBy", m_sCreatedBy)
                                       .append ("CompletenessWarning", m_sCompletenessWarning)
                                       .append ("CompletenessOverrideBy", m_sCompletenessOverrideBy)
                                       .getToString ();
  }

  /**
   * @return A new empty builder. Never <code>null</code>.
   */
  @NonNull
  public static Builder builder ()
  {
    return new Builder ();
  }

  /**
   * Builder for {@link CollectorRun}.
   *
   * @author Philip Helger
   */
  public static final class Builder implements IBuilder <CollectorRun>
  {
    private long m_nID = 0;
    private YearMonth m_aPeriod;
    private EPeppolReportType m_eReportType;
    private int m_nGeneration = 0;
    private ERunState m_eState;
    private String m_sSendingProfile;
    private boolean m_bHold = false;
    private Integer m_aItemCount;
    private OffsetDateTime m_aItemsUntilDT;
    private String m_sReportID;
    private String m_sSendingReportID;
    private EReportDeliveryStatus m_eDeliveryStatus;
    private String m_sDeliveryStatusRaw;
    private OffsetDateTime m_aDeliveryStatusDT;
    private String m_sReleaseConfirmedBy;
    private String m_sSbdhInstanceID;
    private String m_sLeaseOwner;
    private OffsetDateTime m_aLeaseUntil;
    private int m_nAttemptCount = 0;
    private OffsetDateTime m_aNextAttemptDT;
    private String m_sLastError;
    private OffsetDateTime m_aCreatedDT;
    private OffsetDateTime m_aSubmittedDT;
    private OffsetDateTime m_aCompletedDT;
    private String m_sCreatedBy;
    private String m_sCompletenessWarning;
    private String m_sCompletenessOverrideBy;

    Builder ()
    {}

    @NonNull
    public Builder id (final long nID)
    {
      m_nID = nID;
      return this;
    }

    @NonNull
    public Builder period (@Nullable final YearMonth aPeriod)
    {
      m_aPeriod = aPeriod;
      return this;
    }

    @NonNull
    public Builder reportType (@Nullable final EPeppolReportType eReportType)
    {
      m_eReportType = eReportType;
      return this;
    }

    @NonNull
    public Builder generation (final int nGeneration)
    {
      m_nGeneration = nGeneration;
      return this;
    }

    @NonNull
    public Builder state (@Nullable final ERunState eState)
    {
      m_eState = eState;
      return this;
    }

    @NonNull
    public Builder sendingProfile (@Nullable final String sSendingProfile)
    {
      m_sSendingProfile = sSendingProfile;
      return this;
    }

    @NonNull
    public Builder hold (final boolean bHold)
    {
      m_bHold = bHold;
      return this;
    }

    @NonNull
    public Builder itemCount (@Nullable final Integer aItemCount)
    {
      m_aItemCount = aItemCount;
      return this;
    }

    @NonNull
    public Builder itemsUntilDT (@Nullable final OffsetDateTime aItemsUntilDT)
    {
      m_aItemsUntilDT = aItemsUntilDT;
      return this;
    }

    @NonNull
    public Builder reportID (@Nullable final String sReportID)
    {
      m_sReportID = sReportID;
      return this;
    }

    @NonNull
    public Builder sendingReportID (@Nullable final String sSendingReportID)
    {
      m_sSendingReportID = sSendingReportID;
      return this;
    }

    @NonNull
    public Builder deliveryStatus (@Nullable final EReportDeliveryStatus eDeliveryStatus)
    {
      m_eDeliveryStatus = eDeliveryStatus;
      return this;
    }

    @NonNull
    public Builder deliveryStatusRaw (@Nullable final String sDeliveryStatusRaw)
    {
      m_sDeliveryStatusRaw = sDeliveryStatusRaw;
      return this;
    }

    @NonNull
    public Builder deliveryStatusDT (@Nullable final OffsetDateTime aDeliveryStatusDT)
    {
      m_aDeliveryStatusDT = aDeliveryStatusDT;
      return this;
    }

    @NonNull
    public Builder releaseConfirmedBy (@Nullable final String sReleaseConfirmedBy)
    {
      m_sReleaseConfirmedBy = sReleaseConfirmedBy;
      return this;
    }

    @NonNull
    public Builder sbdhInstanceID (@Nullable final String sSbdhInstanceID)
    {
      m_sSbdhInstanceID = sSbdhInstanceID;
      return this;
    }

    @NonNull
    public Builder leaseOwner (@Nullable final String sLeaseOwner)
    {
      m_sLeaseOwner = sLeaseOwner;
      return this;
    }

    @NonNull
    public Builder leaseUntil (@Nullable final OffsetDateTime aLeaseUntil)
    {
      m_aLeaseUntil = aLeaseUntil;
      return this;
    }

    @NonNull
    public Builder attemptCount (final int nAttemptCount)
    {
      m_nAttemptCount = nAttemptCount;
      return this;
    }

    @NonNull
    public Builder nextAttemptDT (@Nullable final OffsetDateTime aNextAttemptDT)
    {
      m_aNextAttemptDT = aNextAttemptDT;
      return this;
    }

    @NonNull
    public Builder lastError (@Nullable final String sLastError)
    {
      m_sLastError = sLastError;
      return this;
    }

    @NonNull
    public Builder createdDT (@Nullable final OffsetDateTime aCreatedDT)
    {
      m_aCreatedDT = aCreatedDT;
      return this;
    }

    @NonNull
    public Builder submittedDT (@Nullable final OffsetDateTime aSubmittedDT)
    {
      m_aSubmittedDT = aSubmittedDT;
      return this;
    }

    @NonNull
    public Builder completedDT (@Nullable final OffsetDateTime aCompletedDT)
    {
      m_aCompletedDT = aCompletedDT;
      return this;
    }

    @NonNull
    public Builder createdBy (@Nullable final String sCreatedBy)
    {
      m_sCreatedBy = sCreatedBy;
      return this;
    }

    @NonNull
    public Builder completenessWarning (@Nullable final String sCompletenessWarning)
    {
      m_sCompletenessWarning = sCompletenessWarning;
      return this;
    }

    @NonNull
    public Builder completenessOverrideBy (@Nullable final String sCompletenessOverrideBy)
    {
      m_sCompletenessOverrideBy = sCompletenessOverrideBy;
      return this;
    }

    @NonNull
    public CollectorRun build ()
    {
      return new CollectorRun (this);
    }
  }
}
