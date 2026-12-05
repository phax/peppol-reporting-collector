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

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;

/**
 * The outcome of one hand-over attempt of a run ({@link IReportHandOver}).
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportHandOverResult
{
  private final boolean m_bHandedOver;
  private final String m_sSendingReportID;
  private final String m_sErrorText;

  private ReportHandOverResult (final boolean bHandedOver,
                                @Nullable final String sSendingReportID,
                                @Nullable final String sErrorText)
  {
    m_bHandedOver = bHandedOver;
    m_sSendingReportID = sSendingReportID;
    m_sErrorText = sErrorText;
  }

  /**
   * @return <code>true</code> if the report was handed over and must not be handed over again.
   */
  public boolean isHandedOver ()
  {
    return m_bHandedOver;
  }

  /**
   * @return The storage ID of the sending report. May be <code>null</code> if the report was not
   *         handed over or the sending report could not be stored.
   */
  @Nullable
  public String getSendingReportID ()
  {
    return m_sSendingReportID;
  }

  /**
   * @return Why the report was not handed over. Only present if it was not handed over.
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
                                       .appendIfNotNull ("SendingReportID", m_sSendingReportID)
                                       .appendIfNotNull ("ErrorText", m_sErrorText)
                                       .getToString ();
  }

  /**
   * @param sSendingReportID
   *        The storage ID of the sending report. May be <code>null</code> if it could not be
   *        stored.
   * @return A result stating that the report was handed over. Never <code>null</code>.
   */
  @NonNull
  public static ReportHandOverResult handedOver (@Nullable final String sSendingReportID)
  {
    return new ReportHandOverResult (true, sSendingReportID, null);
  }

  /**
   * @param sErrorText
   *        The reason. May neither be <code>null</code> nor empty.
   * @return A result stating that the report was not handed over. Never <code>null</code>.
   */
  @NonNull
  public static ReportHandOverResult notHandedOver (@NonNull @Nonempty final String sErrorText)
  {
    ValueEnforcer.notEmpty (sErrorText, "ErrorText");
    return new ReportHandOverResult (false, null, sErrorText);
  }
}
