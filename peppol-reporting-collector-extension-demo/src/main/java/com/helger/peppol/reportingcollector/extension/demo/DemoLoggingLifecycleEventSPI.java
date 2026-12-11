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
package com.helger.peppol.reportingcollector.extension.demo;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.peppol.reportingcollector.api.notification.ICollectorLifecycleEventSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;

/**
 * Demo implementation of {@link ICollectorLifecycleEventSPI} that only logs.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DemoLoggingLifecycleEventSPI implements ICollectorLifecycleEventSPI
{
  private static final Logger LOGGER = LoggerFactory.getLogger (DemoLoggingLifecycleEventSPI.class);

  public DemoLoggingLifecycleEventSPI ()
  {
    LOGGER.info ("[extension-demo] " + DemoLoggingLifecycleEventSPI.class.getSimpleName () + " was loaded via SPI");
  }

  public void onEnvelopeStored (@NonNull final String sSourceID,
                                final int nStoredCount,
                                final int nDuplicateCount,
                                final int nSkippedCount)
  {
    LOGGER.info ("[extension-demo] Source '" +
                 sSourceID +
                 "': " +
                 nStoredCount +
                 " stored, " +
                 nDuplicateCount +
                 " duplicates, " +
                 nSkippedCount +
                 " skipped");
  }

  public void onRunCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sCreatedBy)
  {
    LOGGER.info ("[extension-demo] Run created by '" + sCreatedBy + "': " + aRun);
  }

  public void onReportCreated (@NonNull final ReportRunInfo aRun, @NonNull final String sReportID, final int nItemCount)
  {
    LOGGER.info ("[extension-demo] Report '" + sReportID + "' created from " + nItemCount + " items: " + aRun);
  }

  public void onRunHandedOver (@NonNull final ReportRunInfo aRun,
                               @NonNull final String sMessageID,
                               @NonNull final String sSendingProfileID)
  {
    LOGGER.info ("[extension-demo] Handed over via '" + sSendingProfileID + "' as '" + sMessageID + "': " + aRun);
  }

  public void onDeliveryStatusChanged (@NonNull final ReportRunInfo aRun,
                                       @NonNull final EReportDeliveryStatus eStatus,
                                       @Nullable final String sRawStatus)
  {
    LOGGER.info ("[extension-demo] Delivery status " + eStatus.getID () + ": " + aRun);
  }
}
