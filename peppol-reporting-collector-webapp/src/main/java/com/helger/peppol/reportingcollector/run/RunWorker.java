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

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.equals.EqualsHelper;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.notification.CollectorNotificationManager;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * One pass of the worker loop (ADR 0010): claim a due run with a lease, do one step, write the new
 * state with the lease as condition. A failed step keeps the state and is retried with exponential
 * back-off. Every instance runs the same loop; there is no leader.
 * <p>
 * The steps are the report creation PLANNED &rarr; CREATED / INVALID (ADR 0008) and the hand-over
 * CREATED &rarr; SUBMITTING &rarr; HANDED_OVER through the sending profile (ADR 0017). A replacement is
 * handed over only when the previous generation is final (ADR 0011). After the hand-over, the
 * delivery status is queried until it is final, if the profile supports it; the state does not
 * change any more.
 * <p>
 * Before a report is built, the completeness check records the silent sources and, if configured,
 * keeps the run waiting (ADR 0011). While a step runs, a heartbeat extends the lease, so that a step
 * longer than the lease keeps its run (ADR 0010).
 *
 * @author Philip Helger
 */
public final class RunWorker
{
  /** The delay before the first retry of a failed step */
  public static final Duration RETRY_DELAY_FIRST = Duration.ofMinutes (1);
  /** The maximum delay between two retries */
  public static final Duration RETRY_DELAY_MAX = Duration.ofHours (1);
  /** The maximum number of runs processed in one pass, and of status queries */
  public static final int MAX_RUNS_PER_PASS = 100;
  /** The delay until a replacement that waits for the previous generation is checked again */
  public static final Duration GATE_RECHECK_DELAY = Duration.ofMinutes (1);

  private static final Logger LOGGER = LoggerFactory.getLogger (RunWorker.class);
  private static final Set <ERunState> DUE_STATES = EnumSet.of (ERunState.PLANNED,
                                                                ERunState.CREATED,
                                                                ERunState.SUBMITTING);

  private final IRunManager m_aRunMgr;
  private final ISourceManager m_aSourceMgr;
  private final IReportCreator m_aReportCreator;
  private final IReportHandOver m_aHandOver;
  private final ScheduledExecutorService m_aHeartbeatExecutor;
  private final Clock m_aClock;
  private final RunWorkerSettings m_aSettings;
  private final String m_sInstanceID;
  private final Duration m_aLease;
  private final Duration m_aStatusInterval;

  /**
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aSourceMgr
   *        The source store, for the completeness check. May not be <code>null</code>.
   * @param aReportCreator
   *        The report creation. May not be <code>null</code>.
   * @param aHandOver
   *        The hand-over through the sending profile. May not be <code>null</code>.
   * @param aHeartbeatExecutor
   *        The executor that extends the leases while a step runs. May not be <code>null</code>.
   * @param aClock
   *        The clock. May not be <code>null</code>.
   * @param aSettings
   *        The settings. May not be <code>null</code>.
   */
  public RunWorker (@NonNull final IRunManager aRunMgr,
                    @NonNull final ISourceManager aSourceMgr,
                    @NonNull final IReportCreator aReportCreator,
                    @NonNull final IReportHandOver aHandOver,
                    @NonNull final ScheduledExecutorService aHeartbeatExecutor,
                    @NonNull final Clock aClock,
                    @NonNull final RunWorkerSettings aSettings)
  {
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notNull (aSourceMgr, "SourceMgr");
    ValueEnforcer.notNull (aReportCreator, "ReportCreator");
    ValueEnforcer.notNull (aHandOver, "HandOver");
    ValueEnforcer.notNull (aHeartbeatExecutor, "HeartbeatExecutor");
    ValueEnforcer.notNull (aClock, "Clock");
    ValueEnforcer.notNull (aSettings, "Settings");
    m_aRunMgr = aRunMgr;
    m_aSourceMgr = aSourceMgr;
    m_aReportCreator = aReportCreator;
    m_aHandOver = aHandOver;
    m_aHeartbeatExecutor = aHeartbeatExecutor;
    m_aClock = aClock;
    m_aSettings = aSettings;
    m_sInstanceID = aSettings.getInstanceID ();
    m_aLease = aSettings.getLease ();
    m_aStatusInterval = aSettings.getStatusInterval ();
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

  /**
   * @return <code>true</code> if the failure was recorded, <code>false</code> if the lease was lost.
   */
  private boolean _stepFailed (@NonNull final CollectorRun aRun, @NonNull final String sError)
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
    {
      LOGGER.warn ("Run " + aRun.getRunID () + ": the lease was lost - the failure is not recorded");
      return false;
    }
    return true;
  }

