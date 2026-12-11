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

import com.helger.annotation.Nonempty;
import com.helger.base.state.ESuccess;
import com.helger.config.fallback.IConfigWithFallback;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportSendingResult;
import com.helger.peppol.reportingcollector.api.sending.ReportToSend;

/**
 * Demo sending profile: it only logs the report instead of sending it, and reports it as handed
 * over. It has no status query, so every replacement needs the confirmation of an operator. Never
 * use it on the production network - the reports would not reach OpenPeppol.
 *
 * @author Philip Helger
 */
public final class DemoLoggingSendingProfile implements IReportSendingProfile
{
  private static final Logger LOGGER = LoggerFactory.getLogger (DemoLoggingSendingProfile.class);

  private boolean m_bLogXML;

  @NonNull
  public ESuccess initFromConfiguration (@NonNull final IConfigWithFallback aConfig,
                                         @NonNull @Nonempty final String sKeyPrefix)
  {
    // An example of an own key: "peppol.collector.sending.demo-logging.log-xml"
    m_bLogXML = aConfig.getAsBoolean (sKeyPrefix + "log-xml", false);
    LOGGER.warn ("[extension-demo] The sending profile only logs the reports - they are NOT sent to OpenPeppol");
    return ESuccess.SUCCESS;
  }

  @NonNull
  public ReportSendingResult sendReport (@NonNull final ReportToSend aReport)
  {
    LOGGER.info ("[extension-demo] Would send " +
                 aReport.getReportTypeID () +
                 " " +
                 aReport.getPeriod () +
                 " generation " +
                 aReport.getGeneration () +
                 " with message ID '" +
                 aReport.getMessageID () +
                 "' from '" +
                 aReport.getSenderID ().getURIEncoded () +
                 "' to '" +
                 aReport.getReceiverID ().getURIEncoded () +
                 "' (C1 country " +
                 aReport.getC1CountryCode () +
                 ", " +
                 aReport.getReportXML ().length () +
                 " characters)");
    if (m_bLogXML)
      LOGGER.info ("[extension-demo] " + aReport.getReportXML ());
    return ReportSendingResult.handedOver ("Logged by the demo sending profile - not sent");
  }

  public boolean isStatusQuerySupported ()
  {
    return false;
  }

  @Nullable
  public ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty final String sMessageID)
  {
    throw new UnsupportedOperationException ("The demo sending profile has no status query");
  }
}
