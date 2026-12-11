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
package com.helger.peppol.reportingcollector.sending;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reporting.api.PeppolReportingHelper;
import com.helger.peppol.reportingcollector.api.startup.CollectorStartupCheckError;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppolid.IParticipantIdentifier;
import com.helger.peppolid.factory.PeppolIdentifierFactory;
import com.helger.peppolid.peppol.spis.SPIDHelper;

/**
 * Sender, receiver and C1 country code of the reports, as phoss AP sends its own reports (ADR
 * 0009): sender <code>0242:&lt;Seat ID without the 3-letter prefix&gt;</code>, receiver OpenPeppol
 * on the production network.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportSendingParties
{
  /** The name of the startup check that reports the findings of {@link #createFromConfig(ErrorList)} */
  public static final String CHECK_NAME = "sending";

  private final IParticipantIdentifier m_aSenderID;
  private final IParticipantIdentifier m_aReceiverID;
  private final String m_sC1CountryCode;

  public ReportSendingParties (@NonNull final IParticipantIdentifier aSenderID,
                               @NonNull final IParticipantIdentifier aReceiverID,
                               @NonNull @Nonempty final String sC1CountryCode)
  {
    ValueEnforcer.notNull (aSenderID, "SenderID");
    ValueEnforcer.notNull (aReceiverID, "ReceiverID");
    ValueEnforcer.notEmpty (sC1CountryCode, "C1CountryCode");
    m_aSenderID = aSenderID;
    m_aReceiverID = aReceiverID;
    m_sC1CountryCode = sC1CountryCode;
  }

  @NonNull
  public IParticipantIdentifier getSenderID ()
  {
    return m_aSenderID;
  }

  @NonNull
  public IParticipantIdentifier getReceiverID ()
  {
    return m_aReceiverID;
  }

  @NonNull
  @Nonempty
  public String getC1CountryCode ()
  {
    return m_sC1CountryCode;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("SenderID", m_aSenderID.getURIEncoded ())
                                       .append ("ReceiverID", m_aReceiverID.getURIEncoded ())
                                       .append ("C1CountryCode", m_sC1CountryCode)
                                       .getToString ();
  }

  /**
   * @param sSeatID
   *        The Seat ID, e.g. <code>POP000123</code>. May be <code>null</code>.
   * @return The participant ID of the service provider, e.g. <code>0242:000123</code>, or
   *         <code>null</code> if the Seat ID is invalid.
   */
  @Nullable
  public static IParticipantIdentifier getSenderIDFromSeatID (@Nullable final String sSeatID)
  {
    final String sMainID = SPIDHelper.getMainIDFromSeatID (sSeatID);
    if (sMainID == null)
      return null;
    return PeppolIdentifierFactory.INSTANCE.createParticipantIdentifierWithDefaultScheme (SPIDHelper.SPIS_PARTICIPANT_ID_SCHEME +
                                                                                          ":" +
                                                                                          sMainID);
  }

  /**
   * Determine the parties from the configuration.
   *
   * @param aErrors
   *        Receives a finding for every invalid value. May not be <code>null</code>.
   * @return The parties, or <code>null</code> if a value is invalid.
   */
  @Nullable
  public static ReportSendingParties createFromConfig (@NonNull final ErrorList aErrors)
  {
    ValueEnforcer.notNull (aErrors, "Errors");
    final int nErrorsBefore = aErrors.size ();

    final String sSeatID = CollectorConfig.getSeatID ();
    final IParticipantIdentifier aSenderID = getSenderIDFromSeatID (sSeatID);
    if (aSenderID == null)
      aErrors.add (CollectorStartupCheckError.create (CHECK_NAME,
                                                      "The Seat ID '" +
                                                                  sSeatID +
                                                                  "' is not a valid Peppol Seat ID - the sender of the reports cannot be determined"));

    final String sNetwork = CollectorConfig.getNetwork ();
    if (!CollectorConfig.NETWORK_PRODUCTION.equals (sNetwork) && !CollectorConfig.NETWORK_TEST.equals (sNetwork))
      aErrors.add (CollectorStartupCheckError.create (CHECK_NAME,
                                                      "The network '" +
                                                                  sNetwork +
                                                                  "' is unknown - configure 'peppol.collector.network' as '" +
                                                                  CollectorConfig.NETWORK_PRODUCTION +
                                                                  "' or '" +
                                                                  CollectorConfig.NETWORK_TEST +
                                                                  "'"));

    final String sReceiver = CollectorConfig.getReceiver ();
    final IParticipantIdentifier aReceiverID = PeppolIdentifierFactory.INSTANCE.createParticipantIdentifierWithDefaultScheme (sReceiver);
    if (aReceiverID == null)
      aErrors.add (CollectorStartupCheckError.create (CHECK_NAME,
                                                      "The receiver '" +
                                                                  sReceiver +
                                                                  "' is not a valid participant ID - configure 'peppol.collector.receiver' without scheme, e.g. '" +
                                                                  CollectorConfig.DEFAULT_RECEIVER_TEST +
                                                                  "'"));

    final String sCountryCode = CollectorConfig.getCountryCode ();
    if (!PeppolReportingHelper.isValidCountryCode (sCountryCode))
      aErrors.add (CollectorStartupCheckError.create (CHECK_NAME,
                                                      sCountryCode == null ? "The C1 country code is missing - configure 'peppol.collector.countrycode', e.g. 'AT'"
                                                                           : "The C1 country code '" +
                                                                             sCountryCode +
                                                                             "' is invalid - configure 'peppol.collector.countrycode' with two upper case letters, e.g. 'AT'"));

    if (aErrors.size () > nErrorsBefore)
      return null;
    return new ReportSendingParties (aSenderID, aReceiverID, sCountryCode);
  }
}
