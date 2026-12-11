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

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.peppol.reportingcollector.api.notification.ICollectorNotificationHandlerSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;

/**
 * Demo implementation of {@link ICollectorNotificationHandlerSPI} that only logs. A real handler
 * would send a mail or a chat message - in its own thread, because the collector calls it
 * synchronously.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DemoLoggingNotificationHandlerSPI implements ICollectorNotificationHandlerSPI
{
  private static final Logger LOGGER = LoggerFactory.getLogger (DemoLoggingNotificationHandlerSPI.class);

  public DemoLoggingNotificationHandlerSPI ()
  {
    LOGGER.info ("[extension-demo] " + DemoLoggingNotificationHandlerSPI.class.getSimpleName () + " was loaded via SPI");
  }

  public void onRunInvalid (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    LOGGER.info ("[extension-demo] Run invalid: " + aRun);
  }

  public void onRunFailed (@NonNull final ReportRunInfo aRun, @NonNull final String sErrorDetails)
  {
    LOGGER.info ("[extension-demo] Run failed: " + aRun + " - " + sErrorDetails);
  }

  public void onHandOverFailing (@NonNull final ReportRunInfo aRun,
                                 final int nFailedAttempts,
                                 @NonNull final String sErrorDetails)
  {
    LOGGER.info ("[extension-demo] Hand-over failed " + nFailedAttempts + " times: " + aRun + " - " + sErrorDetails);
  }

  public void onRunSentLate (@NonNull final ReportRunInfo aRun, @NonNull final OffsetDateTime aDeadlineEnd)
  {
    LOGGER.info ("[extension-demo] Sent late: " + aRun);
  }

  public void onDeliveryFailed (@NonNull final ReportRunInfo aRun, @Nullable final String sRawStatus)
  {
    LOGGER.info ("[extension-demo] Delivery failed: " + aRun + " - " + sRawStatus);
  }

  public void onRunBuildBlocked (@NonNull final ReportRunInfo aRun, @NonNull final String sBlockReason)
  {
    LOGGER.info ("[extension-demo] Build blocked: " + aRun + " - " + sBlockReason);
  }

  public void onSourceSilent (@NonNull final String sSourceID, @Nullable final OffsetDateTime aLastSubmissionDT)
  {
    LOGGER.info ("[extension-demo] Source '" + sSourceID + "' is silent since " + aLastSubmissionDT);
  }

  public void onSourceChecklistNotConfirmed (@NonNull final String sSourceID, @NonNull final ReportRunInfo aRun)
  {
    LOGGER.info ("[extension-demo] Source '" + sSourceID + "' is not confirmed, report created for " + aRun);
  }

  public void onLateItems (@NonNull final ReportRunInfo aRun,
                           @NonNull final String sSourceID,
                           final int nLateItemCount,
                           @NonNull final OffsetDateTime aDeadlineEnd)
  {
    LOGGER.info ("[extension-demo] " + nLateItemCount + " late items of source '" + sSourceID + "' for " + aRun);
  }
}
