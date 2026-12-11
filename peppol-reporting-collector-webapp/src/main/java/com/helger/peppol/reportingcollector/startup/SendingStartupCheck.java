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
package com.helger.peppol.reportingcollector.startup;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.startup.ICollectorStartupCheckSPI;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.sending.ReportSendingParties;
import com.helger.peppol.reportingcollector.sending.SendingProfileProviders;

/**
 * Built-in startup check <code>sending</code>: sender, receiver and C1 country code of the reports
 * are valid, and the configured sending profile exists exactly once on the classpath (ADR 0016,
 * ADR 0017). The profile reads its own configuration when the application starts.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class SendingStartupCheck implements ICollectorStartupCheckSPI
{
  @NonNull
  @Nonempty
  public String getCheckName ()
  {
    return ReportSendingParties.CHECK_NAME;
  }

  public void performCheck (@NonNull final ErrorList aErrors)
  {
    ReportSendingParties.createFromConfig (aErrors);
    SendingProfileProviders.findProvider (SendingProfileProviders.getAllProviders (),
                                          CollectorConfig.getSendingProfileID (),
                                          ReportSendingParties.CHECK_NAME,
                                          aErrors);
  }
}
