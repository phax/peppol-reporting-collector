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
package com.helger.peppol.reportingcollector.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.helger.base.state.ESuccess;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.json.IJsonObject;
import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.PeppolReportingItemWithID;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelope;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelopeJsonHelper;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponse;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponseJsonHelper;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.db.StoreItemsResult;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.db.jdbc.TestItems;
import com.helger.peppol.reportingcollector.domain.CollectorItem;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;
import com.helger.peppol.reportingcollector.notification.RecordingHandler;
import com.helger.peppol.reportingsupport.EPeppolReportType;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Test class for class {@link IngestService}, against the test database.
 *
 * @author Philip Helger
 */
public final class IngestServiceTest
{
  private static final String SEAT_ID = "POP000123";
  private static final OffsetDateTime EXCHANGE_DT = OffsetDateTime.of (2026, 11, 15, 10, 0, 0, 0, ZoneOffset.UTC);
  private static final String SOURCE_ID = "src-ingest";
  private static final String TOKEN = SourceTokenHelper.createToken ();
  private static final String DISABLED_SOURCE_ID = "src-disabled";
  private static final String DISABLED_TOKEN = SourceTokenHelper.createToken ();

  private static TestDatabase s_aTestDB;

  private ListAppender <ILoggingEvent> m_aLogAppender;

  @BeforeAll
  public static void beforeAll ()
  {
    s_aTestDB = new TestDatabase (Clock.systemUTC ());
    final ISourceManager aSourceMgr = s_aTestDB.getDatabase ().getSourceMgr ();
    assertNotNull (aSourceMgr.createSource (SOURCE_ID, "Ingest", SourceTokenHelper.getTokenHash (TOKEN)));
    assertNotNull (aSourceMgr.createSource (DISABLED_SOURCE_ID,
                                            "Disabled",
                                            SourceTokenHelper.getTokenHash (DISABLED_TOKEN)));
    assertTrue (aSourceMgr.updateSource (DISABLED_SOURCE_ID, "Disabled", false).isChanged ());
  }

  @AfterAll
  public static void afterAll () throws Exception
  {
    s_aTestDB.close ();
  }

  @BeforeEach
  public void attachLogAppender ()
  {
    m_aLogAppender = new ListAppender <> ();
    m_aLogAppender.start ();
    ((Logger) LoggerFactory.getLogger (IngestService.class)).addAppender (m_aLogAppender);
  }

  @AfterEach
  public void detachLogAppender ()
  {
    ((Logger) LoggerFactory.getLogger (IngestService.class)).detachAppender (m_aLogAppender);
  }

  private boolean _hasWarning (final String sPart)
  {
    for (final ILoggingEvent aEvent : m_aLogAppender.list)
      if (aEvent.getLevel () == Level.WARN && aEvent.getFormattedMessage ().contains (sPart))
        return true;
    return false;
  }

  private static IngestService _createService ()
  {
    return new IngestService (s_aTestDB.getDatabase ().getSourceMgr (),
                              s_aTestDB.getDatabase ().getItemMgr (),
                              s_aTestDB.getDatabase ().getRunMgr (),
                              SEAT_ID);
  }

  private static String _envelope (final String sSourceID, final PeppolReportingItemWithID... aItems)
  {
    return PeppolReportingEnvelopeJsonHelper.toJsonString (new PeppolReportingEnvelope (SEAT_ID,
                                                                                        sSourceID,
                                                                                        List.of (aItems)));
  }

  private static PeppolReportingItemWithID _item (final String sItemID, final OffsetDateTime aExchangeDT)
  {
    return new PeppolReportingItemWithID (sItemID, TestItems.createItem (aExchangeDT));
  }

  private static PeppolReportingSubmissionResponse _response (final IngestResult aResult)
  {
    return PeppolReportingSubmissionResponseJsonHelper.toDomain (aResult.getJsonBody ());
  }

