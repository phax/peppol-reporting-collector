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

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;

/**
 * The outcome of building, validating and storing one report.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportCreationResult
{
  private final PeppolReportStoringResult m_aStoringResult;
  private final int m_nItemCount;
  private final OffsetDateTime m_aItemsUntilDT;
  private final String m_sErrorText;

  /**
   * @param aStoringResult
   *        The result of peppol-reporting-support. May not be <code>null</code>.
   * @param nItemCount
   *        The number of items read. Must be &ge; 0.
   * @param aItemsUntilDT
   *        The highest receive time of the items included. May be <code>null</code> if there were no
   *        items.
   * @param sErrorText
   *        The errors logged while the report was validated and stored. May be <code>null</code>.
   */
  public ReportCreationResult (@NonNull final PeppolReportStoringResult aStoringResult,
                               final int nItemCount,
                               @Nullable final OffsetDateTime aItemsUntilDT,
                               @Nullable final String sErrorText)
  {
    ValueEnforcer.notNull (aStoringResult, "StoringResult");
    ValueEnforcer.isGE0 (nItemCount, "ItemCount");
    m_aStoringResult = aStoringResult;
    m_nItemCount = nItemCount;
    m_aItemsUntilDT = aItemsUntilDT;
    m_sErrorText = sErrorText;
  }

  /**
   * @return The result of peppol-reporting-support with the state and the storage ID. Never
   *         <code>null</code>.
   */
  @NonNull
  public PeppolReportStoringResult getStoringResult ()
  {
    return m_aStoringResult;
  }

  /**
   * @return The number of items read for the report.
   */
  public int getItemCount ()
  {
    return m_nItemCount;
  }

  /**
   * @return The highest receive time of the items included. May be <code>null</code>.
   */
  @Nullable
  public OffsetDateTime getItemsUntilDT ()
  {
    return m_aItemsUntilDT;
  }

  /**
   * @return The errors logged while the report was validated and stored. May be <code>null</code>.
   */
  @Nullable
  public String getErrorText ()
  {
    return m_sErrorText;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("StoringResult", m_aStoringResult)
                                       .append ("ItemCount", m_nItemCount)
                                       .append ("ItemsUntilDT", m_aItemsUntilDT)
                                       .append ("ErrorText", m_sErrorText)
                                       .getToString ();
  }
}
