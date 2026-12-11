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

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;

/**
 * The delivery status of a report handed over, as returned by
 * {@link IReportSendingProfile#queryDeliveryStatus(String)}: the mapped status and the own value
 * of the receiver for the display.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportDeliveryStatus
{
  /** The maximum length of the raw value (<code>rc_run.delivery_status_raw</code>) */
  public static final int MAX_LEN_RAW_VALUE = 64;

  private final EReportDeliveryStatus m_eStatus;
  private final String m_sRawValue;

  /**
   * @param eStatus
   *        The mapped status. May not be <code>null</code>.
   * @param sRawValue
   *        The own value of the receiver, e.g. <code>permanently_failed</code>. May be
   *        <code>null</code>. At most {@value #MAX_LEN_RAW_VALUE} characters.
   */
  public ReportDeliveryStatus (@NonNull final EReportDeliveryStatus eStatus, @Nullable final String sRawValue)
  {
    ValueEnforcer.notNull (eStatus, "Status");
    if (sRawValue != null)
      ValueEnforcer.isTrue (sRawValue.length () <= MAX_LEN_RAW_VALUE,
                            () -> "RawValue is longer than " + MAX_LEN_RAW_VALUE + " characters");
    m_eStatus = eStatus;
    m_sRawValue = sRawValue;
  }

  /**
   * @return The mapped status. Never <code>null</code>.
   */
  @NonNull
  public EReportDeliveryStatus getStatus ()
  {
    return m_eStatus;
  }

  /**
   * @return The own value of the receiver. May be <code>null</code>.
   */
  @Nullable
  public String getRawValue ()
  {
    return m_sRawValue;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("Status", m_eStatus)
                                       .appendIfNotNull ("RawValue", m_sRawValue)
                                       .getToString ();
  }
}
