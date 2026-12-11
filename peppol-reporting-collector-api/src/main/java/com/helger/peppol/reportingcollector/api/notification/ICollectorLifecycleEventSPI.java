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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.style.IsSPIInterface;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;

/**
 * SPI interface for being notified about the positive events of the collector: envelopes stored,
 * runs created, reports created and handed over, delivery status changes. Meant for observability
 * (counters, dashboards, audit trails).
 * <p>
 * This SPI is the counterpart of {@link ICollectorNotificationHandlerSPI}, which carries the
 * failures. Every callback is made once per event by the instance that recorded it, after the
 * change is stored; an exception of a handler is logged and changes nothing. Handlers are called
 * synchronously and should return quickly.
 * <p>
 * Implementations are loaded via {@link java.util.ServiceLoader}. Multiple handlers may be
 * registered.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface ICollectorLifecycleEventSPI
{
  /**
   * Called when a source submitted an envelope that was accepted and stored.
   *
   * @param sSourceID
   *        The ID of the source. Never <code>null</code>.
   * @param nStoredCount
   *        The number of new items stored. Always &ge; 0.
   * @param nDuplicateCount
   *        The number of items that were already stored. Always &ge; 0.
   * @param nSkippedCount
   *        The number of items skipped because their document type is not eligible for reporting.
   *        Always &ge; 0.
   */
  void onEnvelopeStored (@NonNull String sSourceID,
                         @Nonnegative int nStoredCount,
                         @Nonnegative int nDuplicateCount,
                         @Nonnegative int nSkippedCount);

  /**
   * Called when a run was created, by the monthly trigger or by an operator.
   *
   * @param aRun
   *        The new run. Never <code>null</code>.
   * @param sCreatedBy
   *        <code>scheduler</code> or the ID of the user. Never <code>null</code>.
   */
  void onRunCreated (@NonNull ReportRunInfo aRun, @NonNull String sCreatedBy);

  /**
   * Called when the valid report of a run was created and stored. An invalid report is reported
   * with {@link ICollectorNotificationHandlerSPI#onRunInvalid(ReportRunInfo, String)} instead.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sReportID
   *        The storage ID of the report. Never <code>null</code>.
   * @param nItemCount
   *        The number of items the report was created from. Always &ge; 0.
   */
  void onReportCreated (@NonNull ReportRunInfo aRun, @NonNull String sReportID, @Nonnegative int nItemCount);

  /**
   * Called when the report of a run was handed over to the sending profile.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param sMessageID
   *        The message ID used for the hand-over. Never <code>null</code>.
   * @param sSendingProfileID
   *        The ID of the sending profile. Never <code>null</code>.
   */
  void onRunHandedOver (@NonNull ReportRunInfo aRun, @NonNull String sMessageID, @NonNull String sSendingProfileID);

  /**
   * Called when the delivery status of a report handed over changed, as reported by the status
   * query of the sending profile.
   *
   * @param aRun
   *        The run. Never <code>null</code>.
   * @param eStatus
   *        The new status. Never <code>null</code>.
   * @param sRawStatus
   *        The own status value of the receiver of the hand-over. May be <code>null</code>.
   */
  void onDeliveryStatusChanged (@NonNull ReportRunInfo aRun,
                                @NonNull EReportDeliveryStatus eStatus,
                                @Nullable String sRawStatus);
}
