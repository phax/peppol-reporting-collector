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
package com.helger.peppol.reportingcollector.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.db.jdbc.MutableClock;
import com.helger.peppol.reportingcollector.db.jdbc.TestDatabase;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;

/**
 * Test class for class {@link SourceSilenceCheck}.
 *
 * @author Philip Helger
 */
public final class SourceSilenceCheckTest
{
  private static final Instant NOW = Instant.parse ("2026-12-03T06:07:00Z");
  private static final Duration MAX_SILENCE = Duration.ofDays (7);

  private MutableClock m_aClock;
  private TestDatabase m_aTestDB;
  private ISourceManager m_aSourceMgr;

  @BeforeEach
  public void beforeEach ()
  {
    m_aClock = new MutableClock (NOW);
    m_aTestDB = new TestDatabase (m_aClock);
    m_aSourceMgr = m_aTestDB.getDatabase ().getSourceMgr ();
  }

  @AfterEach
  public void afterEach () throws Exception
  {
    m_aTestDB.close ();
  }

  private int _check ()
  {
    return new SourceSilenceCheck (m_aSourceMgr, m_aClock, MAX_SILENCE).notifySilentSources ();
  }

  @Test
  public void testNotifiedOncePerSilence ()
  {
    assertNotNull (m_aSourceMgr.createSource ("src-a", "A", SourceTokenHelper.getTokenHash (SourceTokenHelper.createToken ())));
    assertNotNull (m_aSourceMgr.createSource ("src-b", "B", SourceTokenHelper.getTokenHash (SourceTokenHelper.createToken ())));
    assertTrue (m_aSourceMgr.updateLastSubmission ("src-a", null).isChanged ());
    assertTrue (m_aSourceMgr.updateLastSubmission ("src-b", null).isChanged ());

    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      // Nobody is silent yet
      assertEquals (0, _check ());

      // A submits again, B stays silent
      m_aClock.advance (Duration.ofDays (5));
      assertTrue (m_aSourceMgr.updateLastSubmission ("src-a", null).isChanged ());
      m_aClock.advance (Duration.ofDays (3));
      assertEquals (1, _check ());
      assertEquals ("[onSourceSilent src-b]", aHandler.getEvents ().toString ());

      // Only once - also for a second instance
      assertEquals (0, _check ());
      assertEquals (0, new SourceSilenceCheck (m_aSourceMgr, m_aClock, MAX_SILENCE).notifySilentSources ());

      // B submits and becomes silent again
      assertTrue (m_aSourceMgr.updateLastSubmission ("src-b", null).isChanged ());
      m_aClock.advance (MAX_SILENCE.plusSeconds (1));
      assertEquals (2, _check ());
      assertEquals (3, aHandler.getEvents ("onSourceSilent").size ());
    }
  }

  @Test
  public void testDisabledAndEnabledAgain ()
  {
    assertNotNull (m_aSourceMgr.createSource ("src-a", "A", SourceTokenHelper.getTokenHash (SourceTokenHelper.createToken ())));
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      // Never submitted: silent at once
      assertEquals (1, _check ());

      // Disabled sources are not silent; enabled again, it is notified again
      assertTrue (m_aSourceMgr.updateSource ("src-a", "A", false).isChanged ());
      assertEquals (0, _check ());
      assertTrue (m_aSourceMgr.updateSource ("src-a", "A", true).isChanged ());
      assertEquals (1, _check ());

      // Changing the name of an enabled source does not notify again
      assertTrue (m_aSourceMgr.updateSource ("src-a", "A2", true).isChanged ());
      assertEquals (0, _check ());
      assertEquals ("[onSourceSilent src-a, onSourceSilent src-a]", aHandler.getEvents ().toString ());
    }
  }

  @Test
  public void testNothingWithoutHandler ()
  {
    assertNotNull (m_aSourceMgr.createSource ("src-a", "A", SourceTokenHelper.getTokenHash (SourceTokenHelper.createToken ())));
    if (!CollectorNotificationManager.hasNotificationHandlers ())
      assertEquals (0, _check ());

    // A handler registered later still learns about it
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      assertEquals (1, _check ());
    }
  }
}
