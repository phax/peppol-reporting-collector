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
package com.helger.peppol.reportingcollector.api.notification;

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.style.IsSPIInterface;

/**
 * SPI interface for being notified about everything that needs the attention of an operator - the
 * same findings that the dashboard shows and the log reports. A mail or chat notification is an
 * implementation of this interface.
 * <p>
 * Every callback is made once per event by the instance that recorded it, also when several
 * instances run. The collector calls the handlers after the change is stored; an exception of a
 * handler is logged and changes nothing. Handlers are called synchronously in the thread of the
 * worker or the ingest request, so a handler that needs time (e.g. to send a mail) should hand the
 * work over to its own thread.
 * <p>
 * The counterpart for the positive events is {@link ICollectorLifecycleEventSPI}.
 * <p>
 * Implementations are loaded via {@link java.util.ServiceLoader}. Multiple handlers may be
 * registered.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface ICollectorNotificationHandlerSPI
{
  /**
   * Called when the report of a run was created but is invalid. It is stored, never sent, and the
   * run is final; an operator has to fix the cause and create a new generation.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sErrorDetails
   *        The validation errors. Never <code>null</code>.
   */
  void onRunInvalid (@NonNull ReportRunInfo aRun, @NonNull String sErrorDetails);

  /**
   * Called when a run ended in state <code>FAILED</code>, e.g. because the deadline passed before
   * a replacement of a report that was handed over could be handed over.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sErrorDetails
   *        Why the run failed. Never <code>null</code>.
   */
  void onRunFailed (@NonNull ReportRunInfo aRun, @NonNull String sErrorDetails);

  /**
   * Called once when the number of failed attempts of a run that is being handed over reaches
   * <code>peppol.collector.sending.alert-after</code>. The collector keeps trying with back-off.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param nFailedAttempts
   *        The number of failed attempts so far. Always &gt; 0.
   * @param sErrorDetails
   *        The error of the last attempt. Never <code>null</code>.
   */
  void onHandOverFailing (@NonNull ReportRunInfo aRun, @Nonnegative int nFailedAttempts, @NonNull String sErrorDetails);

  /**
   * Called when a report was handed over after the deadline. OpenPeppol does not process it, but
   * the transmission is on record.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param aDeadlineEnd
   *        The end of the deadline of the period (exclusive, UTC). Never <code>null</code>.
   */
  void onRunSentLate (@NonNull ReportRunInfo aRun, @NonNull OffsetDateTime aDeadlineEnd);

  /**
   * Called when the status query of the sending profile reports that a report handed over could
   * not be delivered. The run stays handed over; an operator decides whether to create a new
   * generation.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sRawStatus
   *        The own status value of the receiver of the hand-over. May be <code>null</code>.
   */
  void onDeliveryFailed (@NonNull ReportRunInfo aRun, @Nullable String sRawStatus);

  /**
   * Called when the build of a report is blocked by the completeness check
   * (<code>peppol.collector.completeness.block</code>) on or after day 11 of the following month,
   * when OpenPeppol starts to remind about missing reports. Called again if the reason changes.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sBlockReason
   *        Why the build waits. Never <code>null</code>.
   */
  void onRunBuildBlocked (@NonNull ReportRunInfo aRun, @NonNull String sBlockReason);

  /**
   * Called once when an enabled source became silent: it did not submit for longer than
   * <code>peppol.collector.completeness.max-silence</code>, or it never submitted. Called again
   * only after the source submitted again and became silent once more.
   *
   * @param sSourceID
   *        The ID of the source. Never <code>null</code>.
   * @param aLastSubmissionDT
   *        The last submission of the source. <code>null</code> if it never submitted.
   */
  void onSourceSilent (@NonNull String sSourceID, @Nullable OffsetDateTime aLastSubmissionDT);

  /**
   * Called when a report was created while an enabled source has no confirmation that its own
   * report creation is switched off - OpenPeppol may receive two reports for the same Seat ID.
   *
   * @param sSourceID
   *        The ID of the source. Never <code>null</code>.
   * @param aRun
   *        The run whose report was created. Never <code>null</code>.
   */
  void onSourceChecklistNotConfirmed (@NonNull String sSourceID, @NonNull ReportRunInfo aRun);

  /**
   * Called when a source submitted items of a period whose report was already created, while a
   * replacement is still possible. The items are not added to the report; an operator may create
   * a replacement until the deadline.
   *
   * @param aRun
   *        The latest generation of the report type of the period. Never <code>null</code>.
   * @param sSourceID
   *        The ID of the source that submitted the items. Never <code>null</code>.
   * @param nLateItemCount
   *        The number of late items stored by this submission. Always &gt; 0.
   * @param aDeadlineEnd
   *        The end of the deadline of the period (exclusive, UTC). Never <code>null</code>.
   */
  void onLateItems (@NonNull ReportRunInfo aRun,
                    @NonNull String sSourceID,
                    @Nonnegative int nLateItemCount,
                    @NonNull OffsetDateTime aDeadlineEnd);
}
