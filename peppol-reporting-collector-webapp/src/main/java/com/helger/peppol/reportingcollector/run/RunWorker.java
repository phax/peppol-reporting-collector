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
import java.util.EnumSet;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * One pass of the worker loop (ADR 0010): claim a due run with a lease, do one step, write the new
 * state with the lease as condition. A failed step keeps the state and is retried with exponential
 * back-off. Every instance runs the same loop; there is no leader.
 * <p>
 * So far the only step is the report creation PLANNED &rarr; CREATED / INVALID (ADR 0008); the
 * hand-over follows with the sending profiles.
 *
 * @author Philip Helger
 */
public final class RunWorker
{
  /** The delay before the first retry of a failed step */
  public static final Duration RETRY_DELAY_FIRST = Duration.ofMinutes (1);
  /** The maximum delay between two retries */
  public static final Duration RETRY_DELAY_MAX = Duration.ofHours (1);
  /** The maximum number of runs processed in one pass */
  public static final int MAX_RUNS_PER_PASS = 100;

  private static final Logger LOGGER = LoggerFactory.getLogger (RunWorker.class);
  private static final Set <ERunState> DUE_STATES = EnumSet.of (ERunState.PLANNED);

  private final IRunManager m_aRunMgr;
  private final IReportCreator m_aReportCreator;
  private final String m_sInstanceID;
  private final Duration m_aLease;

  /**
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aReportCreator
   *        The report creation. May not be <code>null</code>.
   * @param sInstanceID
   *        The ID of this instance, the lease owner. May neither be <code>null</code> nor empty.
   * @param aLease
   *        The lease length. Must be positive.
   */
  public RunWorker (@NonNull final IRunManager aRunMgr,
                    @NonNull final IReportCreator aReportCreator,
                    @NonNull @Nonempty final String sInstanceID,
                    @NonNull final Duration aLease)
  {
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notNull (aReportCreator, "ReportCreator");
    ValueEnforcer.notEmpty (sInstanceID, "InstanceID");
    ValueEnforcer.notNull (aLease, "Lease");
    ValueEnforcer.isTrue (aLease.isPositive (), "Lease must be positive");
    m_aRunMgr = aRunMgr;
    m_aReportCreator = aReportCreator;
    m_sInstanceID = sInstanceID;
    m_aLease = aLease;
  }

  /**
   * @param nAttemptCount
   *        The number of failed attempts before this failure. Must be &ge; 0.
   * @return The delay until the next attempt: 1 minute, doubled with every failed attempt, at most
   *         1 hour. Never <code>null</code>.
   */
  @NonNull
  @VisibleForTesting
  static Duration getRetryDelay (final int nAttemptCount)
  {
    ValueEnforcer.isGE0 (nAttemptCount, "AttemptCount");
    // 2^6 minutes is more than the maximum already
    if (nAttemptCount >= 6)
      return RETRY_DELAY_MAX;
    final Duration ret = RETRY_DELAY_FIRST.multipliedBy (1L << nAttemptCount);
    return ret.compareTo (RETRY_DELAY_MAX) > 0 ? RETRY_DELAY_MAX : ret;
  }

  @NonNull
  private static String _getRunName (@NonNull final CollectorRun aRun)
  {
    return aRun.getReportType ().getID () + " " + aRun.getPeriod () + " generation " + aRun.getGeneration ();
  }

  private void _stepFailed (@NonNull final CollectorRun aRun, @NonNull final String sError)
  {
    final Duration aDelay = getRetryDelay (aRun.getAttemptCount ());
    LOGGER.warn ("Run " +
                 aRun.getRunID () +
                 " (" +
                 _getRunName (aRun) +
                 "): " +
                 sError +
                 " - next attempt in " +
                 aDelay);
    if (m_aRunMgr.setStepFailed (aRun.getRunID (), m_sInstanceID, sError, aDelay).isUnchanged ())
      LOGGER.warn ("Run " + aRun.getRunID () + ": the lease was lost - the failure is not recorded");
  }