  private static void _assertAccepted (final IngestResult aResult, final int nAccepted, final int nDuplicates)
  {
    assertEquals (200, aResult.getStatusCode (), aResult.getJsonBody ());
    final PeppolReportingSubmissionResponse aResponse = _response (aResult);
    assertTrue (aResponse.isAccepted ());
    assertEquals (nAccepted, aResponse.getAcceptedCount ());
    assertEquals (nDuplicates, aResponse.getDuplicateCount ());
  }

  private static void _assertError (final IngestResult aResult, final int nStatusCode, final String sErrorPart)
  {
    assertEquals (nStatusCode, aResult.getStatusCode (), aResult.getJsonBody ());
    assertTrue (aResult.getJsonBody ().contains (sErrorPart), aResult.getJsonBody ());
  }

  /**
   * @return A JSON envelope for the source with a single item of which the provided field of the
   *         item is replaced
   */
  private static String _envelopeWithItemField (final String sItemID, final String sField, final String sValue)
  {
    final IJsonObject aJson = PeppolReportingEnvelopeJsonHelper.toJson (new PeppolReportingEnvelope (SEAT_ID,
                                                                                                     SOURCE_ID,
                                                                                                     List.of (_item (sItemID,
                                                                                                                     EXCHANGE_DT))));
    aJson.getAsArray (PeppolReportingEnvelopeJsonHelper.JSON_DATA)
         .getObjectAtIndex (0)
         .getAsObject (PeppolReportingEnvelopeJsonHelper.JSON_ITEM)
         .add (sField, sValue);
    return aJson.getAsJsonString ();
  }

  @Test
  public void testLogSafe ()
  {
    assertEquals ("null", IngestService.getLogSafe (null));
    assertEquals ("item-1", IngestService.getLogSafe ("item-1"));
    assertEquals ("a??FORGED", IngestService.getLogSafe ("a\r\nFORGED"));
    assertEquals ("tab?end", IngestService.getLogSafe ("tab\tend"));
  }

  @Test
  public void testAcceptAndDuplicates ()
  {
    final IngestService aService = _createService ();
    final IItemManager aItemMgr = s_aTestDB.getDatabase ().getItemMgr ();

    _assertAccepted (aService.ingest (TOKEN,
                                      _envelope (SOURCE_ID,
                                                 _item ("a1", EXCHANGE_DT),
                                                 _item ("a2", EXCHANGE_DT.plusHours (1)))), 2, 0);
    assertEquals (EXCHANGE_DT.plusHours (1),
                  s_aTestDB.getDatabase ().getSourceMgr ().getSourceOfID (SOURCE_ID).getLastExchangeDT ());
    assertNotNull (s_aTestDB.getDatabase ().getSourceMgr ().getSourceOfID (SOURCE_ID).getLastSubmissionDT ());

    // Identical retry of a1, a2 with different content, a3 new
    _assertAccepted (aService.ingest (TOKEN,
                                      _envelope (SOURCE_ID,
                                                 _item ("a1", EXCHANGE_DT),
                                                 _item ("a2", EXCHANGE_DT.plusDays (1)),
                                                 _item ("a3", EXCHANGE_DT))), 1, 2);
    assertTrue (_hasWarning ("sent the item 'a1' again - identical content"));
    assertTrue (_hasWarning ("sent the item 'a2' again with different content in the fields exchangedt - the first stored version is kept"));

    // The first version wins
    final ICommonsMap <String, CollectorItem> aStored = aItemMgr.getAllItems (SOURCE_ID, List.of ("a2"));
    assertEquals (EXCHANGE_DT.plusHours (1), aStored.get ("a2").getItem ().getExchangeDTUTC ());
  }

