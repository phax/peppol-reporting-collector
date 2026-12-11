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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.wrapper.Wrapper;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportSendingResult;
import com.helger.peppol.reportingcollector.api.sending.ReportToSend;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.sending.ReportSendingParties;
import com.helger.peppol.reportingsupport.IPeppolReportSenderCallback;
import com.helger.peppol.reportingsupport.IPeppolReportStorage;
import com.helger.peppol.reportingsupport.IPeppolReportStorageReader;
import com.helger.peppol.reportingsupport.PeppolReportSendingResult;
import com.helger.peppol.reportingsupport.PeppolReportingSupport;
import com.helger.peppol.reportingsupport.domain.PeppolReportData;

/**
 * Hands a stored report over with <code>PeppolReportingSupport.sendPeppolReport</code>, which stores
 * the sending report (ADR 0008). The callback adapter builds the {@link ReportToSend} and calls the
 * sending profile (ADR 0017).
 *
 * @author Philip Helger
 */
public final class ReportHandOver implements IReportHandOver
{
  private static final Logger LOGGER = LoggerFactory.getLogger (ReportHandOver.class);

  private final IPeppolReportStorage m_aStorage;
  private final IPeppolReportStorageReader m_aStorageReader;
  private final String m_sProfileID;
  private final IReportSendingProfile m_aProfile;
  private final ReportSendingParties m_aParties;

  /**
   * @param aStorage
   *        The report storage, for the sending report. May not be <code>null</code>.
   * @param aStorageReader
   *        The reader of the same storage, for the report. May not be <code>null</code>.
   * @param sProfileID
   *        The ID of the sending profile. May neither be <code>null</code> nor empty.
   * @param aProfile
   *        The initialised sending profile. May not be <code>null</code>.
   * @param aParties
   *        Sender, receiver and C1 country code. May not be <code>null</code>.
   */
  public ReportHandOver (@NonNull final IPeppolReportStorage aStorage,
                         @NonNull final IPeppolReportStorageReader aStorageReader,
                         @NonNull @Nonempty final String sProfileID,
                         @NonNull final IReportSendingProfile aProfile,
                         @NonNull final ReportSendingParties aParties)
  {
    ValueEnforcer.notNull (aStorage, "Storage");
    ValueEnforcer.notNull (aStorageReader, "StorageReader");
    ValueEnforcer.notEmpty (sProfileID, "ProfileID");
    ValueEnforcer.notNull (aProfile, "Profile");
    ValueEnforcer.notNull (aParties, "Parties");
    m_aStorage = aStorage;
    m_aStorageReader = aStorageReader;
    m_sProfileID = sProfileID;
    m_aProfile = aProfile;
    m_aParties = aParties;
  }

  @NonNull
  @Nonempty
  public String getProfileID ()
  {
    return m_sProfileID;
  }

  public boolean isStatusQuerySupported ()
  {
    return m_aProfile.isStatusQuerySupported ();
  }

  @NonNull
  public ReportHandOverResult handOver (@NonNull final CollectorRun aRun, @NonNull @Nonempty final String sMessageID)
  {
    ValueEnforcer.notNull (aRun, "Run");
    ValueEnforcer.notEmpty (sMessageID, "MessageID");

    final PeppolReportData aReport;
    try
    {
      aReport = m_aStorageReader.getPeppolReport (aRun.getReportID ());
    }
    catch (final RuntimeException ex)
    {
      LOGGER.error ("Failed to read the report '" + aRun.getReportID () + "'", ex);
      return ReportHandOverResult.notHandedOver ("The report '" +
                                                 aRun.getReportID () +
                                                 "' could not be read from the storage: " +
                                                 ex.getMessage ());
    }
    if (aReport == null)
      return ReportHandOverResult.notHandedOver ("The report '" + aRun.getReportID () + "' could not be read from the storage");

    // The outcome of the profile, as the result of sendPeppolReport has no details of a failure
    final Wrapper <String> aErrorText = new Wrapper <> ();
    final IPeppolReportSenderCallback aCallback = (aDocTypeID, aProcessID, sMessagePayload) -> {
      final ReportToSend aToSend = ReportToSend.builder ()
                                               .messageID (sMessageID)
                                               .reportTypeID (aRun.getReportType ().getID ())
                                               .period (aRun.getPeriod ())
                                               .generation (aRun.getGeneration ())
                                               .senderID (m_aParties.getSenderID ())
                                               .receiverID (m_aParties.getReceiverID ())
                                               .docTypeID (aDocTypeID)
                                               .processID (aProcessID)
                                               .c1CountryCode (m_aParties.getC1CountryCode ())
                                               .reportXML (sMessagePayload)
                                               .build ();
      final ReportSendingResult aResult;
      try
      {
        aResult = m_aProfile.sendReport (aToSend);
      }
      catch (final RuntimeException ex)
      {
        aErrorText.set ("The sending profile '" +
                        m_sProfileID +
                        "' failed: " +
                        (ex.getMessage () != null ? ex.getMessage () : ex.getClass ().getName ()));
        throw ex;
      }
      if (!aResult.isHandedOver ())
      {
        aErrorText.set (aResult.getErrorText ());
        // Makes sendPeppolReport return SENDING_FAILED without storing a sending report
        throw new IllegalStateException (aResult.getErrorText ());
      }
      return aResult.getSendingReport ();
    };

    final PeppolReportingSupport aPRS = new PeppolReportingSupport (m_aStorage);
    final ErrorCollectingLogHandler aLogHandler = new ErrorCollectingLogHandler (LOGGER);
    aPRS.setLogHandler (aLogHandler);
    final PeppolReportSendingResult aSendingResult = aPRS.sendPeppolReport (aRun.getPeriod (),
                                                                            aRun.getReportType (),
                                                                            aReport.getReportXMLString (),
                                                                            aCallback);
    return switch (aSendingResult.getState ())
    {
      case SENT_STORED -> ReportHandOverResult.handedOver (aSendingResult.getSendingReportID ());
      case SENT_STORAGE_FAILED ->
      {
        LOGGER.error ("The report '" +
                      aRun.getReportID () +
                      "' was handed over, but its sending report could not be stored");
        yield ReportHandOverResult.handedOver (null);
      }
      case SENDING_FAILED -> ReportHandOverResult.notHandedOver (aErrorText.isSet () ? aErrorText.get ()
                                                                                     : aLogHandler.getErrorCount () > 0 ? aLogHandler.getErrorText ()
                                                                                                                         : "The report was not handed over");
    };
  }

  @Nullable
  public ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty final String sMessageID)
  {
    ValueEnforcer.notEmpty (sMessageID, "MessageID");
    try
    {
      return m_aProfile.queryDeliveryStatus (sMessageID);
    }
    catch (final RuntimeException ex)
    {
      LOGGER.error ("The sending profile '" + m_sProfileID + "' failed to query the status of '" + sMessageID + "'", ex);
      return null;
    }
  }
}
