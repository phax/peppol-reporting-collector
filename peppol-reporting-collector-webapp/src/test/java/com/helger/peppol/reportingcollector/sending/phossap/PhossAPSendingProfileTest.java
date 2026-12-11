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
package com.helger.peppol.reportingcollector.sending.phossap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.time.YearMonth;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.base.state.ESuccess;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.config.fallback.ConfigWithFallback;
import com.helger.config.fallback.IConfigWithFallback;
import com.helger.config.source.MultiConfigurationValueProvider;
import com.helger.config.source.appl.ConfigurationSourceFunction;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportSendingResult;
import com.helger.peppol.reportingcollector.api.sending.ReportToSend;
import com.helger.peppol.reportingcollector.sending.ReportSendingParties;
import com.helger.peppolid.factory.PeppolIdentifierFactory;
import com.helger.peppolid.peppol.doctype.EPredefinedDocumentTypeIdentifier;
import com.helger.peppolid.peppol.process.EPredefinedProcessIdentifier;

/**
 * Test class for class {@link PhossAPSendingProfile}, against {@link FakePhossAP}.
 *
 * @author Philip Helger
 */
public final class PhossAPSendingProfileTest
{
  private static final String PREFIX = "peppol.collector.sending.phoss-ap.";
  private static final String XML = "<TransactionStatisticsReport xmlns=\"urn:fdc:peppol:transaction-statistics-report:1.0\"/>";

  private FakePhossAP m_aAP;

  @BeforeEach
  public void beforeEach () throws Exception
  {
    m_aAP = new FakePhossAP ();
  }

  @AfterEach
  public void afterEach ()
  {
    m_aAP.close ();
  }

  private static IConfigWithFallback _config (final Map <String, String> aValues)
  {
    final MultiConfigurationValueProvider aVP = new MultiConfigurationValueProvider ();
    aVP.addConfigurationSource (new ConfigurationSourceFunction (aValues::get));
    return new ConfigWithFallback (aVP);
  }

  private static PhossAPSendingProfile _profile (final Map <String, String> aValues)
  {
    final PhossAPSendingProfile ret = new PhossAPSendingProfile ();
    assertEquals (ESuccess.SUCCESS, ret.initFromConfiguration (_config (aValues), PREFIX));
    return ret;
  }

  private static ReportToSend _report (final String sMessageID)
  {
    return ReportToSend.builder ()
                       .messageID (sMessageID)
                       .reportTypeID (ReportToSend.REPORT_TYPE_ID_TSR_V10)
                       .period (YearMonth.of (2026, 11))
                       .generation (1)
                       .senderID (ReportSendingParties.getSenderIDFromSeatID ("POP000123"))
                       .receiverID (PeppolIdentifierFactory.INSTANCE.createParticipantIdentifierWithDefaultScheme ("9915:helger"))
                       .docTypeID (EPredefinedDocumentTypeIdentifier.TRANSACTIONSTATISTICSREPORT_FDC_PEPPOL_EU_EDEC_TRNS_TRANSACTION_STATISTICS_REPORTING_1_0)
                       .processID (EPredefinedProcessIdentifier.urn_fdc_peppol_eu_edec_bis_reporting_1_0)
                       .c1CountryCode ("AT")
                       .reportXML (XML)
                       .build ();
  }

  @Test
  public void testInitRefusesMissingValues ()
  {
    final PhossAPSendingProfile aProfile = new PhossAPSendingProfile ();
    assertEquals (ESuccess.FAILURE, aProfile.initFromConfiguration (_config (new CommonsHashMap <> ()), PREFIX));

    final Map <String, String> aValues = m_aAP.getConfig (PREFIX);
    aValues.remove (PREFIX + "token");
    assertEquals (ESuccess.FAILURE, aProfile.initFromConfiguration (_config (aValues), PREFIX));

    aValues.put (PREFIX + "token", "x");
    aValues.put (PREFIX + "url", "no url");
    assertEquals (ESuccess.FAILURE, aProfile.initFromConfiguration (_config (aValues), PREFIX));
  }

