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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.function.Function;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.annotation.Nonempty;
import com.helger.base.state.ESuccess;
import com.helger.collection.commons.ICommonsList;
import com.helger.config.fallback.IConfigWithFallback;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportSendingResult;
import com.helger.peppol.reportingcollector.api.sending.ReportToSend;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingcollector.sending.ReportSendingParties;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.domain.PeppolReportData;
import com.helger.peppol.reportingsupport.domain.PeppolReportSendingReportInfo;
import com.helger.peppol.reportingsupport.sql.PeppolReportStorageSQL;
import com.helger.peppolid.factory.PeppolIdentifierFactory;
import com.helger.peppolid.peppol.doctype.EPredefinedDocumentTypeIdentifier;
import com.helger.peppolid.peppol.process.EPredefinedProcessIdentifier;

/**
 * Test class for class {@link ReportHandOver}: the callback adapter between
 * <code>PeppolReportingSupport</code> and the sending profile, with the real report storage.
 *
 * @author Philip Helger
 */
public final class ReportHandOverTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final String XML = "<EndUserStatisticsReport xmlns=\"urn:fdc:peppol:end-user-statistics-report:1.1\"/>";

  /**
   * A sending profile whose outcome is set by the test.
   */
  private static final class TestProfile implements IReportSendingProfile
  {
    private Function <ReportToSend, ReportSendingResult> m_aSend;
    private ReportToSend m_aLastReport;

    @NonNull
    public ESuccess initFromConfiguration (@NonNull final IConfigWithFallback aConfig,
                                           @NonNull @Nonempty final String sKeyPrefix)
    {
      return ESuccess.SUCCESS;
    }

    @NonNull
    public ReportSendingResult sendReport (@NonNull final ReportToSend aReport)
    {
      m_aLastReport = aReport;
      return m_aSend.apply (aReport);
    }

    public boolean isStatusQuerySupported ()
    {
      return true;
    }

    @Nullable
    public ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty final String sMessageID)
    {
      throw new IllegalStateException ("Query failed");
    }
  }

  private TestDatabase m_aTestDB;
  private PeppolReportStorageSQL m_aStorage;
  private TestProfile m_aProfile;
  private ReportHandOver m_aHandOver;
  private CollectorRun m_aRun;

  @BeforeEach
  public void beforeEach ()
  {
    m_aTestDB = new TestDatabase (Clock.systemUTC ());
    m_aStorage = m_aTestDB.getDatabase ().getReportStorage ();
    m_aProfile = new TestProfile ();
    m_aHandOver = new ReportHandOver (m_aStorage,
                                      m_aStorage,
                                      "test",
                                      m_aProfile,
                                      new ReportSendingParties (ReportSendingParties.getSenderIDFromSeatID ("POP000123"),
                                                                PeppolIdentifierFactory.INSTANCE.createParticipantIdentifierWithDefaultScheme ("9915:helger"),
                                                                "AT"));

    final String sReportID = m_aStorage.storePeppolReport (new PeppolReportData (EPeppolReportType.EUSR_V11,
                                                                                 PERIOD,
                                                                                 LocalDateTime.now (Clock.systemUTC ()),
                                                                                 XML,
                                                                                 true));
    assertNotNull (sReportID);
    final IRunManager aRunMgr = m_aTestDB.getDatabase ().getRunMgr ();
    assertTrue (aRunMgr.createRunIfAbsent (PERIOD, EPeppolReportType.EUSR_V11, 2, false, "admin").isChanged ());
    final CollectorRun aClaimed = aRunMgr.claimNextDueRun ("i", Duration.ofMinutes (1), EnumSet.of (ERunState.PLANNED));
    assertTrue (aRunMgr.setReportStored (aClaimed.getRunID (), "i", ERunState.CREATED, sReportID, 0, null, null)
                       .isChanged ());
    m_aRun = aRunMgr.getRunOfID (aClaimed.getRunID ());
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  private ICommonsList <PeppolReportSendingReportInfo> _getAllSendingReports ()
  {
    return m_aStorage.getAllPeppolReportingSendingReports (PERIOD, EPeppolReportType.EUSR_V11);
  }

  @Test
  public void testHandedOver ()
  {
    m_aProfile.m_aSend = x -> ReportSendingResult.handedOver ("{\"sent\":true}");
    final ReportHandOverResult aResult = m_aHandOver.handOver (m_aRun, "msg-1");
    assertTrue (aResult.isHandedOver ());
    assertNotNull (aResult.getSendingReportID ());
    assertNull (aResult.getErrorText ());
    assertEquals ("{\"sent\":true}",
                  m_aStorage.getPeppolReportingSendingReport (aResult.getSendingReportID ()).getSendingReportContent ());

    final ReportToSend aSent = m_aProfile.m_aLastReport;
    assertEquals ("msg-1", aSent.getMessageID ());
    assertEquals (ReportToSend.REPORT_TYPE_ID_EUSR_V11, aSent.getReportTypeID ());
    assertEquals (PERIOD, aSent.getPeriod ());
    assertEquals (2, aSent.getGeneration ());
    assertEquals ("iso6523-actorid-upis::0242:000123", aSent.getSenderID ().getURIEncoded ());
    assertEquals ("iso6523-actorid-upis::9915:helger", aSent.getReceiverID ().getURIEncoded ());
    assertTrue (EPredefinedDocumentTypeIdentifier.ENDUSERSTATISTICSREPORT_FDC_PEPPOL_EU_EDEC_TRNS_END_USER_STATISTICS_REPORT_1_1.hasSameContent (aSent.getDocTypeID ()));
    assertTrue (EPredefinedProcessIdentifier.urn_fdc_peppol_eu_edec_bis_reporting_1_0.hasSameContent (aSent.getProcessID ()));
    assertEquals ("AT", aSent.getC1CountryCode ());
    assertEquals (XML, aSent.getReportXML ());
  }

  @Test
  public void testNotHandedOver ()
  {
    m_aProfile.m_aSend = x -> ReportSendingResult.notHandedOver ("The phoss AP answered HTTP 503: down");
    ReportHandOverResult aResult = m_aHandOver.handOver (m_aRun, "msg-2");
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The phoss AP answered HTTP 503: down", aResult.getErrorText ());
    assertNull (aResult.getSendingReportID ());

    m_aProfile.m_aSend = x -> {
      throw new IllegalArgumentException ("boom");
    };
    aResult = m_aHandOver.handOver (m_aRun, "msg-2");
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The sending profile 'test' failed: boom", aResult.getErrorText ());

    // No sending report is stored for a report not handed over
    assertTrue (_getAllSendingReports ().isEmpty ());
  }

  @Test
  public void testReportNotInStorage ()
  {
    m_aProfile.m_aSend = x -> {
      throw new IllegalStateException ("Must not be called");
    };
    final CollectorRun aRun = CollectorRun.builder ()
                                          .id (m_aRun.getRunID ())
                                          .period (PERIOD)
                                          .reportType (EPeppolReportType.EUSR_V11)
                                          .generation (2)
                                          .state (ERunState.SUBMITTING)
                                          .reportID ("999999")
                                          .createdDT (m_aRun.getCreatedDT ())
                                          .createdBy ("admin")
                                          .build ();
    final ReportHandOverResult aResult = m_aHandOver.handOver (aRun, "msg-3");
    assertFalse (aResult.isHandedOver ());
    assertEquals ("The report '999999' could not be read from the storage", aResult.getErrorText ());
  }

  @Test
  public void testFailedStatusQuery ()
  {
    assertTrue (m_aHandOver.isStatusQuerySupported ());
    assertEquals ("test", m_aHandOver.getProfileID ());
    assertNull (m_aHandOver.queryDeliveryStatus ("msg-4"));
  }
}
