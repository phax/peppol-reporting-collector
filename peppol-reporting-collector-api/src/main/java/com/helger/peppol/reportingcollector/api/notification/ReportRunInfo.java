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
package com.helger.peppol.reportingcollector.api.notification;

import java.time.YearMonth;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;

/**
 * Identifies a reporting run in the callbacks of {@link ICollectorNotificationHandlerSPI} and
 * {@link ICollectorLifecycleEventSPI}: one report type of one period in one generation.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReportRunInfo
{
  private final long m_nRunID;
  private final String m_sReportTypeID;
  private final YearMonth m_aPeriod;
  private final int m_nGeneration;

  /**
   * @param nRunID
   *        The ID of the run in the collector. Must be &gt; 0.
   * @param sReportTypeID
   *        {@link ReportToSend#REPORT_TYPE_ID_TSR_V10} or
   *        {@link ReportToSend#REPORT_TYPE_ID_EUSR_V11}. May neither be <code>null</code> nor empty.
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @param nGeneration
   *        The generation: 1 for the regular report, 2+ for replacements. Must be &gt; 0.
   */
  public ReportRunInfo (final long nRunID,
                        @NonNull @Nonempty final String sReportTypeID,
                        @NonNull final YearMonth aPeriod,
                        final int nGeneration)
  {
    ValueEnforcer.isGT0 (nRunID, "RunID");
    ValueEnforcer.notEmpty (sReportTypeID, "ReportTypeID");
    ValueEnforcer.notNull (aPeriod, "Period");
    ValueEnforcer.isGT0 (nGeneration, "Generation");
    m_nRunID = nRunID;
    m_sReportTypeID = sReportTypeID;
    m_aPeriod = aPeriod;
    m_nGeneration = nGeneration;
  }

  /**
   * @return The ID of the run in the collector, as shown on the page "Runs".
   */
  public long getRunID ()
  {
    return m_nRunID;
  }

  /**
   * @return {@link ReportToSend#REPORT_TYPE_ID_TSR_V10} or
   *         {@link ReportToSend#REPORT_TYPE_ID_EUSR_V11}. Never <code>null</code> nor empty.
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
   * @return The generation: 1 for the regular report, 2+ for replacements.
   */
  public int getGeneration ()
  {
    return m_nGeneration;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("RunID", m_nRunID)
                                       .append ("ReportTypeID", m_sReportTypeID)
                                       .append ("Period", m_aPeriod)
                                       .append ("Generation", m_nGeneration)
                                       .getToString ();
  }
}
