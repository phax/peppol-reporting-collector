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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsMap;
import com.helger.peppol.reporting.api.EReportingDirection;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.StoreItemsResult;
import com.helger.peppol.reportingcollector.domain.CollectorItem;

/**
 * Test class for class {@link ItemManagerJdbc}: the duplicate-skipping insert (ADR 0006).
 *
 * @author Philip Helger
 */
public final class ItemManagerJdbcTest
{
  private static final OffsetDateTime EXCHANGE_DT = OffsetDateTime.of (2026, 11, 15, 10, 0, 0, 0, ZoneOffset.UTC);

  private static TestDatabase s_aTestDB;

  @BeforeAll
  public static void beforeAll ()
  {
    s_aTestDB = new TestDatabase (Clock.systemUTC ());
    for (final String sSourceID : new String [] { "src-basic", "src-parallel", "src-range", "src-read" })
      assertNotNull (s_aTestDB.getDatabase ().getSourceMgr ().createSource (sSourceID, sSourceID, "hash-" + sSourceID));
  }

  @AfterAll
  public static void afterAll () throws Exception
  {
    s_aTestDB.close ();
  }

  @Test
  public void testDuplicatesAreSkipped ()
  {
    final IItemManager aMgr = s_aTestDB.getDatabase ().getItemMgr ();
    final long nBefore = aMgr.getItemCount ();

    StoreItemsResult aResult = aMgr.storeItems ("src-basic",
                                                List.of (TestItems.createCollectorItem ("i1", EXCHANGE_DT),
                                                         TestItems.createCollectorItem ("i2", EXCHANGE_DT),
                                                         TestItems.createCollectorItem ("i3", EXCHANGE_DT)));
    assertNotNull (aResult);
    assertEquals (3, aResult.getInsertedCount ());
    assertEquals (0, aResult.getDuplicateCount ());

    // Again with one new item: the first stored entry wins, duplicates in envelope order
    aResult = aMgr.storeItems ("src-basic",
                               List.of (TestItems.createCollectorItem ("i3", EXCHANGE_DT),
                                        TestItems.createCollectorItem ("i4", EXCHANGE_DT),
                                        TestItems.createCollectorItem ("i1", EXCHANGE_DT.plusDays (1))));
    assertNotNull (aResult);
    assertEquals (1, aResult.getInsertedCount ());
    assertEquals (List.of ("i3", "i1"), aResult.getAllDuplicateItemIDs ());

    // The same item ID twice in one envelope: the second one is a duplicate
    aResult = aMgr.storeItems ("src-basic",
                               List.of (TestItems.createCollectorItem ("i5", EXCHANGE_DT),
                                        TestItems.createCollectorItem ("i5", EXCHANGE_DT)));
    assertNotNull (aResult);
    assertEquals (1, aResult.getInsertedCount ());
    assertEquals (List.of ("i5"), aResult.getAllDuplicateItemIDs ());

    assertEquals (nBefore + 5, aMgr.getItemCount ());
  }

  @Test
  public void testUnknownSourceStoresNothing ()
  {
    final IItemManager aMgr = s_aTestDB.getDatabase ().getItemMgr ();
    final long nBefore = aMgr.getItemCount ();
    assertNull (aMgr.storeItems ("src-unknown", List.of (TestItems.createCollectorItem ("u1", EXCHANGE_DT))));
    assertEquals (nBefore, aMgr.getItemCount ());
  }

