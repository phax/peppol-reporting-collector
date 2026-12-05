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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.config.Config;
import com.helger.config.IConfig;
import com.helger.config.source.MultiConfigurationValueProvider;
import com.helger.config.source.appl.ConfigurationSourceFunction;
import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.PeppolReportingItemWithID;
import com.helger.peppol.reporting.api.backend.PeppolReportingBackendException;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelope;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelopeJsonHelper;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponse;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponseJsonHelper;
import com.helger.peppol.reporting.backend.httpclient.PeppolReportingBackendHttpClient;
import com.helger.peppol.reporting.backend.httpclient.PeppolReportingBackendHttpClientSPI;
import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.jdbc.CollectorJdbcConfiguration;
import com.helger.peppol.reportingcollector.db.jdbc.TestItems;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;
import com.helger.peppol.reportingcollector.servlet.AbstractWebAppTest;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * End-to-end test of the ingest API with the real client of peppol-reporting
 * (<code>PeppolReportingBackendHttpClient</code>) against the running web application (phase 3 of
 * the implementation plan).
 *
 * @author Philip Helger
 */
public final class IngestEndToEndTest extends AbstractWebAppTest
{
  private static final OffsetDateTime EXCHANGE_DT = OffsetDateTime.of (2026, 11, 20, 9, 30, 0, 0, ZoneOffset.UTC);

  private String m_sSourceID;
  private String m_sToken;
  private ListAppender <ILoggingEvent> m_aLogAppender;

