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
package com.helger.peppol.reportingcollector.api.sending;

import java.time.YearMonth;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.builder.IBuilder;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.peppolid.IDocumentTypeIdentifier;
import com.helger.peppolid.IParticipantIdentifier;
import com.helger.peppolid.IProcessIdentifier;

/**
 * One report to hand over, with all data needed to send it via Peppol (ADR 0017). Use
 * {@link #builder()} to create it.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportToSend
{
  /** The report type ID of a Transaction Statistics Report 1.0 */
  public static final String REPORT_TYPE_ID_TSR_V10 = "tsr10";
  /** The report type ID of an End User Statistics Report 1.1 */
  public static final String REPORT_TYPE_ID_EUSR_V11 = "eusr11";

  private final String m_sMessageID;
  private final String m_sReportTypeID;
  private final YearMonth m_aPeriod;
  private final int m_nGeneration;
  private final IParticipantIdentifier m_aSenderID;
  private final IParticipantIdentifier m_aReceiverID;
  private final IDocumentTypeIdentifier m_aDocTypeID;
  private final IProcessIdentifier m_aProcessID;
  private final String m_sC1CountryCode;
  private final String m_sReportXML;

  ReportToSend (@NonNull final Builder aBuilder)
  {
    ValueEnforcer.notEmpty (aBuilder.m_sMessageID, "MessageID");
    ValueEnforcer.notEmpty (aBuilder.m_sReportTypeID, "ReportTypeID");
    ValueEnforcer.notNull (aBuilder.m_aPeriod, "Period");
    ValueEnforcer.isGT0 (aBuilder.m_nGeneration, "Generation");
    ValueEnforcer.notNull (aBuilder.m_aSenderID, "SenderID");
    ValueEnforcer.notNull (aBuilder.m_aReceiverID, "ReceiverID");
    ValueEnforcer.notNull (aBuilder.m_aDocTypeID, "DocTypeID");
    ValueEnforcer.notNull (aBuilder.m_aProcessID, "ProcessID");
    ValueEnforcer.notEmpty (aBuilder.m_sC1CountryCode, "C1CountryCode");
    ValueEnforcer.notEmpty (aBuilder.m_sReportXML, "ReportXML");
    m_sMessageID = aBuilder.m_sMessageID;
    m_sReportTypeID = aBuilder.m_sReportTypeID;
    m_aPeriod = aBuilder.m_aPeriod;
    m_nGeneration = aBuilder.m_nGeneration;
    m_aSenderID = aBuilder.m_aSenderID;
    m_aReceiverID = aBuilder.m_aReceiverID;
    m_aDocTypeID = aBuilder.m_aDocTypeID;
    m_aProcessID = aBuilder.m_aProcessID;
    m_sC1CountryCode = aBuilder.m_sC1CountryCode;
    m_sReportXML = aBuilder.m_sReportXML;
  }

  /**
   * @return The message ID created by the collector before the first hand-over attempt: a UUID. It
   *         stays the same for every attempt of the same run; the profile <code>phoss-ap</code>
   *         uses it as SBDH instance identifier. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getMessageID ()
  {
    return m_sMessageID;
  }

  /**
   * @return {@value #REPORT_TYPE_ID_TSR_V10} or {@value #REPORT_TYPE_ID_EUSR_V11}. Never
   *         <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getReportTypeID ()
  {
    return m_sReportTypeID;
  }

  /**
   * @return The reporting period. Never <code>null</code>.
   */
  @NonNull
  public YearMonth getPeriod ()
  {
    return m_aPeriod;
  }

  /**
   * @return The generation of the report: 1 for the regular report, 2+ for replacements.
   */
  public int getGeneration ()
  {
    return m_nGeneration;
  }

  /**
   * @return The sender: the participant ID of the reporting service provider (scheme 0242). Never
   *         <code>null</code>.
   */
  @NonNull
  public IParticipantIdentifier getSenderID ()
  {
    return m_aSenderID;
  }

  /**
   * @return The receiver: OpenPeppol on the production network. Never <code>null</code>.
   */
  @NonNull
  public IParticipantIdentifier getReceiverID ()
  {
    return m_aReceiverID;
  }

  /**
   * @return The document type of the report. Never <code>null</code>.
   */
  @NonNull
  public IDocumentTypeIdentifier getDocTypeID ()
  {
    return m_aDocTypeID;
  }

  /**
   * @return The process of the report. Never <code>null</code>.
   */
  @NonNull
  public IProcessIdentifier getProcessID ()
  {
    return m_aProcessID;
  }

  /**
   * @return The C1 country code: the country of the reporting service provider. Never
   *         <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getC1CountryCode ()
  {
    return m_sC1CountryCode;
  }

  /**
   * @return The report XML as stored by the collector. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getReportXML ()
  {
    return m_sReportXML;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("MessageID", m_sMessageID)
                                       .append ("ReportTypeID", m_sReportTypeID)
                                       .append ("Period", m_aPeriod)
                                       .append ("Generation", m_nGeneration)
                                       .append ("SenderID", m_aSenderID.getURIEncoded ())
                                       .append ("ReceiverID", m_aReceiverID.getURIEncoded ())
                                       .append ("DocTypeID", m_aDocTypeID.getURIEncoded ())
                                       .append ("ProcessID", m_aProcessID.getURIEncoded ())
                                       .append ("C1CountryCode", m_sC1CountryCode)
                                       .append ("ReportXMLLength", m_sReportXML.length ())
                                       .getToString ();
  }

  /**
   * @return A new builder. Never <code>null</code>.
   */
  @NonNull
  public static Builder builder ()
  {
    return new Builder ();
  }

  /**
   * Builder for {@link ReportToSend}.
   *
   * @author Philip Helger
   */
  @NotThreadSafe
  public static final class Builder implements IBuilder <ReportToSend>
  {
    private String m_sMessageID;
    private String m_sReportTypeID;
    private YearMonth m_aPeriod;
    private int m_nGeneration;
    private IParticipantIdentifier m_aSenderID;
    private IParticipantIdentifier m_aReceiverID;
    private IDocumentTypeIdentifier m_aDocTypeID;
    private IProcessIdentifier m_aProcessID;
    private String m_sC1CountryCode;
    private String m_sReportXML;

    Builder ()
    {}

    @NonNull
    public Builder messageID (@Nullable final String s)
    {
      m_sMessageID = s;
      return this;
    }

    @NonNull
    public Builder reportTypeID (@Nullable final String s)
    {
      m_sReportTypeID = s;
      return this;
    }

    @NonNull
    public Builder period (@Nullable final YearMonth a)
    {
      m_aPeriod = a;
      return this;
    }

    @NonNull
    public Builder generation (final int n)
    {
      m_nGeneration = n;
      return this;
    }

    @NonNull
    public Builder senderID (@Nullable final IParticipantIdentifier a)
    {
      m_aSenderID = a;
      return this;
    }

    @NonNull
    public Builder receiverID (@Nullable final IParticipantIdentifier a)
    {
      m_aReceiverID = a;
      return this;
    }

    @NonNull
    public Builder docTypeID (@Nullable final IDocumentTypeIdentifier a)
    {
      m_aDocTypeID = a;
      return this;
    }

    @NonNull
    public Builder processID (@Nullable final IProcessIdentifier a)
    {
      m_aProcessID = a;
      return this;
    }

    @NonNull
    public Builder c1CountryCode (@Nullable final String s)
    {
      m_sC1CountryCode = s;
      return this;
    }

    @NonNull
    public Builder reportXML (@Nullable final String s)
    {
      m_sReportXML = s;
      return this;
    }

    @NonNull
    public ReportToSend build ()
    {
      return new ReportToSend (this);
    }
  }
}