  @Test
  public void testParallelSubmissionsStoreEachItemOnce () throws Exception
  {
    final IItemManager aMgr = s_aTestDB.getDatabase ().getItemMgr ();
    final long nBefore = aMgr.getItemCount ();
    final int nItems = 50;
    final List <CollectorItem> aItems = new ArrayList <> ();
    for (int i = 0; i < nItems; ++i)
      aItems.add (TestItems.createCollectorItem ("p" + i, EXCHANGE_DT));

    // Several threads submit the same envelope at the same time
    final int nThreads = 4;
    final CountDownLatch aStart = new CountDownLatch (1);
    final ExecutorService aES = Executors.newFixedThreadPool (nThreads);
    try
    {
      final List <Future <StoreItemsResult>> aFutures = new ArrayList <> ();
      for (int t = 0; t < nThreads; ++t)
      {
        final Callable <StoreItemsResult> aTask = () -> {
          aStart.await ();
          return aMgr.storeItems ("src-parallel", aItems);
        };
        aFutures.add (aES.submit (aTask));
      }
      aStart.countDown ();

      int nInserted = 0;
      int nDuplicates = 0;
      for (final Future <StoreItemsResult> aFuture : aFutures)
      {
        final StoreItemsResult aResult = aFuture.get ();
        assertNotNull (aResult);
        nInserted += aResult.getInsertedCount ();
        nDuplicates += aResult.getDuplicateCount ();
      }
      assertEquals (nItems, nInserted);
      assertEquals (nItems * (nThreads - 1), nDuplicates);
      assertEquals (nBefore + nItems, aMgr.getItemCount ());
    }
    finally
    {
      aES.shutdownNow ();
    }
  }

