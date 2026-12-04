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
}
