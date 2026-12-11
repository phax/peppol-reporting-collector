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
package com.helger.peppol.reportingcollector.notification;

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.CommonsCopyOnWriteArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.api.notification.ICollectorLifecycleEventSPI;
import com.helger.peppol.reportingcollector.api.notification.ICollectorNotificationHandlerSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;

/**
 * Records every callback as a short text, e.g. <code>onRunInvalid tsr10 2026-11 1</code>. Use
 * {@link #register()} and {@link #close()} in a try-with-resources block.
 *
 * @author Philip Helger
 */
public final class RecordingHandler implements
                                    ICollectorNotificationHandlerSPI,
                                    ICollectorLifecycleEventSPI,
                                    AutoCloseable
{
  private final ICommonsList <String> m_aEvents = new CommonsCopyOnWriteArrayList <> ();

  @NonNull
  public static RecordingHandler register ()
  {
    final RecordingHandler ret = new RecordingHandler ();
    CollectorNotificationManager.registerNotificationHandler (ret);
    CollectorNotificationManager.registerLifecycleHandler (ret);
    return ret;
  }

  public void close ()
  {
    CollectorNotificationManager.unregisterNotificationHandler (this);
    CollectorNotificationManager.unregisterLifecycleHandler (this);
  }

  @NonNull
  private static String _run (@NonNull final ReportRunInfo aRun)
  {
    return aRun.getReportTypeID () + " " + aRun.getPeriod () + " " + aRun.getGeneration ();
  }

  /**
   * @return A copy of the recorded events. Never <code>null</code>.
   */
  @NonNull
  public ICommonsList <String> getEvents ()
  {
    return m_aEvents.getClone ();
  }

  /**
   * @param sPrefix
   *        The start of the event text.
   * @return A copy of the recorded events starting with the prefix. Never <code>null</code>.
   */
  @NonNull
  public ICommonsList <String> getEvents (@NonNull final String sPrefix)
  {
    return m_aEvents.getAll (x -> x.startsWith (sPrefix));
  }

  public void onRunInvalid (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    m_aEvents.add ("onRunInvalid " + _run (aRun));
  }

  public void onRunFailed (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    m_aEvents.add ("onRunFailed " + _run (aRun));
  }

  public void onHandOverFailing (@NonNull final ReportRunInfo aRun,
                                 final int nFailedAttempts,
                                 @NonNull final String sErrorDetails)
  {
    m_aEvents.add ("onHandOverFailing " + _run (aRun) + " " + nFailedAttempts);
  }

  public void onRunSentLate (@NonNull final ReportRunInfo aRun, @NonNull final OffsetDateTime aDeadlineEnd)
  {
    m_aEvents.add ("onRunSentLate " + _run (aRun) + " " + aDeadlineEnd);
  }

  public void onDeliveryFailed (@NonNull final ReportRunInfo aRun, @Nullable final String sRawStatus)
  {
    m_aEvents.add ("onDeliveryFailed " + _run (aRun) + " " + sRawStatus);
  }

  public void onRunBuildBlocked (@NonNull final ReportRunInfo aRun, @NonNull final String sBlockReason)
  {
    m_aEvents.add ("onRunBuildBlocked " + _run (aRun));
  }

  public void onSourceSilent (@NonNull final String sSourceID, @Nullable final OffsetDateTime aLastSubmissionDT)
  {
    m_aEvents.add ("onSourceSilent " + sSourceID);
  }

  public void onSourceChecklistNotConfirmed (@NonNull final String sSourceID, @NonNull final ReportRunInfo aRun)
  {
    m_aEvents.add ("onSourceChecklistNotConfirmed " + sSourceID + " " + _run (aRun));
  }

  public void onLateItems (@NonNull final ReportRunInfo aRun,
                           @NonNull final String sSourceID,
                           final int nLateItemCount,
                           @NonNull final OffsetDateTime aDeadlineEnd)
  {
    m_aEvents.add ("onLateItems " + _run (aRun) + " " + sSourceID + " " + nLateItemCount);
  }

  public void onEnvelopeStored (@NonNull final String sSourceID,
                                final int nStoredCount,
                                final int nDuplicateCount,
                                final int nSkippedCount)
  {
    m_aEvents.add ("onEnvelopeStored " + sSourceID + " " + nStoredCount + " " + nDuplicateCount + " " + nSkippedCount);
  }

  public void onRunCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sCreatedBy)
  {
    m_aEvents.add ("onRunCreated " + _run (aRun) + " " + sCreatedBy);
  }

  public void onReportCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sReportID, final int nItemCount)
  {
    m_aEvents.add ("onReportCreated " + _run (aRun) + " " + sReportID + " " + nItemCount);
  }

  public void onRunHandedOver (@NonNull final ReportRunInfo aRun,
                               @NonNull final String sMessageID,
                               @NonNull final String sSendingProfileID)
  {
    m_aEvents.add ("onRunHandedOver " + _run (aRun) + " " + sSendingProfileID);
  }

  public void onDeliveryStatusChanged (@NonNull final ReportRunInfo aRun,
                                       @NonNull final EReportDeliveryStatus eStatus,
                                       @Nullable final String sRawStatus)
  {
    m_aEvents.add ("onDeliveryStatusChanged " + _run (aRun) + " " + eStatus.getID ());
  }
}
