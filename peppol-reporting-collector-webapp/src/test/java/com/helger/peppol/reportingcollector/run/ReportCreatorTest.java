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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.base.state.ESuccess;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.backend.PeppolReportingBackendException;
import com.helger.peppol.reporting.eusr.EndUserStatisticsReport;
import com.helger.peppol.reporting.eusr.model.EUSRReportingItemAccumulator;
import com.helger.peppol.reporting.jaxb.eusr.EndUserStatisticsReport110Marshaller;
import com.helger.peppol.reporting.jaxb.tsr.TransactionStatisticsReport101Marshaller;
import com.helger.peppol.reporting.tsr.TransactionStatisticsReport;
import com.helger.peppol.reporting.tsr.model.TSRReportingItemAccumulator;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.StoreItemsResult;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorItem;
import com.helger.peppol.reportingsupport.EPeppolReportStoringState;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.IPeppolReportStorage;
import com.helger.peppol.reportingsupport.domain.PeppolReportData;
import com.helger.peppol.reportingsupport.domain.PeppolReportSendingReportData;

/**
 * Test class for class {@link ReportCreator}.
 *
 * @author Philip Helger
 */
public final class ReportCreatorTest
{
  private static final String SEAT_ID = "POP000123";
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final int ITEM_COUNT = 211;

  private TestDatabase m_aTestDB;

  @BeforeEach
  public void beforeEach ()
  {
    m_aTestDB = new TestDatabase (new MutableClock (NOW));
    assertNotNull (m_aTestDB.getDatabase ().getSourceMgr ().createSource ("src", "src", "hash"));
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  private void _storeItems (final List <CollectorItem> aItems)
  {
    final StoreItemsResult aResult = m_aTestDB.getDatabase ().getItemMgr ().storeItems ("src", aItems);
    assertNotNull (aResult);
    assertEquals (aItems.size (), aResult.getInsertedCount ());
  }

  /**
   * @return The TSR built the way of <code>APPeppolReportHelper.createTSR</code> of phoss AP,
   *         serialised as <code>PeppolReportingSupport</code> does.
   */
  private static String _getReferenceTSR (final List <CollectorItem> aItems)
  {
    final TSRReportingItemAccumulator aAccumulator = new TSRReportingItemAccumulator ();
    for (final CollectorItem aItem : aItems)
      aAccumulator.accept (aItem.getItem ());
    return new TransactionStatisticsReport101Marshaller ().setFormattedOutput (true)
                                                          .getAsString (TransactionStatisticsReport.builder ()
                                                                                                   .monthOf (PERIOD)
                                                                                                   .reportingServiceProviderID (SEAT_ID)
                                                                                                   .reportingItemAccumulator (aAccumulator)
                                                                                                   .build ());
  }

  /**
   * @return The EUSR built the way of <code>APPeppolReportHelper.createEUSR</code> of phoss AP,
   *         serialised as <code>PeppolReportingSupport</code> does.
   */
  private static String _getReferenceEUSR (final List <CollectorItem> aItems)
  {
    final EUSRReportingItemAccumulator aAccumulator = new EUSRReportingItemAccumulator ();
    for (final CollectorItem aItem : aItems)
      aAccumulator.accept (aItem.getItem ());
    return new EndUserStatisticsReport110Marshaller ().setFormattedOutput (true)
                                                      .getAsString (EndUserStatisticsReport.builder ()
                                                                                           .monthOf (PERIOD)
                                                                                           .reportingServiceProviderID (SEAT_ID)
                                                                                           .reportingItemAccumulator (aAccumulator)
                                                                                           .build ());
  }

  @Test
  public void testReportsEqualThoseOfPhossAP () throws Exception
  {
    final ICommonsList <CollectorItem> aItems = VariedTestItems.createCollectorItems (PERIOD, ITEM_COUNT, "nov-");
    _storeItems (aItems);
    // Items of the neighbouring months are not part of the report
    _storeItems (VariedTestItems.createCollectorItems (PERIOD.minusMonths (1), 5, "oct-"));
    _storeItems (VariedTestItems.createCollectorItems (PERIOD.plusMonths (1), 5, "dec-"));

    final ReportCreator aCreator = new ReportCreator (m_aTestDB.getDatabase ().getItemMgr (),
                                                      m_aTestDB.getDatabase ().getReportStorage (),
                                                      SEAT_ID);
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      final ReportCreationResult aResult = aCreator.createReport (PERIOD, eReportType);
      assertEquals (EPeppolReportStoringState.VALID_STORED,
                    aResult.getStoringResult ().getState (),
                    aResult.toString ());
      assertEquals (ITEM_COUNT, aResult.getItemCount ());
      assertEquals (NOW, aResult.getItemsUntilDT ().toInstant ());
      assertNull (aResult.getErrorText ());

      final PeppolReportData aStored = m_aTestDB.getDatabase ()
                                                .getReportStorage ()
                                                .getPeppolReport (aResult.getStoringResult ().getReportID ());
      assertNotNull (aStored);
      assertEquals (eReportType, aStored.getReportType ());
      assertEquals (PERIOD, aStored.getReportPeriod ());
      assertTrue (aStored.isReportValid ());
      assertEquals (eReportType == EPeppolReportType.TSR_V10 ? _getReferenceTSR (aItems) : _getReferenceEUSR (aItems),
                    aStored.getReportXMLString ());
    }
  }