  @Test
  public void testSubmitSuccess ()
  {
    final PhossAPSendingProfile aProfile = _profile (m_aAP.getConfig (PREFIX));
    assertTrue (aProfile.isStatusQuerySupported ());

    final ReportSendingResult aResult = aProfile.sendReport (_report ("msg-1"));
    assertTrue (aResult.isHandedOver ());
    assertEquals ("{\"phase4Version\":\"4.0.0\",\"overallSuccess\":true}", aResult.getSendingReport ());
    assertNull (aResult.getErrorText ());

    assertEquals (1, m_aAP.getAllRequests ().size ());
    final FakePhossAP.Request aRequest = m_aAP.getAllRequests ().getFirstOrNull ();
    assertEquals ("POST", aRequest.method ());
    // Each identifier is one encoded path segment; the trailing slash of the URL is removed
    assertEquals ("/api/outbound/submit/iso6523-actorid-upis%3A%3A0242%3A000123/iso6523-actorid-upis%3A%3A9915%3Ahelger/" +
                  "busdox-docid-qns%3A%3Aurn%3Afdc%3Apeppol%3Atransaction-statistics-report%3A1.0%3A%3ATransactionStatisticsReport%23%23urn%3Afdc%3Apeppol.eu%3Aedec%3Atrns%3Atransaction-statistics-reporting%3A1.0%3A%3A1.0/" +
                  "cenbii-procid-ubl%3A%3Aurn%3Afdc%3Apeppol.eu%3Aedec%3Abis%3Areporting%3A1.0/AT" +
                  "?sbdhInstanceID=msg-1&custom1=peppol-reporting-collector",
                  aRequest.uri ());
    assertEquals (FakePhossAP.TOKEN, aRequest.token ());
    assertEquals ("application/xml; charset=UTF-8", aRequest.contentType ());
    assertEquals (XML, aRequest.body ());
  }

  @Test
  public void testSubmitStoredButSendingFailed ()
  {
    final PhossAPSendingProfile aProfile = _profile (m_aAP.getConfig (PREFIX));
    m_aAP.setSubmitAnswer (422, "{\"phase4Version\":\"4.0.0\",\"overallSuccess\":false}");
    final ReportSendingResult aResult = aProfile.sendReport (_report ("msg-2"));
    // The AP keeps the transaction and retries
    assertTrue (aResult.isHandedOver ());
    assertEquals (EReportDeliveryStatus.IN_PROGRESS, aProfile.queryDeliveryStatus ("msg-2").getStatus ());
  }

  @Test
  public void testSubmitNotAccepted ()
  {
    final PhossAPSendingProfile aProfile = _profile (m_aAP.getConfig (PREFIX));
    m_aAP.setSubmitAnswer (422, "{\"errorMessage\":\"Failed to store the document to disk\"}");
    ReportSendingResult aResult = aProfile.sendReport (_report ("msg-3"));
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The phoss AP did not accept the report (HTTP 422): {\"errorMessage\":\"Failed to store the document to disk\"}",
                  aResult.getErrorText ());
    assertNull (aResult.getSendingReport ());

    m_aAP.setSubmitAnswer (404, "");
    aResult = aProfile.sendReport (_report ("msg-3"));
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The phoss AP answered HTTP 404: (empty body)", aResult.getErrorText ());

    m_aAP.setSubmitAnswer (500, "x".repeat (1000));
    aResult = aProfile.sendReport (_report ("msg-3"));
    assertEquals ("The phoss AP answered HTTP 500: " + "x".repeat (PhossAPSendingProfile.MAX_ERROR_BODY_LENGTH) + "...",
                  aResult.getErrorText ());
  }

  @Test
  public void testWrongToken ()
  {
    final Map <String, String> aValues = m_aAP.getConfig (PREFIX);
    aValues.put (PREFIX + "token", "wrong");
    final PhossAPSendingProfile aProfile = _profile (aValues);
    final ReportSendingResult aResult = aProfile.sendReport (_report ("msg-4"));
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The phoss AP answered HTTP 401: (empty body)", aResult.getErrorText ());
    // The token is never part of the text
    assertFalse (aResult.getErrorText ().contains ("wrong"));
    assertNull (aProfile.queryDeliveryStatus ("msg-4"));
  }