  @NonNull
  private static String _getErrorText (@NonNull final String sMsg, @Nullable final String sDetails)
  {
    return sDetails == null ? sMsg : sMsg + "\n" + sDetails;
  }

  private void _createReport (@NonNull final CollectorRun aRun)
  {
    final ReportCreationResult aResult;
    try
    {
      aResult = m_aReportCreator.createReport (aRun.getPeriod (), aRun.getReportType ());
    }
    catch (final Exception ex)
    {
      LOGGER.error ("Run " + aRun.getRunID () + " (" + _getRunName (aRun) + "): failed to create the report", ex);
      _stepFailed (aRun,
                   "Failed to create the report: " +
                         (ex.getMessage () != null ? ex.getMessage () : ex.getClass ().getName ()));
      return;
    }

    final PeppolReportStoringResult aStoringResult = aResult.getStoringResult ();
    final ERunState eNewState;
    final String sError;
    switch (aStoringResult.getState ())
    {
      case VALID_STORED:
        eNewState = ERunState.CREATED;
        sError = null;
        break;
      case INVALID_STORED:
        eNewState = ERunState.INVALID;
        sError = _getErrorText ("The report is invalid and is never sent", aResult.getErrorText ());
        break;
      case SERIALISATION_FAILED:
        _stepFailed (aRun, _getErrorText ("The report could not be serialised", aResult.getErrorText ()));
        return;
      case STORAGE_FAILED:
        _stepFailed (aRun, _getErrorText ("The report could not be stored", aResult.getErrorText ()));
        return;
      default:
        _stepFailed (aRun, "Unsupported result of the report creation: " + aStoringResult.getState ());
        return;
    }

    if (m_aRunMgr.setReportStored (aRun.getRunID (),
                                   m_sInstanceID,
                                   eNewState,
                                   aStoringResult.getReportID (),
                                   aResult.getItemCount (),
                                   aResult.getItemsUntilDT (),
                                   sError).isChanged ())
    {
      if (eNewState == ERunState.INVALID)
        LOGGER.error ("Run " +
                      aRun.getRunID () +
                      " (" +
                      _getRunName (aRun) +
                      "): the report '" +
                      aStoringResult.getReportID () +
                      "' is invalid and is never sent - create a new generation after fixing the cause");
      else
        LOGGER.info ("Run " +
                     aRun.getRunID () +
                     " (" +
                     _getRunName (aRun) +
                     "): report '" +
                     aStoringResult.getReportID () +
                     "' created from " +
                     aResult.getItemCount () +
                     " items");
    }
    else
      LOGGER.warn ("Run " +
                   aRun.getRunID () +
                   ": the lease was lost - the stored report '" +
                   aStoringResult.getReportID () +
                   "' is not linked to the run; the instance holding the lease creates it again");
  }

  /**
   * Claim one due run and do its next step.
   *
   * @return <code>true</code> if a run was processed, <code>false</code> if no run was due.
   */
  public boolean processNextDueRun ()
  {
    final CollectorRun aRun = m_aRunMgr.claimNextDueRun (m_sInstanceID, m_aLease, DUE_STATES);
    if (aRun == null)
      return false;

    switch (aRun.getState ())
    {
      case PLANNED:
        _createReport (aRun);
        break;
      default:
        // Cannot happen with the states claimed
        LOGGER.error ("Run " + aRun.getRunID () + " was claimed in the unexpected state " + aRun.getState ());
        m_aRunMgr.releaseLease (aRun.getRunID (), m_sInstanceID);
        break;
    }
    return true;
  }

  /**
   * Process due runs until none is due any more, at most {@value #MAX_RUNS_PER_PASS}.
   *
   * @return The number of runs processed.
   */
  public int processAllDueRuns ()
  {
    int ret = 0;
    while (ret < MAX_RUNS_PER_PASS && processNextDueRun ())
      ret++;
    return ret;
  }
}