  @Test
  public void testForEachItemRange ()
  {
    final IItemManager aMgr = s_aTestDB.getDatabase ().getItemMgr ();
    // A month far away from the other tests
    final OffsetDateTime aStart = OffsetDateTime.of (2020, 3, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    assertNotNull (aMgr.storeItems ("src-range",
                                    List.of (TestItems.createCollectorItem ("before", aStart.minusNanos (1_000_000)),
                                             TestItems.createCollectorItem ("first", aStart),
                                             TestItems.createCollectorItem ("last",
                                                                            OffsetDateTime.of (2020,
                                                                                               3,
                                                                                               31,
                                                                                               23,
                                                                                               59,
                                                                                               59,
                                                                                               999_000_000,
                                                                                               ZoneOffset.UTC)),
                                             // Same instant as the start, in another time zone
                                             TestItems.createCollectorItem ("offset",
                                                                            aStart.withOffsetSameInstant (ZoneOffset.ofHours (2))),
                                             TestItems.createCollectorItem ("after",
                                                                            OffsetDateTime.of (2020,
                                                                                               4,
                                                                                               1,
                                                                                               0,
                                                                                               0,
                                                                                               0,
                                                                                               0,
                                                                                               ZoneOffset.UTC)))));

    final List <PeppolReportingItem> aRead = new ArrayList <> ();
    assertTrue (aMgr.forEachItem (LocalDate.of (2020, 3, 1), LocalDate.of (2020, 3, 31), null, aRead::add)
                    .isSuccess ());
    assertEquals (3, aRead.size ());
    for (final PeppolReportingItem aItem : aRead)
    {
      assertEquals (ZoneOffset.UTC, aItem.getExchangeDTUTC ().getOffset ());
      assertEquals (3, aItem.getExchangeDTUTC ().getMonthValue ());
      assertEquals (2020, aItem.getExchangeDTUTC ().getYear ());
    }
    // The stored values are read back unchanged
    assertEquals (TestItems.createItem (aStart), aRead.get (0));
  }

  @Test
  public void testCountAndReadOfSource ()
  {
    final IItemManager aMgr = s_aTestDB.getDatabase ().getItemMgr ();
    assertEquals (0, aMgr.getItemCount ("src-read"));
    assertEquals (0, aMgr.getItemCount ((String) null));

    final CollectorItem aRecv = new CollectorItem ("r2",
                                                   PeppolReportingItem.builder ()
                                                                      .exchangeDateTime (EXCHANGE_DT.plusNanos (123_000_000))
                                                                      .direction (EReportingDirection.RECEIVING)
                                                                      .c2ID ("PDE000001")
                                                                      .c3ID ("POP000123")
                                                                      .docTypeIDScheme ("busdox-docid-qns")
                                                                      .docTypeIDValue ("urn:oasis:names:specification:ubl:schema:xsd:Invoice-2::Invoice##urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0::2.1")
                                                                      .processIDScheme ("cenbii-procid-ubl")
                                                                      .processIDValue ("urn:fdc:peppol.eu:2017:poacc:billing:01:1.0")
                                                                      .transportProtocol ("peppol-transport-as4-v2_0")
                                                                      .c1CountryCode ("DE")
                                                                      .c4CountryCode ("AT")
                                                                      .endUserID ("9915:receiver")
                                                                      .build (),
                                                   1);
    assertNotNull (aMgr.storeItems ("src-read", List.of (TestItems.createCollectorItem ("r1", EXCHANGE_DT), aRecv)));
    assertEquals (2, aMgr.getItemCount ("src-read"));

    final ICommonsMap <String, CollectorItem> aRead = aMgr.getAllItems ("src-read", List.of ("r1", "r2", "r-missing"));
    assertEquals (2, aRead.size ());
    assertEquals (TestItems.createItem (EXCHANGE_DT), aRead.get ("r1").getItem ());
    assertEquals (aRecv.getItem (), aRead.get ("r2").getItem ());
    assertEquals (1, aRead.get ("r2").getItemVersion ());

    // Other sources are not visible
    assertTrue (aMgr.getAllItems ("src-basic", List.of ("r1", "r2")).isEmpty ());
    assertTrue (aMgr.getAllItems ("src-read", List.of ()).isEmpty ());
  }

  @Test
  public void testCutOff () throws Exception
  {
    final MutableClock aClock = new MutableClock (Instant.parse ("2026-12-01T00:00:10Z"));
    try (final TestDatabase aTestDB = new TestDatabase (aClock))
    {
      assertNotNull (aTestDB.getDatabase ().getSourceMgr ().createSource ("src-cut", "src-cut", "hash"));
      final IItemManager aMgr = aTestDB.getDatabase ().getItemMgr ();
      final LocalDate aStart = LocalDate.of (2026, 11, 1);
      final LocalDate aEnd = LocalDate.of (2026, 11, 30);
      final OffsetDateTime aExchangeDT = OffsetDateTime.parse ("2026-11-15T10:00:00Z");
      assertNull (aMgr.getMaxReceivedDT (aStart, aEnd));

      assertNotNull (aMgr.storeItems ("src-cut", List.of (TestItems.createCollectorItem ("c1", aExchangeDT))));
      aClock.advance (Duration.ofMillis (1));
      assertNotNull (aMgr.storeItems ("src-cut", List.of (TestItems.createCollectorItem ("c2", aExchangeDT))));
      final OffsetDateTime aCutOff = aMgr.getMaxReceivedDT (aStart, aEnd);
      assertEquals (Instant.parse ("2026-12-01T00:00:10.001Z"), aCutOff.toInstant ());

      // Received after the cut-off: a late item, also in the maximum of the next read
      aClock.advance (Duration.ofMillis (1));
      assertNotNull (aMgr.storeItems ("src-cut", List.of (TestItems.createCollectorItem ("c3", aExchangeDT))));
      // Another period does not count
      assertNotNull (aMgr.storeItems ("src-cut",
                                      List.of (TestItems.createCollectorItem ("c4",
                                                                              OffsetDateTime.parse ("2026-12-01T00:00:00Z")))));

      final List <PeppolReportingItem> aRead = new ArrayList <> ();
      assertTrue (aMgr.forEachItem (aStart, aEnd, aCutOff, aRead::add).isSuccess ());
      assertEquals (2, aRead.size ());
      aRead.clear ();
      assertTrue (aMgr.forEachItem (aStart, aEnd, null, aRead::add).isSuccess ());
      assertEquals (3, aRead.size ());
      assertEquals (Instant.parse ("2026-12-01T00:00:10.002Z"), aMgr.getMaxReceivedDT (aStart, aEnd).toInstant ());

      // Late items: only c3 was received after the cut-off; without a cut-off all items count
      assertEquals (1, aMgr.getItemCountReceivedAfter (aStart, aEnd, aCutOff));
      assertEquals (3, aMgr.getItemCountReceivedAfter (aStart, aEnd, null));
      assertEquals (0, aMgr.getItemCountReceivedAfter (aStart, aEnd, aMgr.getMaxReceivedDT (aStart, aEnd)));
    }
  }
}
