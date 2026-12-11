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
package com.helger.peppol.reportingcollector.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.UnsupportedOperation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfileProviderSPI;
import com.helger.peppol.reportingcollector.sending.phossap.PhossAPSendingProfileProviderSPI;

/**
 * Test class for class {@link SendingProfileProviders}.
 *
 * @author Philip Helger
 */
public final class SendingProfileProvidersTest
{
  private static final class TestProvider implements IReportSendingProfileProviderSPI
  {
    private final String m_sID;

    TestProvider (final String sID)
    {
      m_sID = sID;
    }

    @NonNull
    @Nonempty
    public String getID ()
    {
      return m_sID;
    }

    @NonNull
    @UnsupportedOperation
    public IReportSendingProfile createSendingProfile ()
    {
      throw new UnsupportedOperationException ();
    }
  }

  @Test
  public void testBuiltInProviderIsRegistered ()
  {
    final ErrorList aErrors = new ErrorList ();
    final IReportSendingProfileProviderSPI aProvider = SendingProfileProviders.findProvider (SendingProfileProviders.getAllProviders (),
                                                                                             "phoss-ap",
                                                                                             "sending",
                                                                                             aErrors);
    assertTrue (aErrors.isEmpty ());
    assertTrue (aProvider instanceof PhossAPSendingProfileProviderSPI);
  }

  @Test
  public void testFindProvider ()
  {
    final TestProvider aA = new TestProvider ("a");
    final ICommonsList <IReportSendingProfileProviderSPI> aProviders = new CommonsArrayList <> (aA,
                                                                                                new TestProvider ("b"),
                                                                                                new TestProvider ("b"));
    ErrorList aErrors = new ErrorList ();
    assertSame (aA, SendingProfileProviders.findProvider (aProviders, "a", "sending", aErrors));
    assertTrue (aErrors.isEmpty ());

    aErrors = new ErrorList ();
    assertNull (SendingProfileProviders.findProvider (aProviders, "c", "sending", aErrors));
    assertEquals (1, aErrors.size ());
    assertEquals ("No sending profile with the ID 'c' (configured in 'peppol.collector.sending.profile') is on the classpath - available: a, b, b",
                  aErrors.getFirstOrNull ().getErrorText (Locale.ROOT));

    aErrors = new ErrorList ();
    assertNull (SendingProfileProviders.findProvider (aProviders, "b", "sending", aErrors));
    assertTrue (aErrors.getFirstOrNull ()
                       .getErrorText (Locale.ROOT)
                       .startsWith ("The sending profile ID 'b' is used by 2 providers: "));

    aErrors = new ErrorList ();
    assertNull (SendingProfileProviders.findProvider (new CommonsArrayList <> (), "a", "sending", aErrors));
    assertTrue (aErrors.getFirstOrNull ().getErrorText (Locale.ROOT).endsWith ("available: none"));
  }

  @Test
  public void testSenderIDFromSeatID ()
  {
    assertEquals ("iso6523-actorid-upis::0242:000123",
                  ReportSendingParties.getSenderIDFromSeatID ("POP000123").getURIEncoded ());
    assertEquals ("iso6523-actorid-upis::0242:000001",
                  ReportSendingParties.getSenderIDFromSeatID ("PDE000001").getURIEncoded ());
    assertNull (ReportSendingParties.getSenderIDFromSeatID (null));
    assertNull (ReportSendingParties.getSenderIDFromSeatID ("invalid"));
    assertNull (ReportSendingParties.getSenderIDFromSeatID ("POP12345"));
  }
}