  @Test
  public void testSkipIneligibleDocumentType ()
  {
    final IngestService aService = _createService ();
    // Reports themselves are never counted
    final PeppolReportingItem aIneligible = PeppolReportingItem.builder ()
                                                               .exchangeDateTime (EXCHANGE_DT)
                                                               .direction (EReportingDirection.SENDING)
                                                               .c2ID (SEAT_ID)
                                                               .c3ID ("PDE000001")
                                                               .docTypeIDScheme ("busdox-docid-qns")
                                                               .docTypeIDValue ("urn:fdc:peppol:transaction-statistics-report:1.0::TransactionStatisticsReport##urn:fdc:peppol.eu:edec:trns:transaction-statistics-reporting:1.0::1.0")
                                                               .processIDScheme ("cenbii-procid-ubl")
                                                               .processIDValue ("urn:fdc:peppol.eu:edec:bis:reporting:1.0")
                                                               .transportProtocol ("peppol-transport-as4-v2_0")
                                                               .c1CountryCode ("AT")
                                                               .endUserID ("9915:enduser")
                                                               .build ();
    final long nBefore = s_aTestDB.getDatabase ().getItemMgr ().getItemCount (SOURCE_ID);
    _assertAccepted (aService.ingest (TOKEN,
                                      _envelope (SOURCE_ID,
                                                 new PeppolReportingItemWithID ("s1", aIneligible),
                                                 _item ("s2", EXCHANGE_DT))), 1, 0);
    assertEquals (nBefore + 1, s_aTestDB.getDatabase ().getItemMgr ().getItemCount (SOURCE_ID));
    assertTrue (_hasWarning ("Skipping the item 's1' of source '" + SOURCE_ID + "'"));

    // Only ineligible items: accepted with nothing stored
    _assertAccepted (aService.ingest (TOKEN, _envelope (SOURCE_ID, new PeppolReportingItemWithID ("s3", aIneligible))),
                     0,
                     0);
  }

  @Test
  public void testAuthentication ()
  {
    final IngestService aService = _createService ();
    final String sEnvelope = _envelope (SOURCE_ID, _item ("t1", EXCHANGE_DT));
    _assertError (aService.ingest (null, sEnvelope), 401, IngestResult.ERROR_INVALID_TOKEN);
    _assertError (aService.ingest ("", sEnvelope), 401, IngestResult.ERROR_INVALID_TOKEN);
    _assertError (aService.ingest (TOKEN + "x", sEnvelope), 401, IngestResult.ERROR_INVALID_TOKEN);
    _assertError (aService.ingest (DISABLED_TOKEN, _envelope (DISABLED_SOURCE_ID, _item ("t1", EXCHANGE_DT))),
                  401,
                  IngestResult.ERROR_INVALID_TOKEN);

    // The token of one source cannot submit for another
    _assertError (aService.ingest (TOKEN, _envelope (DISABLED_SOURCE_ID, _item ("t1", EXCHANGE_DT))),
                  403,
                  "does not belong");
    assertEquals (0, s_aTestDB.getDatabase ().getItemMgr ().getItemCount (DISABLED_SOURCE_ID));
  }

  @Test
  public void testInvalidEnvelope ()
  {
    final IngestService aService = _createService ();
    _assertError (aService.ingest (TOKEN, "not json"), 400, "not a JSON object");
    _assertError (aService.ingest (TOKEN, "[1]"), 400, "not a JSON object");
    _assertError (aService.ingest (TOKEN,
                                   "{\"version\":2,\"seatid\":\"" +
                                          SEAT_ID +
                                          "\",\"sourceid\":\"" +
                                          SOURCE_ID +
                                          "\",\"data\":[]}"), 400, "version 2");
    _assertError (aService.ingest (TOKEN, "{\"version\":1,\"sourceid\":\"" + SOURCE_ID + "\"}"), 400, "seatid");
    _assertError (aService.ingest (TOKEN,
                                   "{\"version\":1,\"seatid\":\"POP999999\",\"sourceid\":\"" +
                                          SOURCE_ID +
                                          "\",\"data\":[]}"), 400, "is not the Seat ID");
    _assertError (aService.ingest (TOKEN,
                                   "{\"version\":1,\"seatid\":\"" +
                                          SEAT_ID +
                                          "\",\"sourceid\":\"" +
                                          SOURCE_ID +
                                          "\",\"data\":[]}"), 400, "non-empty array");

    // Item IDs must be unique within the envelope (limit of PeppolReportingEnvelope)
    final String sItem = PeppolReportingEnvelopeJsonHelper.toJson (_item ("d1", EXCHANGE_DT)).getAsJsonString ();
    _assertError (aService.ingest (TOKEN,
                                   "{\"version\":1,\"seatid\":\"" +
                                          SEAT_ID.toLowerCase () +
                                          "\",\"sourceid\":\"" +
                                          SOURCE_ID +
                                          "\",\"data\":[" +
                                          sItem +
                                          "," +
                                          sItem +
                                          "]}"), 400, "more than once");
    assertTrue (s_aTestDB.getDatabase ().getItemMgr ().getAllItems (SOURCE_ID, List.of ("d1")).isEmpty ());
  }