  @NonNull
  private static String _getErrorText (@NonNull final String sMsg, @Nullable final String sDetails)
  {
    return sDetails == null ? sMsg : sMsg + "\n" + sDetails;
  }

  private void _lostLease (@NonNull final CollectorRun aRun, @NonNull final String sWhat)
  {
    LOGGER.warn ("Run " + aRun.getRunID () + ": the lease was lost - " + sWhat);
  }

  /**
   * The completeness check before the build (ADR 0011): record the silent sources and, if
   * configured, keep the run in PLANNED until every enabled source submitted after the end of the
   * period.
   *
   * @return <code>true</code> if the report may be built now.
   */
  private boolean _checkCompleteness (@NonNull final CollectorRun aRun)
  {
    final ICommonsList <CollectorSource> aSources = m_aSourceMgr.getAllSources ();
    final OffsetDateTime aNow = OffsetDateTime.ofInstant (m_aClock.instant (), ZoneOffset.UTC);
    final String sBlockReason = CompletenessHelper.getBuildBlockReason (aRun,
                                                                        aSources,
                                                                        m_aSettings.isCompletenessBlock (),
                                                                        aNow);
    final String sSilenceWarning = CompletenessHelper.getSilenceWarning (aSources,
                                                                         aNow,
                                                                         m_aSettings.getCompletenessMaxSilence ());
    final String sWarning;
    if (sBlockReason == null)
      sWarning = sSilenceWarning;
    else
      sWarning = "The build waits: " + sBlockReason + (sSilenceWarning == null ? "" : "\n" + sSilenceWarning);

    // Only write and log a changed finding: a blocked run is checked every minute
    if (!EqualsHelper.equals (sWarning, aRun.getCompletenessWarning ()))
    {
      if (m_aRunMgr.setCompletenessWarning (aRun.getRunID (), m_sInstanceID, sWarning).isUnchanged ())
      {
        _lostLease (aRun, "the completeness check is not recorded");
        return false;
      }
      if (sWarning != null)
      {
        final String sMsg = "Run " + aRun.getRunID () + " (" + _getRunName (aRun) + "): " + sWarning;
        if (sBlockReason != null && CompletenessHelper.isBlockAnError (aRun, aNow))
        {
          LOGGER.error (sMsg);
          CollectorNotificationManager.getNotifier ().onRunBuildBlocked (aRun.getAsRunInfo (), sBlockReason);
        }
        else
          LOGGER.warn (sMsg);
      }
    }

    if (sBlockReason == null)
      return true;
    if (m_aRunMgr.postpone (aRun.getRunID (), m_sInstanceID, GATE_RECHECK_DELAY).isUnchanged ())
      _lostLease (aRun, "the wait is not recorded");
    return false;
  }

  /**
   * Every enabled source must have its own report creation switched off, otherwise OpenPeppol may
   * receive two reports. The dashboard shows it all the time; here it is logged and notified when
   * it matters, after a report was created.
   */
  private void _checkSourceChecklist (@NonNull final CollectorRun aRun)
  {
    for (final CollectorSource aSource : m_aSourceMgr.getAllSources ())
      if (aSource.isEnabled () && !aSource.isOwnReportingOffConfirmed ())
      {
        LOGGER.error ("Run " +
                      aRun.getRunID () +
                      " (" +
                      _getRunName (aRun) +
                      "): nobody confirmed that the own report creation of the source '" +
                      aSource.getSourceID () +
                      "' is switched off - OpenPeppol may receive two reports");
        CollectorNotificationManager.getNotifier ().onSourceChecklistNotConfirmed (aSource.getSourceID (),
                                                                                  aRun.getAsRunInfo ());
      }
  }