  @Test
  public void testNotReachable () throws Exception
  {
    final int nFreePort;
    try (final ServerSocket aSocket = new ServerSocket (0))
    {
      nFreePort = aSocket.getLocalPort ();
    }
    final Map <String, String> aValues = m_aAP.getConfig (PREFIX);
    aValues.put (PREFIX + "url", "http://localhost:" + nFreePort);
    final PhossAPSendingProfile aProfile = _profile (aValues);
    final ReportSendingResult aResult = aProfile.sendReport (_report ("msg-5"));
    assertFalse (aResult.isHandedOver ());
    assertTrue (aResult.getErrorText ().startsWith ("The phoss AP could not be reached or did not answer: "),
                aResult.getErrorText ());
    assertNull (aProfile.queryDeliveryStatus ("msg-5"));
  }

  @Test
  public void testStatusQuery ()
  {
    final PhossAPSendingProfile aProfile = _profile (m_aAP.getConfig (PREFIX));
    assertTrue (aProfile.sendReport (_report ("msg-6")).isHandedOver ());

    ReportDeliveryStatus aStatus = aProfile.queryDeliveryStatus ("msg-6");
    assertNotNull (aStatus);
    assertEquals (EReportDeliveryStatus.SENT, aStatus.getStatus ());
    assertEquals ("sent", aStatus.getRawValue ());
    assertEquals ("/api/outbound/status/msg-6?includeArchive=true", m_aAP.getAllRequests ().getLastOrNull ().uri ());
    assertEquals ("GET", m_aAP.getAllRequests ().getLastOrNull ().method ());

    m_aAP.setTransactionStatus ("msg-6", "permanently_failed");
    aStatus = aProfile.queryDeliveryStatus ("msg-6");
    assertEquals (EReportDeliveryStatus.FAILED, aStatus.getStatus ());
    assertEquals ("permanently_failed", aStatus.getRawValue ());

    m_aAP.setTransactionStatus ("msg-6", "something-new");
    aStatus = aProfile.queryDeliveryStatus ("msg-6");
    assertEquals (EReportDeliveryStatus.UNKNOWN, aStatus.getStatus ());
    assertEquals ("something-new", aStatus.getRawValue ());

    // Unknown at the AP
    aStatus = aProfile.queryDeliveryStatus ("msg-unknown");
    assertEquals (EReportDeliveryStatus.UNKNOWN, aStatus.getStatus ());
    assertNull (aStatus.getRawValue ());

    // The query fails
    m_aAP.setStatusCode (500);
    assertNull (aProfile.queryDeliveryStatus ("msg-6"));
  }

  @Test
  public void testMappedStatus ()
  {
    assertEquals (EReportDeliveryStatus.SENT, PhossAPSendingProfile.getMappedStatus ("sent"));
    assertEquals (EReportDeliveryStatus.FAILED, PhossAPSendingProfile.getMappedStatus ("rejected"));
    assertEquals (EReportDeliveryStatus.FAILED, PhossAPSendingProfile.getMappedStatus ("permanently_failed"));
    for (final String s : new String [] { "pending", "sending", "failed", "recovering" })
      assertEquals (EReportDeliveryStatus.IN_PROGRESS, PhossAPSendingProfile.getMappedStatus (s));
    assertEquals (EReportDeliveryStatus.UNKNOWN, PhossAPSendingProfile.getMappedStatus (null));
    assertEquals (EReportDeliveryStatus.UNKNOWN, PhossAPSendingProfile.getMappedStatus ("SENT"));
  }

  @Test
  public void testIsSendingReport ()
  {
    assertTrue (PhossAPSendingProfile.isSendingReport ("{\"phase4Version\":\"4.0.0\"}"));
    assertFalse (PhossAPSendingProfile.isSendingReport ("{\"errorMessage\":\"x\"}"));
    assertFalse (PhossAPSendingProfile.isSendingReport ("\"error\""));
    assertFalse (PhossAPSendingProfile.isSendingReport (""));
    assertFalse (PhossAPSendingProfile.isSendingReport ("<html/>"));
  }
}
