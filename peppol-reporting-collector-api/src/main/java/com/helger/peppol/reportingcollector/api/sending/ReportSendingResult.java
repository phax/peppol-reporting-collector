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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;

/**
 * The outcome of {@link IReportSendingProfile#sendReport(ReportToSend)}: either handed over, with
 * a sending report, or not handed over, with an error text. Use {@link #handedOver(String)} or
 * {@link #notHandedOver(String)} to create it.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportSendingResult
{
  private final boolean m_bHandedOver;
  private final String m_sSendingReport;
  private final String m_sErrorText;

  private ReportSendingResult (final boolean bHandedOver,
                               @Nullable final String sSendingReport,
                               @Nullable final String sErrorText)
  {
    m_bHandedOver = bHandedOver;
    m_sSendingReport = sSendingReport;
    m_sErrorText = sErrorText;
  }

  /**
   * @return <code>true</code> if the report was handed over and must not be handed over again,
   *         <code>false</code> if the hand-over is to be repeated later.
   */
  public boolean isHandedOver ()
  {
    return m_bHandedOver;
  }

  /**
   * @return The sending report that is stored with the report, e.g. the answer of the Access Point.
   *         Only present if the report was handed over.
   */
  @Nullable
  public String getSendingReport ()
  {
    return m_sSendingReport;
  }

  /**
   * @return The reason why the report was not handed over, shown to the operator. Only present if
   *         the report was not handed over.
   */
  @Nullable
  public String getErrorText ()
  {
    return m_sErrorText;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("HandedOver", m_bHandedOver)
                                       .appendIfNotNull ("ErrorText", m_sErrorText)
                                       .getToString ();
  }

  /**
   * @param sSendingReport
   *        The sending report, e.g. the answer of the Access Point. May neither be
   *        <code>null</code> nor empty.
   * @return A result stating that the report was handed over. Never <code>null</code>.
   */
  @NonNull
  public static ReportSendingResult handedOver (@NonNull @Nonempty final String sSendingReport)
  {
    ValueEnforcer.notEmpty (sSendingReport, "SendingReport");
    return new ReportSendingResult (true, sSendingReport, null);
  }

  /**
   * @param sErrorText
   *        The reason, shown to the operator. May neither be <code>null</code> nor empty. It must
   *        not contain secrets.
   * @return A result stating that the report was not handed over; the hand-over is repeated later
   *         with the same message ID. Never <code>null</code>.
   */
  @NonNull
  public static ReportSendingResult notHandedOver (@NonNull @Nonempty final String sErrorText)
  {
    ValueEnforcer.notEmpty (sErrorText, "ErrorText");
    return new ReportSendingResult (false, null, sErrorText);
  }
}
