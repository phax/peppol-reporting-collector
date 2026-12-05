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
import java.time.YearMonth;
import java.time.ZoneOffset;

import org.jspecify.annotations.NonNull;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reportingcollector.domain.CollectorItem;

/**
 * A deterministic set of varied reporting items: both directions, several service providers,
 * document types, processes, countries and end users, so that every subtotal of TSR and EUSR has
 * more than one entry.
 *
 * @author Philip Helger
 */
public final class VariedTestItems
{
  private static final String [] C3_IDS = { "PDE000001", "PAT000002", "PFR000003" };
  private static final String [] [] DOC_TYPES = { { "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2::Invoice##urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0::2.1",
                                                    "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0" },
                                                  { "urn:oasis:names:specification:ubl:schema:xsd:CreditNote-2::CreditNote##urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0::2.1",
                                                    "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0" },
                                                  { "urn:oasis:names:specification:ubl:schema:xsd:Order-2::Order##urn:fdc:peppol.eu:poacc:trns:order:3::2.1",
                                                    "urn:fdc:peppol.eu:poacc:bis:ordering:3" } };
  private static final String [] COUNTRIES = { "AT", "DE", "FR", "BE", "NO" };

  private VariedTestItems ()
  {}

  /**
   * @param aPeriod
   *        The month of the exchange dates. May not be <code>null</code>.
   * @param nIndex
   *        The index of the item, which selects all values.
   * @return A new item. Never <code>null</code>.
   */
  @NonNull
  public static PeppolReportingItem createItem (@NonNull final YearMonth aPeriod, final int nIndex)
  {
    final boolean bSending = nIndex % 2 == 0;
    final String [] aDocType = DOC_TYPES[nIndex % DOC_TYPES.length];
    final OffsetDateTime aExchangeDT = OffsetDateTime.of (aPeriod.getYear (),
                                                          aPeriod.getMonthValue (),
                                                          1 + nIndex % aPeriod.lengthOfMonth (),
                                                          nIndex % 24,
                                                          nIndex % 60,
                                                          0,
                                                          0,
                                                          ZoneOffset.UTC);
    return PeppolReportingItem.builder ()
                              .exchangeDateTime (aExchangeDT)
                              .direction (bSending ? EReportingDirection.SENDING : EReportingDirection.RECEIVING)
                              .c2ID (bSending ? "POP000123" : C3_IDS[nIndex % C3_IDS.length])
                              .c3ID (bSending ? C3_IDS[nIndex % C3_IDS.length] : "POP000123")
                              .docTypeIDScheme ("busdox-docid-qns")
                              .docTypeIDValue (aDocType[0])
                              .processIDScheme ("cenbii-procid-ubl")
                              .processIDValue (aDocType[1])
                              .transportProtocol ("peppol-transport-as4-v2_0")
                              .c1CountryCode (COUNTRIES[nIndex % COUNTRIES.length])
                              .c4CountryCode (bSending ? null : COUNTRIES[(nIndex / 2) % COUNTRIES.length])
                              .endUserID ("9915:enduser" + (nIndex % 7))
                              .build ();
  }

  /**
   * @param aPeriod
   *        The month of the exchange dates. May not be <code>null</code>.
   * @param nCount
   *        The number of items.
   * @param sItemIDPrefix
   *        The prefix of the item IDs. May not be <code>null</code>.
   * @return The items with the IDs <code>prefix + index</code>. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <CollectorItem> createCollectorItems (@NonNull final YearMonth aPeriod,
                                                                   final int nCount,
                                                                   @NonNull final String sItemIDPrefix)
  {
    final ICommonsList <CollectorItem> ret = new CommonsArrayList <> ();
    for (int i = 0; i < nCount; ++i)
      ret.add (new CollectorItem (sItemIDPrefix + i, createItem (aPeriod, i), 1));
    return ret;
  }
}
