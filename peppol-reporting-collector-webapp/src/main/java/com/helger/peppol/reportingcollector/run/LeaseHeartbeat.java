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
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;

/**
 * Extends the lease of a run every third of the lease length while a step runs (ADR 0010), so that
 * a step that takes longer than the lease - e.g. a synchronous AS4 send in the AP - keeps its run.
 * If the lease cannot be extended, another instance took the run over; the heartbeat stops and the
 * step's result is not written, because every write of a step has the lease owner as condition.
 *
 * @author Philip Helger
 */
final class LeaseHeartbeat implements AutoCloseable
{
  private static final Logger LOGGER = LoggerFactory.getLogger (LeaseHeartbeat.class);

  private final IRunManager m_aRunMgr;
  private final long m_nRunID;
  private final String m_sLeaseOwner;
  private final Duration m_aLease;
  private final ScheduledFuture <?> m_aFuture;
  private volatile boolean m_bStopped = false;

  private LeaseHeartbeat (@NonNull final IRunManager aRunMgr,
                          @NonNull final ScheduledExecutorService aExecutor,
                          final long nRunID,
                          @NonNull @Nonempty final String sLeaseOwner,
                          @NonNull final Duration aLease)
  {
    m_aRunMgr = aRunMgr;
    m_nRunID = nRunID;
    m_sLeaseOwner = sLeaseOwner;
    m_aLease = aLease;
    final long nPeriodMillis = getHeartbeatPeriod (aLease).toMillis ();
    m_aFuture = aExecutor.scheduleAtFixedRate (this::_beat, nPeriodMillis, nPeriodMillis, TimeUnit.MILLISECONDS);
  }

  /**
   * @param aLease
   *        The lease length. May not be <code>null</code>.
   * @return The time between two extensions: a third of the lease, at least 1 millisecond. Never
   *         <code>null</code>.
   */
  @NonNull
  static Duration getHeartbeatPeriod (@NonNull final Duration aLease)
  {
    return Duration.ofMillis (Math.max (1, aLease.toMillis () / 3));
  }

  private void _beat ()
  {
    if (m_bStopped)
      return;
    try
    {
      if (m_aRunMgr.extendLease (m_nRunID, m_sLeaseOwner, m_aLease).isChanged ())
        return;

      // Stop beating; the step may just have written its result and released the lease
      m_bStopped = true;
      final CollectorRun aRun = m_aRunMgr.getRunOfID (m_nRunID);
      if (aRun != null && aRun.getLeaseOwner () != null)
        LOGGER.warn ("Run " +
                     m_nRunID +
                     ": the lease could not be extended - the instance '" +
                     aRun.getLeaseOwner () +
                     "' took the run over; the result of the running step is not written");
    }
    catch (final RuntimeException ex)
    {
      // Keep beating: an exception would end the periodic task
      LOGGER.warn ("Run " + m_nRunID + ": failed to extend the lease", ex);
    }
  }

  /**
   * Start the heartbeat of a claimed run.
   *
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aExecutor
   *        The executor running the heartbeats. May not be <code>null</code>.
   * @param nRunID
   *        The ID of the claimed run.
   * @param sLeaseOwner
   *        The lease owner. May neither be <code>null</code> nor empty.
   * @param aLease
   *        The lease length. Must be positive.
   * @return The heartbeat, to be closed when the step is done. Never <code>null</code>.
   */
  @NonNull
  static LeaseHeartbeat start (@NonNull final IRunManager aRunMgr,
                               @NonNull final ScheduledExecutorService aExecutor,
                               final long nRunID,
                               @NonNull @Nonempty final String sLeaseOwner,
                               @NonNull final Duration aLease)
  {
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notNull (aExecutor, "Executor");
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notNull (aLease, "Lease");
    ValueEnforcer.isTrue (aLease.isPositive (), "Lease must be positive");
    return new LeaseHeartbeat (aRunMgr, aExecutor, nRunID, sLeaseOwner, aLease);
  }

  public void close ()
  {
    m_bStopped = true;
    m_aFuture.cancel (false);
  }
}