  @BeforeEach
  public void createSource ()
  {
    // A new source per test, so that the tests are independent of each other
    m_sSourceID = "e2e-" + SourceTokenHelper.createToken ().substring (0, 12);
    m_sToken = SourceTokenHelper.createToken ();
    assertNotNull (CollectorDBManager.getSourceMgr ()
                                     .createSource (m_sSourceID,
                                                    "End-to-end",
                                                    SourceTokenHelper.getTokenHash (m_sToken)));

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

  private String _url (final String sPath)
  {
    return "http://localhost:" + getPort () + sPath;
  }

  private PeppolReportingBackendHttpClient _createClient (final String sToken,
                                                          final String sSourceID,
                                                          final int nMaxAttempts) throws PeppolReportingBackendException
  {
    final ICommonsMap <String, String> aValues = new CommonsHashMap <> ();
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_URL,
                 _url (IngestController.PATH));
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_TOKEN, sToken);
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_SEATID, SEAT_ID);
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_SOURCEID, sSourceID);
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_RETRY_MAXATTEMPTS,
                 Integer.toString (nMaxAttempts));
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_RETRY_INITIALDELAY, "10ms");
    aValues.put (PeppolReportingBackendHttpClientSPI.CONFIG_PEPPOL_REPORTING_HTTPCLIENT_RETRY_MAXDELAY, "20ms");
    final MultiConfigurationValueProvider aVP = new MultiConfigurationValueProvider ();
    aVP.addConfigurationSource (new ConfigurationSourceFunction (aValues::get));
    final IConfig aConfig = Config.create (aVP).setReplaceVariables (false);
    return new PeppolReportingBackendHttpClientSPI ().createBackend (aConfig);
  }

  private static PeppolReportingItemWithID _item (final String sItemID, final OffsetDateTime aExchangeDT)
  {
    return new PeppolReportingItemWithID (sItemID, TestItems.createItem (aExchangeDT));
  }

  private HttpResponse <String> _postRaw (final String sToken,
                                          final String sContentType,
                                          final String sBody) throws Exception
  {
    final HttpRequest aRequest = HttpRequest.newBuilder (URI.create (_url (IngestController.PATH)))
                                            .header (IngestController.HEADER_X_TOKEN, sToken)
                                            .header ("Content-Type", sContentType)
                                            .POST (HttpRequest.BodyPublishers.ofString (sBody))
                                            .build ();
    return HttpClient.newHttpClient ().send (aRequest, HttpResponse.BodyHandlers.ofString ());
  }

  private static void _executeSQL (final String sSQL) throws SQLException
  {
    final CollectorJdbcConfiguration aJdbcConfig = new CollectorJdbcConfiguration (CollectorConfig.getConfig ());
    try (final Connection aConnection = DriverManager.getConnection (aJdbcConfig.getJdbcUrl (),
                                                                     aJdbcConfig.getJdbcUser (),
                                                                     aJdbcConfig.getJdbcPassword ());
         final Statement aStatement = aConnection.createStatement ())
    {
      aStatement.execute (sSQL);
    }
  }

  @Test
  public void testAcceptAndDuplicates () throws Exception
  {
    final IItemManager aItemMgr = CollectorDBManager.getItemMgr ();
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken, m_sSourceID, 1))
    {
      aClient.storeReportingItems (List.of (_item ("i1", EXCHANGE_DT),
                                            _item ("i2", EXCHANGE_DT),
                                            _item ("i3", EXCHANGE_DT)));
      assertEquals (3, aItemMgr.getItemCount (m_sSourceID));
      assertNotNull (CollectorDBManager.getSourceMgr ().getSourceOfID (m_sSourceID).getLastSubmissionDT ());

      // Identical retry
      aClient.storeReportingItems (List.of (_item ("i1", EXCHANGE_DT)));
      assertEquals (3, aItemMgr.getItemCount (m_sSourceID));
      assertTrue (_hasWarning ("sent the item 'i1' again - identical content"));

      // Same item ID, different content: the first version is kept
      aClient.storeReportingItems (List.of (_item ("i2", EXCHANGE_DT.plusDays (2)), _item ("i4", EXCHANGE_DT)));
      assertEquals (4, aItemMgr.getItemCount (m_sSourceID));
      assertTrue (_hasWarning ("sent the item 'i2' again with different content in the fields exchangedt"));
      assertEquals (EXCHANGE_DT,
                    aItemMgr.getAllItems (m_sSourceID, List.of ("i2")).get ("i2").getItem ().getExchangeDTUTC ());
    }
  }

  @Test
  public void testSkippedAndRejected () throws Exception
  {
    // The client skips ineligible items itself, so they are sent directly
    final PeppolReportingItem aTSR = PeppolReportingItem.builder ()
                                                        .exchangeDateTime (EXCHANGE_DT)
                                                        .direction (EReportingDirection.SENDING)
                                                        .c2ID (SEAT_ID)
                                                        .c3ID ("POP000360")
                                                        .docTypeIDScheme ("busdox-docid-qns")
                                                        .docTypeIDValue ("urn:fdc:peppol:transaction-statistics-report:1.0::TransactionStatisticsReport##urn:fdc:peppol.eu:edec:trns:transaction-statistics-reporting:1.0::1.0")
                                                        .processIDScheme ("cenbii-procid-ubl")
                                                        .processIDValue ("urn:fdc:peppol.eu:edec:bis:reporting:1.0")
                                                        .transportProtocol ("peppol-transport-as4-v2_0")
                                                        .c1CountryCode ("AT")
                                                        .endUserID ("9915:enduser")
                                                        .build ();
    HttpResponse <String> aResponse = _postRaw (m_sToken,
                                                "application/json",
                                                PeppolReportingEnvelopeJsonHelper.toJsonString (new PeppolReportingEnvelope (SEAT_ID,
                                                                                                                             m_sSourceID,
                                                                                                                             List.of (new PeppolReportingItemWithID ("tsr1",
                                                                                                                                                                     aTSR),
                                                                                                                                      _item ("k1",
                                                                                                                                             EXCHANGE_DT)))));
    assertEquals (200, aResponse.statusCode (), aResponse.body ());
    PeppolReportingSubmissionResponse aResult = PeppolReportingSubmissionResponseJsonHelper.toDomain (aResponse.body ());
    assertEquals (1, aResult.getAcceptedCount ());
    assertEquals (0, aResult.getDuplicateCount ());
    assertEquals (1, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
    assertTrue (_hasWarning ("Skipping the item 'tsr1'"));

    // An item of another reporting service provider rejects the whole envelope
    final PeppolReportingItem aForeign = PeppolReportingItem.builder ()
                                                            .exchangeDateTime (EXCHANGE_DT)
                                                            .direction (EReportingDirection.RECEIVING)
                                                            .c2ID ("PDE000001")
                                                            .c3ID ("POP000999")
                                                            .docTypeIDScheme ("busdox-docid-qns")
                                                            .docTypeIDValue (TestItems.createItem (EXCHANGE_DT)
                                                                                      .getDocTypeIDValue ())
                                                            .processIDScheme ("cenbii-procid-ubl")
                                                            .processIDValue ("urn:fdc:peppol.eu:2017:poacc:billing:01:1.0")
                                                            .transportProtocol ("peppol-transport-as4-v2_0")
                                                            .c1CountryCode ("DE")
                                                            .c4CountryCode ("AT")
                                                            .endUserID ("9915:receiver")
                                                            .build ();
    aResponse = _postRaw (m_sToken,
                          "application/json",
                          PeppolReportingEnvelopeJsonHelper.toJsonString (new PeppolReportingEnvelope (SEAT_ID,
                                                                                                       m_sSourceID,
                                                                                                       List.of (_item ("k2",
                                                                                                                       EXCHANGE_DT),
                                                                                                                new PeppolReportingItemWithID ("k3",
                                                                                                                                               aForeign)))));
    assertEquals (400, aResponse.statusCode (), aResponse.body ());
    aResult = PeppolReportingSubmissionResponseJsonHelper.toDomain (aResponse.body ());
    assertEquals (1, aResult.getAllRejectedItems ().size ());
    assertEquals ("k3", aResult.getAllRejectedItems ().getFirstOrNull ().getItemID ());
    assertEquals (1, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
  }

  @Test
  public void testAuthenticationErrorsAreNotRetried () throws Exception
  {
    // 401: wrong token
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken + "x", m_sSourceID, 3))
    {
      final PeppolReportingBackendException ex = assertThrows (PeppolReportingBackendException.class,
                                                               () -> aClient.storeReportingItems (List.of (_item ("x1",
                                                                                                                  EXCHANGE_DT))));
      assertTrue (ex.getMessage ().contains ("unexpected HTTP status code 401"), ex.getMessage ());
    }

    // 401: disabled source
    assertTrue (CollectorDBManager.getSourceMgr ().updateSource (m_sSourceID, "End-to-end", false).isChanged ());
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken, m_sSourceID, 3))
    {
      final PeppolReportingBackendException ex = assertThrows (PeppolReportingBackendException.class,
                                                               () -> aClient.storeReportingItems (List.of (_item ("x1",
                                                                                                                  EXCHANGE_DT))));
      assertTrue (ex.getMessage ().contains ("unexpected HTTP status code 401"), ex.getMessage ());
    }
    assertTrue (CollectorDBManager.getSourceMgr ().updateSource (m_sSourceID, "End-to-end", true).isChanged ());

    // 403: the token of this source for another source ID
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken, m_sSourceID + "-other", 3))
    {
      final PeppolReportingBackendException ex = assertThrows (PeppolReportingBackendException.class,
                                                               () -> aClient.storeReportingItems (List.of (_item ("x1",
                                                                                                                  EXCHANGE_DT))));
      assertTrue (ex.getMessage ().contains ("unexpected HTTP status code 403"), ex.getMessage ());
    }
    assertEquals (0, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
  }

  @Test
  public void testDatabaseFailureIsRetried () throws Exception
  {
    // Make every insert into the item table fail, without touching the existing rows
    final String sTable = new CollectorJdbcConfiguration (CollectorConfig.getConfig ()).getJdbcSchema () + ".rc_item";
    _executeSQL ("ALTER TABLE " + sTable + " ADD CONSTRAINT ck_e2e_block CHECK (false) NOT VALID");
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken, m_sSourceID, 2))
    {
      final PeppolReportingBackendException ex = assertThrows (PeppolReportingBackendException.class,
                                                               () -> aClient.storeReportingItems (List.of (_item ("db1",
                                                                                                                  EXCHANGE_DT))));
      assertTrue (ex.getMessage ().contains ("HTTP status code 503 - giving up after 2 attempts"), ex.getMessage ());
    }
    finally
    {
      _executeSQL ("ALTER TABLE " + sTable + " DROP CONSTRAINT ck_e2e_block");
    }

    // Works again
    try (final PeppolReportingBackendHttpClient aClient = _createClient (m_sToken, m_sSourceID, 2))
    {
      aClient.storeReportingItems (List.of (_item ("db1", EXCHANGE_DT)));
    }
    assertEquals (1, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
  }

  @Test
  public void testParallelDuplicateSubmissionsStoreOneRow () throws Exception
  {
    final int nRounds = 20;
    final ExecutorService aExecutor = Executors.newFixedThreadPool (2);
    try (final PeppolReportingBackendHttpClient aClient1 = _createClient (m_sToken, m_sSourceID, 1);
         final PeppolReportingBackendHttpClient aClient2 = _createClient (m_sToken, m_sSourceID, 1))
    {
      for (int nRound = 0; nRound < nRounds; ++nRound)
      {
        final List <PeppolReportingItemWithID> aItems = List.of (_item ("p" + nRound, EXCHANGE_DT));
        final CountDownLatch aStart = new CountDownLatch (1);
        final List <Future <?>> aFutures = new ArrayList <> ();
        for (final PeppolReportingBackendHttpClient aClient : List.of (aClient1, aClient2))
          aFutures.add (aExecutor.submit (() -> {
            aStart.await ();
            aClient.storeReportingItems (aItems);
            return null;
          }));
        aStart.countDown ();
        for (final Future <?> aFuture : aFutures)
          aFuture.get ();
      }
    }
    finally
    {
      aExecutor.shutdown ();
    }
    assertEquals (nRounds, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
  }

  @Test
  public void testTransportErrors () throws Exception
  {
    final String sEnvelope = PeppolReportingEnvelopeJsonHelper.toJsonString (new PeppolReportingEnvelope (SEAT_ID,
                                                                                                          m_sSourceID,
                                                                                                          List.of (_item ("h1",
                                                                                                                          EXCHANGE_DT))));
    // Not JSON
    assertEquals (415, _postRaw (m_sToken, "text/plain", sEnvelope).statusCode ());

    // Wrong method: plain status code, no redirect to the error page of the UI
    final HttpResponse <String> aGet = get (createClient (), IngestController.PATH);
    assertEquals (405, aGet.statusCode ());
    assertEquals ("POST", aGet.headers ().firstValue ("Allow").orElse (null));

    // Larger than the limit of 1 MB
    final StringBuilder aLarge = new StringBuilder (sEnvelope);
    while (aLarge.length () <= 1024 * 1024)
      aLarge.append (' ');
    assertEquals (413, _postRaw (m_sToken, "application/json", aLarge.toString ()).statusCode ());

    // Charset parameter is fine
    assertEquals (200, _postRaw (m_sToken, "application/json; charset=UTF-8", sEnvelope).statusCode ());
    assertEquals (1, CollectorDBManager.getItemMgr ().getItemCount (m_sSourceID));
  }

  @Test
  public void testOpenApiDescription () throws Exception
  {
    final HttpClient aClient = createClient ();
    final HttpResponse <String> aJson = get (aClient, "/openapi/v3/api-docs");
    assertEquals (200, aJson.statusCode ());
    assertTrue (aJson.body ().contains ("\"" + IngestController.PATH + "\""), aJson.body ());
    assertTrue (aJson.body ().contains ("\"version\":\"" + CCollectorVersion.BUILD_VERSION + "\""), aJson.body ());
    assertTrue (aJson.body ().contains ("X-Token"), aJson.body ());

    final HttpResponse <String> aYaml = get (aClient, "/openapi/v3/api-docs.yaml");
    assertEquals (200, aYaml.statusCode ());
    assertTrue (aYaml.body ().contains (IngestController.PATH + ":"), aYaml.body ());
  }
}
