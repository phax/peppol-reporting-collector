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
package com.helger.peppol.reportingcollector.db.jdbc;

import java.time.OffsetDateTime;

import org.jspecify.annotations.NonNull;

import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reportingcollector.domain.CollectorItem;

/**
 * Test items.
 *
 * @author Philip Helger
 */
public final class TestItems
{
  private TestItems ()
  {}

  @NonNull
  public static PeppolReportingItem createItem (@NonNull final OffsetDateTime aExchangeDT)
  {
    return PeppolReportingItem.builder ()
                              .exchangeDateTime (aExchangeDT)
                              .direction (EReportingDirection.SENDING)
                              .c2ID ("POP000123")
                              .c3ID ("PDE000001")
                              .docTypeIDScheme ("busdox-docid-qns")
                              .docTypeIDValue ("urn:oasis:names:specification:ubl:schema:xsd:Invoice-2::Invoice##urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0::2.1")
                              .processIDScheme ("cenbii-procid-ubl")
                              .processIDValue ("urn:fdc:peppol.eu:2017:poacc:billing:01:1.0")
                              .transportProtocol ("peppol-transport-as4-v2_0")
                              .c1CountryCode ("AT")
                              .endUserID ("9915:enduser")
                              .build ();
  }

  @NonNull
  public static CollectorItem createCollectorItem (@NonNull final String sItemID,
                                                   @NonNull final OffsetDateTime aExchangeDT)
  {
    return new CollectorItem (sItemID, createItem (aExchangeDT), 1);
  }
}