  @Test
  public void testPeriodWithoutItems () throws Exception
  {
    final ReportCreator aCreator = new ReportCreator (m_aTestDB.getDatabase ().getItemMgr (),
                                                      m_aTestDB.getDatabase ().getReportStorage (),
                                                      SEAT_ID);
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      // A report is sent also without transactions
      final ReportCreationResult aResult = aCreator.createReport (PERIOD, eReportType);
      assertEquals (EPeppolReportStoringState.VALID_STORED,
                    aResult.getStoringResult ().getState (),
                    aResult.toString ());
      assertEquals (0, aResult.getItemCount ());
      assertNull (aResult.getItemsUntilDT ());
      final PeppolReportData aStored = m_aTestDB.getDatabase ()
                                                .getReportStorage ()
                                                .getPeppolReport (aResult.getStoringResult ().getReportID ());
      assertEquals (eReportType == EPeppolReportType.TSR_V10 ? _getReferenceTSR (List.of ())
                                                             : _getReferenceEUSR (List.of ()),
                    aStored.getReportXMLString ());
    }
  }

  @Test
  public void testInvalidReport () throws Exception
  {
    _storeItems (VariedTestItems.createCollectorItems (PERIOD, 10, "nov-"));
    // Not a valid Seat ID: the Schematron of TSR and EUSR checks the reporter ID
    final ReportCreator aCreator = new ReportCreator (m_aTestDB.getDatabase ().getItemMgr (),
                                                      m_aTestDB.getDatabase ().getReportStorage (),
                                                      "invalid");
    for (final EPeppolReportType eReportType : EPeppolReportType.values ())
    {
      final ReportCreationResult aResult = aCreator.createReport (PERIOD, eReportType);
      assertEquals (EPeppolReportStoringState.INVALID_STORED,
                    aResult.getStoringResult ().getState (),
                    aResult.toString ());
      assertNotNull (aResult.getErrorText ());
      assertTrue (aResult.getErrorText ().contains ("Schematron error"), aResult.getErrorText ());
      final PeppolReportData aStored = m_aTestDB.getDatabase ()
                                                .getReportStorage ()
                                                .getPeppolReport (aResult.getStoringResult ().getReportID ());
      assertFalse (aStored.isReportValid ());
    }
  }

  @Test
  public void testStorageFailed () throws Exception
  {
    final IPeppolReportStorage aFailingStorage = new IPeppolReportStorage ()
    {
      public String storePeppolReport (final PeppolReportData aReportData)
      {
        return null;
      }

      public String storePeppolReportingSendingReport (final PeppolReportSendingReportData aSendingReportData)
      {
        return null;
      }
    };
    final ReportCreationResult aResult = new ReportCreator (m_aTestDB.getDatabase ().getItemMgr (),
                                                            aFailingStorage,
                                                            SEAT_ID).createReport (PERIOD, EPeppolReportType.TSR_V10);
    assertEquals (EPeppolReportStoringState.STORAGE_FAILED, aResult.getStoringResult ().getState ());
    assertNull (aResult.getStoringResult ().getReportID ());
    assertTrue (aResult.getErrorText ().contains ("Error storing TSR"), aResult.getErrorText ());
  }

  @Test
  public void testItemsCannotBeRead ()
  {
    final IItemManager aFailingItemMgr = new IItemManager ()
    {
      public StoreItemsResult storeItems (final String sSourceID, final List <CollectorItem> aItems)
      {
        throw new UnsupportedOperationException ();
      }

      public long getItemCount ()
      {
        throw new UnsupportedOperationException ();
      }

      public long getItemCount (final String sSourceID)
      {
        throw new UnsupportedOperationException ();
      }

      public ICommonsMap <String, CollectorItem> getAllItems (final String sSourceID,
                                                              final Collection <String> aItemIDs)
      {
        throw new UnsupportedOperationException ();
      }

      public OffsetDateTime getMaxReceivedDT (final LocalDate aStartDateIncl, final LocalDate aEndDateIncl)
      {
        return OffsetDateTime.parse ("2026-12-01T00:00:00Z");
      }

      public long deleteItems (final LocalDate aStartDateIncl, final LocalDate aEndDateIncl)
      {
        throw new UnsupportedOperationException ();
      }

      public long getItemCountReceivedAfter (final LocalDate aStartDateIncl,
                                             final LocalDate aEndDateIncl,
                                             final OffsetDateTime aReceivedAfterExcl)
      {
        throw new UnsupportedOperationException ();
      }

      public ESuccess forEachItem (final LocalDate aStartDateIncl,
                                   final LocalDate aEndDateIncl,
                                   final OffsetDateTime aReceivedUntilIncl,
                                   final Consumer <? super PeppolReportingItem> aConsumer)
      {
        return ESuccess.FAILURE;
      }
    };
    final ReportCreator aCreator = new ReportCreator (aFailingItemMgr,
                                                      m_aTestDB.getDatabase ().getReportStorage (),
                                                      SEAT_ID);
    assertThrows (PeppolReportingBackendException.class,
                  () -> aCreator.createReport (PERIOD, EPeppolReportType.EUSR_V11));
  }
}
