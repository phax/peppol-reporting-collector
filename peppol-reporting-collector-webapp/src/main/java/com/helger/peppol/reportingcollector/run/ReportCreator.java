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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.numeric.mutable.MutableInt;
import com.helger.peppol.reporting.api.backend.PeppolReportingBackendException;
import com.helger.peppol.reporting.eusr.EndUserStatisticsReport;
import com.helger.peppol.reporting.eusr.model.EUSRReportingItemAccumulator;
import com.helger.peppol.reporting.jaxb.eusr.v110.EndUserStatisticsReportType;
import com.helger.peppol.reporting.jaxb.tsr.v101.TransactionStatisticsReportType;
import com.helger.peppol.reporting.tsr.TransactionStatisticsReport;
import com.helger.peppol.reporting.tsr.model.TSRReportingItemAccumulator;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.IPeppolReportStorage;
import com.helger.peppol.reportingsupport.PeppolReportStoringResult;
import com.helger.peppol.reportingsupport.PeppolReportingSupport;

/**
 * Builds a TSR or EUSR from the stored items with the accumulators of peppol-reporting, exactly like
 * <code>APPeppolReportHelper</code> of phoss AP, and validates and stores it with
 * <code>PeppolReportingSupport</code> (ADR 0008). The cut-off is the highest receive time of the
 * items of the period when the creation starts (ADR 0011).
 *
 * @author Philip Helger
 */
public final class ReportCreator implements IReportCreator
{
  private static final Logger LOGGER = LoggerFactory.getLogger (ReportCreator.class);

  private final IItemManager m_aItemMgr;
  private final IPeppolReportStorage m_aReportStorage;
  private final String m_sSeatID;

  /**
   * @param aItemMgr
   *        The item store. May not be <code>null</code>.
   * @param aReportStorage
   *        The report storage. May not be <code>null</code>.
   * @param sSeatID
   *        The Seat ID of the deployment, the reporting service provider of the reports. May neither
   *        be <code>null</code> nor empty.
   */
  public ReportCreator (@NonNull final IItemManager aItemMgr,
                        @NonNull final IPeppolReportStorage aReportStorage,
                        @NonNull @Nonempty final String sSeatID)
  {
    ValueEnforcer.notNull (aItemMgr, "ItemMgr");
    ValueEnforcer.notNull (aReportStorage, "ReportStorage");
    ValueEnforcer.notEmpty (sSeatID, "SeatID");
    m_aItemMgr = aItemMgr;
    m_aReportStorage = aReportStorage;
    m_sSeatID = sSeatID;
  }

  @NonNull
  private TransactionStatisticsReportType _createTSR (@NonNull final YearMonth aPeriod,
                                                      @Nullable final CollectorItemReader aReader,
                                                      @NonNull final MutableInt aItemCount) throws PeppolReportingBackendException
  {
    final TSRReportingItemAccumulator aAccumulator = new TSRReportingItemAccumulator ();
    // A report without items is sent as well
    if (aReader != null)
      aReader.forEachReportingItem (aPeriod, aItem -> {
        aAccumulator.accept (aItem);
        aItemCount.inc ();
      });
    return TransactionStatisticsReport.builder ()
                                      .monthOf (aPeriod)
                                      .reportingServiceProviderID (m_sSeatID)
                                      .reportingItemAccumulator (aAccumulator)
                                      .build ();
  }

  @NonNull
  private EndUserStatisticsReportType _createEUSR (@NonNull final YearMonth aPeriod,
                                                   @Nullable final CollectorItemReader aReader,
                                                   @NonNull final MutableInt aItemCount) throws PeppolReportingBackendException
  {
    final EUSRReportingItemAccumulator aAccumulator = new EUSRReportingItemAccumulator ();
    // A report without items is sent as well
    if (aReader != null)
      aReader.forEachReportingItem (aPeriod, aItem -> {
        aAccumulator.accept (aItem);
        aItemCount.inc ();
      });
    return EndUserStatisticsReport.builder ()
                                  .monthOf (aPeriod)
                                  .reportingServiceProviderID (m_sSeatID)
                                  .reportingItemAccumulator (aAccumulator)
                                  .build ();
  }

  @NonNull
  public ReportCreationResult createReport (@NonNull final YearMonth aPeriod,
                                            @NonNull final EPeppolReportType eReportType) throws PeppolReportingBackendException
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    ValueEnforcer.notNull (eReportType, "ReportType");

    LOGGER.info ("Creating the " + eReportType.getID () + " of " + aPeriod);

    // The cut-off: items received later are late items. Without an item in the period nothing is
    // read, so that an item stored in between is not included without a cut-off.
    // The report is still created and sent without items.
    final LocalDate aStart = aPeriod.atDay (1);
    final LocalDate aEnd = aPeriod.atEndOfMonth ();
    final OffsetDateTime aItemsUntilDT = m_aItemMgr.getMaxReceivedDT (aStart, aEnd);
    final CollectorItemReader aReader = aItemsUntilDT != null ? new CollectorItemReader (m_aItemMgr, aItemsUntilDT)
                                                              : null;

    final MutableInt aItemCount = new MutableInt (0);
    final ErrorCollectingLogHandler aLogHandler = new ErrorCollectingLogHandler (LOGGER);
    final PeppolReportingSupport aPRS = new PeppolReportingSupport (m_aReportStorage).setLogHandler (aLogHandler);
    final PeppolReportStoringResult aResult = switch (eReportType)
    {
      case TSR_V10 -> aPRS.validateAndStorePeppolTSR10 (_createTSR (aPeriod, aReader, aItemCount), x -> {});
      case EUSR_V11 -> aPRS.validateAndStorePeppolEUSR11 (_createEUSR (aPeriod, aReader, aItemCount), x -> {});
      default -> throw new IllegalStateException ("Unsupported report type " + eReportType);
    };

    LOGGER.info ("Created the " +
                 eReportType.getID () +
                 " of " +
                 aPeriod +
                 " from " +
                 aItemCount.intValue () +
                 " items: " +
                 aResult);
    return new ReportCreationResult (aResult, aItemCount.intValue (), aItemsUntilDT, aLogHandler.getErrorText ());
  }
}
