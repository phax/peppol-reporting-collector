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

import java.time.Duration;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.builder.IBuilder;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.peppol.reportingcollector.config.CollectorConfig;

/**
 * The settings of the {@link RunWorker}. Use {@link #builder()} to create them; every value except
 * the instance ID has the default of the configuration.
 *
 * @author Philip Helger
 */
@Immutable
public final class RunWorkerSettings
{
  private final String m_sInstanceID;
  private final Duration m_aLease;
  private final Duration m_aStatusInterval;
  private final Duration m_aStatusMaxAge;
  private final Duration m_aCompletenessMaxSilence;
  private final boolean m_bCompletenessBlock;
  private final int m_nSendingAlertAfter;

  RunWorkerSettings (@NonNull final Builder aBuilder)
  {
    ValueEnforcer.notEmpty (aBuilder.m_sInstanceID, "InstanceID");
    ValueEnforcer.notNull (aBuilder.m_aLease, "Lease");
    ValueEnforcer.isTrue (aBuilder.m_aLease.isPositive (), "Lease must be positive");
    ValueEnforcer.notNull (aBuilder.m_aStatusInterval, "StatusInterval");
    ValueEnforcer.isTrue (aBuilder.m_aStatusInterval.isPositive (), "StatusInterval must be positive");
    ValueEnforcer.notNull (aBuilder.m_aStatusMaxAge, "StatusMaxAge");
    ValueEnforcer.isTrue (aBuilder.m_aStatusMaxAge.isPositive (), "StatusMaxAge must be positive");
    ValueEnforcer.notNull (aBuilder.m_aCompletenessMaxSilence, "CompletenessMaxSilence");
    ValueEnforcer.isTrue (aBuilder.m_aCompletenessMaxSilence.isPositive (), "CompletenessMaxSilence must be positive");
    m_sInstanceID = aBuilder.m_sInstanceID;
    m_aLease = aBuilder.m_aLease;
    m_aStatusInterval = aBuilder.m_aStatusInterval;
    m_aStatusMaxAge = aBuilder.m_aStatusMaxAge;
    m_aCompletenessMaxSilence = aBuilder.m_aCompletenessMaxSilence;
    ValueEnforcer.isGT0 (aBuilder.m_nSendingAlertAfter, "SendingAlertAfter");
    m_bCompletenessBlock = aBuilder.m_bCompletenessBlock;
    m_nSendingAlertAfter = aBuilder.m_nSendingAlertAfter;
  }

  /**
   * @return The ID of this instance, the lease owner. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getInstanceID ()
  {
    return m_sInstanceID;
  }

  /**
   * @return The lease length. Never <code>null</code>.
   */
  @NonNull
  public Duration getLease ()
  {
    return m_aLease;
  }

  /**
   * @return The time between two delivery status queries of a run. Never <code>null</code>.
   */
  @NonNull
  public Duration getStatusInterval ()
  {
    return m_aStatusInterval;
  }

  /**
   * @return How long after the hand-over the delivery status is queried at most. Never
   *         <code>null</code>.
   */
  @NonNull
  public Duration getStatusMaxAge ()
  {
    return m_aStatusMaxAge;
  }

  /**
   * @return The time after which an enabled source without submission is silent. Never
   *         <code>null</code>.
   */
  @NonNull
  public Duration getCompletenessMaxSilence ()
  {
    return m_aCompletenessMaxSilence;
  }

  /**
   * @return <code>true</code> if a report is only built when every enabled source submitted after
   *         the end of the period, or an operator overrides it.
   */
  public boolean isCompletenessBlock ()
  {
    return m_bCompletenessBlock;
  }

  /**
   * @return The number of failed hand-over attempts after which the notification handlers are
   *         told. Always &gt; 0.
   */
  public int getSendingAlertAfter ()
  {
    return m_nSendingAlertAfter;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("InstanceID", m_sInstanceID)
                                       .append ("Lease", m_aLease)
                                       .append ("StatusInterval", m_aStatusInterval)
                                       .append ("StatusMaxAge", m_aStatusMaxAge)
                                       .append ("CompletenessMaxSilence", m_aCompletenessMaxSilence)
                                       .append ("CompletenessBlock", m_bCompletenessBlock)
                                       .append ("SendingAlertAfter", m_nSendingAlertAfter)
                                       .getToString ();
  }

  /**
   * @return A new builder with the defaults of the configuration. Never <code>null</code>.
   */
  @NonNull
  public static Builder builder ()
  {
    return new Builder ();
  }

  /**
   * Builder for {@link RunWorkerSettings}.
   *
   * @author Philip Helger
   */
  @NotThreadSafe
  public static final class Builder implements IBuilder <RunWorkerSettings>
  {
    private String m_sInstanceID;
    private Duration m_aLease = CollectorConfig.DEFAULT_WORKER_LEASE;
    private Duration m_aStatusInterval = CollectorConfig.DEFAULT_SENDING_STATUS_INTERVAL;
    private Duration m_aStatusMaxAge = CollectorConfig.DEFAULT_SENDING_STATUS_MAX_AGE;
    private Duration m_aCompletenessMaxSilence = CollectorConfig.DEFAULT_COMPLETENESS_MAX_SILENCE;
    private boolean m_bCompletenessBlock = false;
    private int m_nSendingAlertAfter = CollectorConfig.DEFAULT_SENDING_ALERT_AFTER;

    Builder ()
    {}

    @NonNull
    public Builder instanceID (@Nullable final String s)
    {
      m_sInstanceID = s;
      return this;
    }

    @NonNull
    public Builder lease (@Nullable final Duration a)
    {
      m_aLease = a;
      return this;
    }

    @NonNull
    public Builder statusInterval (@Nullable final Duration a)
    {
      m_aStatusInterval = a;
      return this;
    }

    @NonNull
    public Builder statusMaxAge (@Nullable final Duration a)
    {
      m_aStatusMaxAge = a;
      return this;
    }

    @NonNull
    public Builder completenessMaxSilence (@Nullable final Duration a)
    {
      m_aCompletenessMaxSilence = a;
      return this;
    }

    @NonNull
    public Builder completenessBlock (final boolean b)
    {
      m_bCompletenessBlock = b;
      return this;
    }

    @NonNull
    public Builder sendingAlertAfter (final int n)
    {
      m_nSendingAlertAfter = n;
      return this;
    }

    @NonNull
    public RunWorkerSettings build ()
    {
      return new RunWorkerSettings (this);
    }
  }
}
