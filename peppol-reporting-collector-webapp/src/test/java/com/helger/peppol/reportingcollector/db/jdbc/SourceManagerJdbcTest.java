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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.domain.CollectorSource;

/**
 * Test class for class {@link SourceManagerJdbc}.
 *
 * @author Philip Helger
 */
public final class SourceManagerJdbcTest
{
  private static TestDatabase s_aTestDB;

  @BeforeAll
  public static void beforeAll ()
  {
    s_aTestDB = new TestDatabase (Clock.systemUTC ());
  }

  @AfterAll
  public static void afterAll () throws Exception
  {
    s_aTestDB.close ();
  }

  @Test
  public void testCreateAndRead ()
  {
    final ISourceManager aMgr = s_aTestDB.getDatabase ().getSourceMgr ();
    final CollectorSource aCreated = aMgr.createSource ("ap-a", "AP cluster A", "hash-a");
    assertNotNull (aCreated);
    assertTrue (aCreated.isEnabled ());
    assertFalse (aCreated.isOwnReportingOffConfirmed ());

    final CollectorSource aRead = aMgr.getSourceOfID ("ap-a");
    assertNotNull (aRead);
    assertEquals ("AP cluster A", aRead.getDisplayName ());
    assertEquals (aCreated.getCreatedDT (), aRead.getCreatedDT ());
    assertNull (aRead.getLastSubmissionDT ());

    assertEquals ("ap-a", aMgr.getSourceOfTokenHash ("hash-a").getSourceID ());
    assertNull (aMgr.getSourceOfTokenHash ("hash-x"));
    assertNull (aMgr.getSourceOfID ("unknown"));
    assertNull (aMgr.getSourceOfID (null));

    // Neither the source ID nor the token hash may be used twice
    assertNull (aMgr.createSource ("ap-a", "Other", "hash-b"));
    assertNull (aMgr.createSource ("ap-b", "Other", "hash-a"));

    assertNotNull (aMgr.createSource ("ap-b", "AP cluster B", "hash-b"));
    assertEquals (2, aMgr.getAllSources ().size ());
    assertEquals ("ap-a", aMgr.getAllSources ().getFirstOrNull ().getSourceID ());
  }

  @Test
  public void testUpdates () throws Exception
  {
    final MutableClock aClock = new MutableClock (OffsetDateTime.of (2026, 12, 1, 8, 0, 0, 0, ZoneOffset.UTC)
                                                                .toInstant ());
    try (final TestDatabase aTestDB = new TestDatabase (aClock))
    {
      final ISourceManager aMgr = aTestDB.getDatabase ().getSourceMgr ();
      assertNotNull (aMgr.createSource ("ap-u", "AP", "hash-u1"));

      // Settings
      assertTrue (aMgr.updateSource ("ap-u", "AP renamed", false).isChanged ());
      assertEquals ("AP renamed", aMgr.getSourceOfID ("ap-u").getDisplayName ());
      assertFalse (aMgr.getSourceOfID ("ap-u").isEnabled ());
      assertTrue (aMgr.updateSource ("unknown", "x", true).isUnchanged ());

      // Token: the old one is invalid at once
      assertTrue (aMgr.rotateToken ("ap-u", "hash-u2").isChanged ());
      assertNull (aMgr.getSourceOfTokenHash ("hash-u1"));
      assertEquals ("ap-u", aMgr.getSourceOfTokenHash ("hash-u2").getSourceID ());
      assertTrue (aMgr.rotateToken ("unknown", "hash-u3").isUnchanged ());

      // Checklist: the first confirmation is kept
      assertTrue (aMgr.confirmOwnReportingOff ("ap-u", "user1").isChanged ());
      aClock.advance (Duration.ofHours (1));
      assertTrue (aMgr.confirmOwnReportingOff ("ap-u", "user2").isUnchanged ());
      CollectorSource aSource = aMgr.getSourceOfID ("ap-u");
      assertTrue (aSource.isOwnReportingOffConfirmed ());
      assertEquals ("user1", aSource.getOwnReportingOffBy ());
      assertEquals (OffsetDateTime.of (2026, 12, 1, 8, 0, 0, 0, ZoneOffset.UTC), aSource.getOwnReportingOffDT ());

      // Last submission: the exchange date time only moves forward
      final OffsetDateTime aExchange1 = OffsetDateTime.of (2026, 11, 30, 10, 0, 0, 0, ZoneOffset.UTC);
      assertTrue (aMgr.updateLastSubmission ("ap-u", aExchange1).isChanged ());
      aSource = aMgr.getSourceOfID ("ap-u");
      assertEquals (OffsetDateTime.of (2026, 12, 1, 9, 0, 0, 0, ZoneOffset.UTC), aSource.getLastSubmissionDT ());
      assertEquals (aExchange1, aSource.getLastExchangeDT ());

      aClock.advance (Duration.ofHours (1));
      assertTrue (aMgr.updateLastSubmission ("ap-u", aExchange1.minusDays (3)).isChanged ());
      aSource = aMgr.getSourceOfID ("ap-u");
      assertEquals (OffsetDateTime.of (2026, 12, 1, 10, 0, 0, 0, ZoneOffset.UTC), aSource.getLastSubmissionDT ());
      assertEquals (aExchange1, aSource.getLastExchangeDT ());

      assertTrue (aMgr.updateLastSubmission ("ap-u", null).isChanged ());
      assertEquals (aExchange1, aMgr.getSourceOfID ("ap-u").getLastExchangeDT ());
      assertTrue (aMgr.updateLastSubmission ("ap-u", aExchange1.plusSeconds (1)).isChanged ());
      assertEquals (aExchange1.plusSeconds (1), aMgr.getSourceOfID ("ap-u").getLastExchangeDT ());
      assertTrue (aMgr.updateLastSubmission ("unknown", aExchange1).isUnchanged ());
    }
  }
}