  @Test
  public void testRejectedItems ()
  {
    final IngestService aService = _createService ();
    final long nBefore = s_aTestDB.getDatabase ().getItemMgr ().getItemCount (SOURCE_ID);

    // Another reporting service provider
    final PeppolReportingItem aForeign = PeppolReportingItem.builder ()
                                                            .exchangeDateTime (EXCHANGE_DT)
                                                            .direction (EReportingDirection.SENDING)
                                                            .c2ID ("POP000999")
                                                            .c3ID ("PDE000001")
                                                            .docTypeIDScheme ("busdox-docid-qns")
                                                            .docTypeIDValue (TestItems.createItem (EXCHANGE_DT)
                                                                                      .getDocTypeIDValue ())
                                                            .processIDScheme ("cenbii-procid-ubl")
                                                            .processIDValue ("urn:fdc:peppol.eu:2017:poacc:billing:01:1.0")
                                                            .transportProtocol ("peppol-transport-as4-v2_0")
                                                            .c1CountryCode ("AT")
                                                            .endUserID ("9915:enduser")
                                                            .build ();
    IngestResult aResult = aService.ingest (TOKEN,
                                            _envelope (SOURCE_ID,
                                                       _item ("r1", EXCHANGE_DT),
                                                       new PeppolReportingItemWithID ("r2", aForeign)));
    assertEquals (400, aResult.getStatusCode ());
    PeppolReportingSubmissionResponse aResponse = _response (aResult);
    assertEquals (0, aResponse.getAcceptedCount ());
    assertEquals (1, aResponse.getAllRejectedItems ().size ());
    assertEquals ("r2", aResponse.getAllRejectedItems ().getFirstOrNull ().getItemID ());
    assertTrue (aResponse.getAllRejectedItems ().getFirstOrNull ().getReason ().contains ("POP000999"));

    // Incomplete item (invalid country code) and unparsable date
    aResult = aService.ingest (TOKEN, _envelopeWithItemField ("r3", "c1cc", "Austria"));
    assertEquals (400, aResult.getStatusCode ());
    aResponse = _response (aResult);
    assertEquals ("r3", aResponse.getAllRejectedItems ().getFirstOrNull ().getItemID ());

    aResult = aService.ingest (TOKEN, _envelopeWithItemField ("r4", "exchangedt", "yesterday"));
    assertEquals (400, aResult.getStatusCode ());
    assertEquals ("r4", _response (aResult).getAllRejectedItems ().getFirstOrNull ().getItemID ());

    // Nothing stored
    assertEquals (nBefore, s_aTestDB.getDatabase ().getItemMgr ().getItemCount (SOURCE_ID));
  }

  @Test
  public void testDatabaseFailureIs503 ()
  {
    final IItemManager aFailing = new IItemManager ()
    {
      public StoreItemsResult storeItems (final String sSourceID, final List <CollectorItem> aItems)
      {
        return null;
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
        throw new UnsupportedOperationException ();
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
        throw new UnsupportedOperationException ();
      }
    };
    final IngestService aService = new IngestService (s_aTestDB.getDatabase ().getSourceMgr (),
                                                      aFailing,
                                                      s_aTestDB.getDatabase ().getRunMgr (),
                                                      SEAT_ID);
    final IngestResult aResult = aService.ingest (TOKEN, _envelope (SOURCE_ID, _item ("f1", EXCHANGE_DT)));
    assertEquals (503, aResult.getStatusCode ());
    assertNull (aResult.getJsonBody ());
  }

