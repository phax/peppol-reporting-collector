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
package com.helger.peppol.reportingcollector.servlet;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.GuardedBy;
import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.concurrent.BasicThreadFactory;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.photon.audit.AuditHelper;
import com.helger.photon.security.mgr.PhotonSecurityManager;

/**
 * Evaluates the readiness of the application. The application is ready if
 * <ul>
 * <li>the database is reachable (its migrations ran when the application started, otherwise the start
 * failed),</li>
 * <li>the sending profile is initialised, and</li>
 * <li>the user data and the audit data of ph-oton are usable.</li>
 * </ul>
 * The sending Access Point is deliberately not part of it: the collector keeps accepting items while
 * the AP is down, and a failed hand-over is retried and shown on the dashboard. The checks are cheap
 * (one <code>SELECT 1</code>, no network access to the AP) and run in a separate thread with a time
 * limit, so that a readiness request never blocks an HTTP thread indefinitely. At most one check runs
 * at a time, on one thread, and its result is reused for {@link #RESULT_REUSE}: a flood of requests
 * neither creates threads nor uses more than one database connection.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class AppReadiness
{
  /** How long the result of a check is reused for further requests */
  public static final Duration RESULT_REUSE = Duration.ofSeconds (1);

  private static final Logger LOGGER = LoggerFactory.getLogger (AppReadiness.class);

  /** One thread: a check that is stuck (e.g. in a database call) is not started a second time */
  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor (BasicThreadFactory.builder ()
                                                                                                       .namingPattern ("peppol-reporting-collector-ready-%d")
                                                                                                       .daemon (true)
                                                                                                       .build ());
  private static final Lock LOCK = new ReentrantLock ();
  @GuardedBy ("LOCK")
  private static Future <Boolean> s_aRunningCheck;
  @GuardedBy ("LOCK")
  private static boolean s_bHasLastResult = false;
  @GuardedBy ("LOCK")
  private static boolean s_bLastResult;
  @GuardedBy ("LOCK")
  private static long s_nLastResultNanos;

  private AppReadiness ()
  {}

  /**
   * Run the checks in the calling thread.
   *
   * @return <code>true</code> if all checks succeed. Never throws.
   */
  @VisibleForTesting
  static boolean areAllChecksSuccessful ()
  {
    try
    {
      // Database
      if (!CollectorDBManager.isDatabaseReachable ())
        return false;

      // Sending profile
      if (CollectorSendingManager.getProfile () == null)
        return false;

      // ph-oton user data
      if (PhotonSecurityManager.getUserMgr ().getActiveUserCount () <= 0)
        return false;

      // ph-oton audit data
      if (AuditHelper.getAuditor () == null || PhotonSecurityManager.getAuditMgr ().getLastAuditItems (1) == null)
        return false;

      return true;
    }
    catch (final RuntimeException ex)
    {
      // E.g. the global scope is not yet available or already gone
      LOGGER.warn ("The readiness check failed with an exception: " + ex.getMessage ());
      return false;
    }
  }

  /**
   * Wait for the result of a check, but never longer than the provided timeout.
   *
   * @param aFuture
   *        The running check. May not be <code>null</code>.
   * @param aTimeout
   *        The maximum duration. May not be <code>null</code>.
   * @return <code>true</code> only if the check reported <code>true</code> in time.
   */
  @VisibleForTesting
  static boolean waitForResult (@NonNull final Future <Boolean> aFuture, @NonNull final Duration aTimeout)
  {
    try
    {
      return aFuture.get (aTimeout.toMillis (), TimeUnit.MILLISECONDS).booleanValue ();
    }
    catch (final TimeoutException ex)
    {
      // Not cancelled: other requests may wait for the same check
      LOGGER.warn ("The readiness check did not finish within " +
                   aTimeout +
                   " - the application is considered to be not ready");
      return false;
    }
    catch (final InterruptedException ex)
    {
      Thread.currentThread ().interrupt ();
      return false;
    }
    catch (final ExecutionException ex)
    {
      LOGGER.warn ("The readiness check failed with an exception: " + ex.getCause ());
      return false;
    }
  }

  /**
   * Run the provided check on the provided executor, but never take longer than the provided
   * timeout.
   *
   * @param aExecutor
   *        The executor to run the check. May not be <code>null</code>.
   * @param aCheck
   *        The check to run. May not be <code>null</code>.
   * @param aTimeout
   *        The maximum duration. May not be <code>null</code>.
   * @return <code>true</code> only if the check reported <code>true</code> in time.
   */
  @VisibleForTesting
  static boolean runWithTimeout (@NonNull final ExecutorService aExecutor,
                                 @NonNull final Callable <Boolean> aCheck,
                                 @NonNull final Duration aTimeout)
  {
    return waitForResult (aExecutor.submit (aCheck), aTimeout);
  }

  /**
   * @return <code>true</code> if the application is ready within the configured time limit.
   * @see CollectorConfig#getReadyTimeout()
   */
  public static boolean isReady ()
  {
    final Future <Boolean> aFuture;
    LOCK.lock ();
    try
    {
      if (s_bHasLastResult && System.nanoTime () - s_nLastResultNanos < RESULT_REUSE.toNanos ())
        return s_bLastResult;
      // Join a running check instead of starting another one
      if (s_aRunningCheck == null || s_aRunningCheck.isDone ())
        s_aRunningCheck = EXECUTOR.submit ( () -> Boolean.valueOf (areAllChecksSuccessful ()));
      aFuture = s_aRunningCheck;
    }
    finally
    {
      LOCK.unlock ();
    }

    final boolean bReady = waitForResult (aFuture, CollectorConfig.getReadyTimeout ());
    LOCK.lock ();
    try
    {
      s_bHasLastResult = true;
      s_bLastResult = bReady;
      s_nLastResultNanos = System.nanoTime ();
    }
    finally
    {
      LOCK.unlock ();
    }
    return bReady;
  }
}