  private void _createReport (@NonNull final CollectorRun aRun)
  {
    if (!_checkCompleteness (aRun))
      return;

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
      {
        LOGGER.error ("Run " +
                      aRun.getRunID () +
                      " (" +
                      _getRunName (aRun) +
                      "): the report '" +
                      aStoringResult.getReportID () +
                      "' is invalid and is never sent - create a new generation after fixing the cause");
        CollectorNotificationManager.getNotifier ().onRunInvalid (aRun.getAsRunInfo (), sError);
      }
      else
      {
        LOGGER.info ("Run " +
                     aRun.getRunID () +
                     " (" +
                     _getRunName (aRun) +
                     "): report '" +
                     aStoringResult.getReportID () +
                     "' created from " +
                     aResult.getItemCount () +
                     " items");
        CollectorNotificationManager.getLifecycle ()
                                    .onReportCreated (aRun.getAsRunInfo (),
                                                      aStoringResult.getReportID (),
                                                      aResult.getItemCount ());
        _checkSourceChecklist (aRun);
      }
    }
    else
      LOGGER.warn ("Run " +
                   aRun.getRunID () +
                   ": the lease was lost - the stored report '" +
                   aStoringResult.getReportID () +
                   "' is not linked to the run; the instance holding the lease creates it again");
  }

  /**
   * @param aRun
   *        A run in state CREATED. May not be <code>null</code>.
   * @return <code>null</code> if the run may be handed over now, otherwise why it has to wait: an
   *         older generation of the same report type is not final yet, or the delivery status of
   *         the latest older generation handed over is not final (ADR 0011, ADR 0017).
   */
  @Nullable
  @VisibleForTesting
  String getHandOverWaitReason (@NonNull final CollectorRun aRun)
  {
    return RunPlanningHelper.getHandOverWaitReason (aRun,
                                                    m_aRunMgr.getAllRunsOfPeriod (aRun.getPeriod ()),
                                                    m_aHandOver.getProfileID (),
                                                    m_aHandOver.isStatusQuerySupported ());
  }

  private void _handOver (@NonNull final CollectorRun aRun, @NonNull final String sMessageID)
  {
    final ReportHandOverResult aResult = m_aHandOver.handOver (aRun, sMessageID);
    if (!aResult.isHandedOver ())
    {
      final String sError = "The report was not handed over: " + aResult.getErrorText ();
      if (_stepFailed (aRun, sError))
      {
        // Once, when the dashboard starts to show the alert: the first attempt starts in CREATED
        final int nAlertAfter = m_aSettings.getSendingAlertAfter ();
        final int nFailedAttempts = aRun.getAttemptCount () + 1;
        if (nFailedAttempts >= nAlertAfter &&
            (aRun.getAttemptCount () < nAlertAfter || aRun.getState () == ERunState.CREATED))
          CollectorNotificationManager.getNotifier ().onHandOverFailing (aRun.getAsRunInfo (), nFailedAttempts, sError);
      }
      return;
    }

    final Duration aStatusQueryDelay = m_aHandOver.isStatusQuerySupported () ? m_aStatusInterval : null;
    if (m_aRunMgr.setHandedOver (aRun.getRunID (), m_sInstanceID, aResult.getSendingReportID (), aStatusQueryDelay)
                 .isChanged ())
    {
      LOGGER.info ("Run " +
                   aRun.getRunID () +
                   " (" +
                   _getRunName (aRun) +
                   "): handed over with message ID '" +
                   sMessageID +
                   "' via the sending profile '" +
                   m_aHandOver.getProfileID () +
                   "'");
      CollectorNotificationManager.getLifecycle ()
                                  .onRunHandedOver (aRun.getAsRunInfo (), sMessageID, m_aHandOver.getProfileID ());

      // ADR 0011: sent late, but the transmission is on record
      final OffsetDateTime aNow = OffsetDateTime.ofInstant (m_aClock.instant (), ZoneOffset.UTC);
      if (!RunPlanningHelper.isBeforeDeadline (aRun.getPeriod (), aNow))
      {
        LOGGER.warn ("Run " +
                     aRun.getRunID () +
                     " (" +
                     _getRunName (aRun) +
                     "): sent late - OpenPeppol does not process reports received after the end of day " +
                     RunPlanningHelper.DEADLINE_DAY_OF_MONTH +
                     " (UTC)");
        CollectorNotificationManager.getNotifier ()
                                    .onRunSentLate (aRun.getAsRunInfo (),
                                                    RunPlanningHelper.getDeadlineEnd (aRun.getPeriod ()));
      }
    }
    else
      _lostLease (aRun, "the report was handed over with message ID '" + sMessageID + "', but this is not recorded");
  }

  private void _startHandOver (@NonNull final CollectorRun aRun)
  {
    // A replacement of a report that was handed over is refused after the deadline (ADR 0011)
    final OffsetDateTime aNow = OffsetDateTime.ofInstant (m_aClock.instant (), ZoneOffset.UTC);
    if (!RunPlanningHelper.isBeforeDeadline (aRun.getPeriod (), aNow) &&
        RunPlanningHelper.isReplacementOfHandedOverReport (aRun, m_aRunMgr.getAllRunsOfPeriod (aRun.getPeriod ())))
    {
      final String sError = "The deadline passed: the replacement of a report that was handed over is not handed over any more, because OpenPeppol does not process reports received after the end of day " +
                            RunPlanningHelper.DEADLINE_DAY_OF_MONTH +
                            " (UTC)";
      if (m_aRunMgr.setFailed (aRun.getRunID (), m_sInstanceID, sError).isChanged ())
      {
        LOGGER.error ("Run " + aRun.getRunID () + " (" + _getRunName (aRun) + "): " + sError);
        CollectorNotificationManager.getNotifier ().onRunFailed (aRun.getAsRunInfo (), sError);
      }
      else
        _lostLease (aRun, "the refusal is not recorded");
      return;
    }

    final String sWaitReason = getHandOverWaitReason (aRun);
    if (sWaitReason != null)
    {
      LOGGER.debug ("Run " + aRun.getRunID () + " (" + _getRunName (aRun) + ") waits: " + sWaitReason);
      if (m_aRunMgr.postpone (aRun.getRunID (), m_sInstanceID, GATE_RECHECK_DELAY).isUnchanged ())
        _lostLease (aRun, "the wait is not recorded");
      return;
    }

    // Stored before the first request, so that every later attempt uses the same message ID
    final String sMessageID = UUID.randomUUID ().toString ();
    if (m_aRunMgr.setSubmitting (aRun.getRunID (), m_sInstanceID, sMessageID, m_aHandOver.getProfileID ())
                 .isUnchanged ())
    {
      _lostLease (aRun, "the hand-over is not started");
      return;
    }
    _handOver (aRun, sMessageID);
  }

  private void _continueHandOver (@NonNull final CollectorRun aRun)
  {
    final String sMessageID = aRun.getSbdhInstanceID ();
    if (sMessageID == null)
    {
      // Cannot happen: the message ID is stored together with the state
      _stepFailed (aRun, "The run has no message ID");
      return;
    }
    if (!m_aHandOver.getProfileID ().equals (aRun.getSendingProfile ()))
    {
      LOGGER.warn ("Run " +
                   aRun.getRunID () +
                   " (" +
                   _getRunName (aRun) +
                   ") was started with the sending profile '" +
                   aRun.getSendingProfile () +
                   "' - continuing with the configured profile '" +
                   m_aHandOver.getProfileID () +
                   "' and the same message ID");
      if (m_aRunMgr.setSubmitting (aRun.getRunID (), m_sInstanceID, sMessageID, m_aHandOver.getProfileID ())
                   .isUnchanged ())
      {
        _lostLease (aRun, "the hand-over is not continued");
        return;
      }
    }
    _handOver (aRun, sMessageID);
  }

  @NonNull
  private LeaseHeartbeat _startHeartbeat (@NonNull final CollectorRun aRun)
  {
    return LeaseHeartbeat.start (m_aRunMgr, m_aHeartbeatExecutor, aRun.getRunID (), m_sInstanceID, m_aLease);
  }

  private void _processClaimedRun (@NonNull final CollectorRun aRun)
  {
    switch (aRun.getState ())
    {
      case PLANNED:
        _createReport (aRun);
        break;
      case CREATED:
        _startHandOver (aRun);
        break;
      case SUBMITTING:
        _continueHandOver (aRun);
        break;
      default:
        // Cannot happen with the states claimed
        LOGGER.error ("Run " + aRun.getRunID () + " was claimed in the unexpected state " + aRun.getState ());
        m_aRunMgr.releaseLease (aRun.getRunID (), m_sInstanceID);
        break;
    }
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

    try (final LeaseHeartbeat aHeartbeat = _startHeartbeat (aRun))
    {
      _processClaimedRun (aRun);
    }
    return true;
  }

  private void _queryDeliveryStatus (@NonNull final CollectorRun aRun)
  {
    final String sMessageID = aRun.getSbdhInstanceID ();
    if (sMessageID == null ||
        !m_aHandOver.isStatusQuerySupported () ||
        !m_aHandOver.getProfileID ().equals (aRun.getSendingProfile ()))
    {
      LOGGER.info ("Run " +
                   aRun.getRunID () +
                   " (" +
                   _getRunName (aRun) +
                   "): the delivery status cannot be queried with the sending profile '" +
                   m_aHandOver.getProfileID () +
                   "' - no further queries");
      if (m_aRunMgr.postpone (aRun.getRunID (), m_sInstanceID, null).isUnchanged ())
        _lostLease (aRun, "the end of the queries is not recorded");
      return;
    }

    // Only the latest generation handed over matters
    final boolean bSuperseded = m_aRunMgr.getAllRunsOfPeriod (aRun.getPeriod ())
                                         .containsAny (x -> x.getReportType () == aRun.getReportType () &&
                                                            x.getGeneration () > aRun.getGeneration () &&
                                                            x.getState () == ERunState.HANDED_OVER);
    if (bSuperseded)
    {
      LOGGER.info ("Run " +
                   aRun.getRunID () +
                   " (" +
                   _getRunName (aRun) +
                   "): a newer generation was handed over - no further status queries");
      if (m_aRunMgr.postpone (aRun.getRunID (), m_sInstanceID, null).isUnchanged ())
        _lostLease (aRun, "the end of the queries is not recorded");
      return;
    }

    final ReportDeliveryStatus aStatus = m_aHandOver.queryDeliveryStatus (sMessageID);
    if (aStatus == null)
    {
      // The previous status is kept
      if (m_aRunMgr.postpone (aRun.getRunID (), m_sInstanceID, m_aStatusInterval).isUnchanged ())
        _lostLease (aRun, "the failed query is not recorded");
      return;
    }

    final boolean bFinal = aStatus.getStatus ().isFinal ();
    if (m_aRunMgr.setDeliveryStatus (aRun.getRunID (),
                                     m_sInstanceID,
                                     aStatus.getStatus (),
                                     aStatus.getRawValue (),
                                     bFinal ? null : m_aStatusInterval)
                 .isChanged ())
    {
      if (aStatus.getStatus () != aRun.getDeliveryStatus ())
      {
        CollectorNotificationManager.getLifecycle ()
                                    .onDeliveryStatusChanged (aRun.getAsRunInfo (),
                                                              aStatus.getStatus (),
                                                              aStatus.getRawValue ());
        final String sMsg = "Run " +
                            aRun.getRunID () +
                            " (" +
                            _getRunName (aRun) +
                            "): delivery status " +
                            aStatus.getStatus ().getID () +
                            (aStatus.getRawValue () != null ? " ('" + aStatus.getRawValue () + "')" : "");
        if (aStatus.getStatus () == EReportDeliveryStatus.FAILED)
        {
          LOGGER.error (sMsg + " - the report was not delivered; decide whether to create a new generation");
          CollectorNotificationManager.getNotifier ().onDeliveryFailed (aRun.getAsRunInfo (), aStatus.getRawValue ());
        }
        else
          LOGGER.info (sMsg);
      }
    }
    else
      _lostLease (aRun, "the delivery status is not recorded");
  }

  /**
   * Claim one run whose delivery status query is due and query it.
   *
   * @return <code>true</code> if a run was processed, <code>false</code> if no query was due.
   */
  public boolean processNextStatusQuery ()
  {
    final CollectorRun aRun = m_aRunMgr.claimNextStatusQuery (m_sInstanceID, m_aLease, m_aSettings.getStatusMaxAge ());
    if (aRun == null)
      return false;

    try (final LeaseHeartbeat aHeartbeat = _startHeartbeat (aRun))
    {
      _queryDeliveryStatus (aRun);
    }
    return true;
  }

  /**
   * Process due runs until none is due any more, then the due delivery status queries, at most
   * {@value #MAX_RUNS_PER_PASS} of each.
   *
   * @return The number of runs processed.
   */
  public int processAllDueRuns ()
  {
    int nSteps = 0;
    while (nSteps < MAX_RUNS_PER_PASS && processNextDueRun ())
      nSteps++;
    int nQueries = 0;
    while (nQueries < MAX_RUNS_PER_PASS && processNextStatusQuery ())
      nQueries++;
    return nSteps + nQueries;
  }
}