  @Test
  public void testDifferingFieldNames ()
  {
    final PeppolReportingItem aItem = TestItems.createItem (EXCHANGE_DT);
    assertTrue (IngestService.getDifferingFieldNames (aItem, aItem).isEmpty ());
    // Stored with millisecond precision
    assertTrue (IngestService.getDifferingFieldNames (aItem, TestItems.createItem (EXCHANGE_DT.plusNanos (999)))
                             .isEmpty ());
    // Same instant in another offset
    assertTrue (IngestService.getDifferingFieldNames (aItem,
                                                      TestItems.createItem (EXCHANGE_DT.withOffsetSameInstant (ZoneOffset.ofHours (2))))
                             .isEmpty ());

    final PeppolReportingItem aOther = PeppolReportingItem.builder ()
                                                          .exchangeDateTime (EXCHANGE_DT)
                                                          .direction (EReportingDirection.SENDING)
                                                          .c2ID (aItem.getC2ID ())
                                                          .c3ID ("PDE000002")
                                                          .docTypeIDScheme (aItem.getDocTypeIDScheme ())
                                                          .docTypeIDValue (aItem.getDocTypeIDValue ())
                                                          .processIDScheme (aItem.getProcessIDScheme ())
                                                          .processIDValue (aItem.getProcessIDValue ())
                                                          .transportProtocol (aItem.getTransportProtocol ())
                                                          .c1CountryCode ("DE")
                                                          .endUserID ("9915:other")
                                                          .build ();
    final ICommonsList <String> aDiffs = IngestService.getDifferingFieldNames (aItem, aOther);
    assertEquals (List.of ("c3id", "c1cc", "enduserid"), aDiffs);
  }

  @Test
  public void testNotifications ()
  {
    // The current month: its deadline is always ahead
    final OffsetDateTime aNow = OffsetDateTime.now (ZoneOffset.UTC);
    final YearMonth aPeriod = YearMonth.from (aNow);
    final String sRun = "tsr10 " + aPeriod + " 1";
    final IRunManager aRunMgr = s_aTestDB.getDatabase ().getRunMgr ();
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      _assertAccepted (_createService ().ingest (TOKEN, _envelope (SOURCE_ID, _item ("notify-1", aNow))), 1, 0);
      assertEquals ("[onEnvelopeStored " + SOURCE_ID + " 1 0 0]", aHandler.getEvents ().toString ());

      // The report of the period is created: new items are late
      assertTrue (aRunMgr.createRunIfAbsent (aPeriod, EPeppolReportType.TSR_V10, 1, false, "admin").isChanged ());
      final CollectorRun aRun = aRunMgr.claimNextDueRun ("instance-a", Duration.ofMinutes (5), EnumSet.of (ERunState.PLANNED));
      assertNotNull (aRun);
      assertTrue (aRunMgr.setReportStored (aRun.getRunID (), "instance-a", ERunState.CREATED, "r1", 1, aNow, null)
                         .isChanged ());

      // One duplicate, two new items
      _assertAccepted (_createService ().ingest (TOKEN,
                                                 _envelope (SOURCE_ID,
                                                            _item ("notify-1", aNow),
                                                            _item ("notify-2", aNow),
                                                            _item ("notify-3", aNow))),
                       2,
                       1);
      assertEquals ("[onEnvelopeStored " + SOURCE_ID + " 1 0 0, onEnvelopeStored " + SOURCE_ID + " 2 1 0]",
                    aHandler.getEvents ("onEnvelopeStored").toString ());
      assertEquals ("[onLateItems " + sRun + " " + SOURCE_ID + " 2]", aHandler.getEvents ("onLateItems").toString ());
    }
  }
}
