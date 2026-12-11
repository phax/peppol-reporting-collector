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
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.api.notification.ICollectorNotificationHandlerSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;

/**
 * Calls every registered {@link ICollectorNotificationHandlerSPI}. An exception of a handler is
 * logged and does not keep the other handlers from being called (ADR 0016).
 *
 * @author Philip Helger
 */
final class NotificationHandlerDispatcher implements ICollectorNotificationHandlerSPI
{
  private static final Logger LOGGER = LoggerFactory.getLogger (NotificationHandlerDispatcher.class);

  private final List <ICollectorNotificationHandlerSPI> m_aHandlers;

  NotificationHandlerDispatcher (@NonNull final List <ICollectorNotificationHandlerSPI> aHandlers)
  {
    ValueEnforcer.notNull (aHandlers, "Handlers");
    m_aHandlers = aHandlers;
  }

  private void _forEach (@NonNull final String sCallback,
                         @NonNull final Consumer <ICollectorNotificationHandlerSPI> aCall)
  {
    for (final ICollectorNotificationHandlerSPI aHandler : m_aHandlers)
      try
      {
        aCall.accept (aHandler);
      }
      catch (final RuntimeException ex)
      {
        LOGGER.error ("The notification handler " + aHandler.getClass ().getName () + " failed in " + sCallback, ex);
      }
  }

  public void onRunInvalid (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    _forEach ("onRunInvalid", x -> x.onRunInvalid (aRun, sErrorDetails));
  }

  public void onRunFailed (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    _forEach ("onRunFailed", x -> x.onRunFailed (aRun, sErrorDetails));
  }

  public void onHandOverFailing (@NonNull final ReportRunInfo aRun,
                                 final int nFailedAttempts,
                                 @NonNull final String sErrorDetails)
  {
    _forEach ("onHandOverFailing", x -> x.onHandOverFailing (aRun, nFailedAttempts, sErrorDetails));
  }

  public void onRunSentLate (@NonNull final ReportRunInfo aRun, @NonNull final OffsetDateTime aDeadlineEnd)
  {
    _forEach ("onRunSentLate", x -> x.onRunSentLate (aRun, aDeadlineEnd));
  }

  public void onDeliveryFailed (@NonNull final ReportRunInfo aRun, @Nullable final String sRawStatus)
  {
    _forEach ("onDeliveryFailed", x -> x.onDeliveryFailed (aRun, sRawStatus));
  }

  public void onRunBuildBlocked (@NonNull final ReportRunInfo aRun, @NonNull final String sBlockReason)
  {
    _forEach ("onRunBuildBlocked", x -> x.onRunBuildBlocked (aRun, sBlockReason));
  }

  public void onSourceSilent (@NonNull final String sSourceID, @Nullable final OffsetDateTime aLastSubmissionDT)
  {
    _forEach ("onSourceSilent", x -> x.onSourceSilent (sSourceID, aLastSubmissionDT));
  }

  public void onSourceChecklistNotConfirmed (@NonNull final String sSourceID, @NonNull final ReportRunInfo aRun)
  {
    _forEach ("onSourceChecklistNotConfirmed", x -> x.onSourceChecklistNotConfirmed (sSourceID, aRun));
  }

  public void onLateItems (@NonNull final ReportRunInfo aRun,
                           @NonNull final String sSourceID,
                           final int nLateItemCount,
                           @NonNull final OffsetDateTime aDeadlineEnd)
  {
    _forEach ("onLateItems", x -> x.onLateItems (aRun, sSourceID, nLateItemCount, aDeadlineEnd));
  }
}
