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

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.api.notification.ICollectorLifecycleEventSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;

/**
 * Calls every registered {@link ICollectorLifecycleEventSPI}. An exception of a handler is logged
 * and does not keep the other handlers from being called (ADR 0016).
 *
 * @author Philip Helger
 */
final class LifecycleEventDispatcher implements ICollectorLifecycleEventSPI
{
  private static final Logger LOGGER = LoggerFactory.getLogger (LifecycleEventDispatcher.class);

  private final List <ICollectorLifecycleEventSPI> m_aHandlers;

  LifecycleEventDispatcher (@NonNull final List <ICollectorLifecycleEventSPI> aHandlers)
  {
    ValueEnforcer.notNull (aHandlers, "Handlers");
    m_aHandlers = aHandlers;
  }

  private void _forEach (@NonNull final String sCallback, @NonNull final Consumer <ICollectorLifecycleEventSPI> aCall)
  {
    for (final ICollectorLifecycleEventSPI aHandler : m_aHandlers)
      try
      {
        aCall.accept (aHandler);
      }
      catch (final RuntimeException ex)
      {
        LOGGER.error ("The lifecycle event handler " + aHandler.getClass ().getName () + " failed in " + sCallback,
                      ex);
      }
  }

  public void onEnvelopeStored (@NonNull final String sSourceID,
                                final int nStoredCount,
                                final int nDuplicateCount,
                                final int nSkippedCount)
  {
    _forEach ("onEnvelopeStored", x -> x.onEnvelopeStored (sSourceID, nStoredCount, nDuplicateCount, nSkippedCount));
  }

  public void onRunCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sCreatedBy)
  {
    _forEach ("onRunCreated", x -> x.onRunCreated (aRun, sCreatedBy));
  }

  public void onReportCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sReportID, final int nItemCount)
  {
    _forEach ("onReportCreated", x -> x.onReportCreated (aRun, sReportID, nItemCount));
  }

  public void onRunHandedOver (@NonNull final ReportRunInfo aRun,
                               @NonNull final String sMessageID,
                               @NonNull final String sSendingProfileID)
  {
    _forEach ("onRunHandedOver", x -> x.onRunHandedOver (aRun, sMessageID, sSendingProfileID));
  }

  public void onDeliveryStatusChanged (@NonNull final ReportRunInfo aRun,
                                       @NonNull final EReportDeliveryStatus eStatus,
                                       @Nullable final String sRawStatus)
  {
    _forEach ("onDeliveryStatusChanged", x -> x.onDeliveryStatusChanged (aRun, eStatus, sRawStatus));
  }
}
