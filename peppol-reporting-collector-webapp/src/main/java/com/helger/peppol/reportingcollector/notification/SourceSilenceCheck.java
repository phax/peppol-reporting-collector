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

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.run.CompletenessHelper;

/**
 * Tells the notification handlers once about every enabled source that became silent (ADR 0016):
 * no submission for longer than <code>peppol.collector.completeness.max-silence</code>, or never.
 * Every instance runs it; the conditional update of the source makes sure that only one of them
 * notifies. The next submission of the source makes it notifiable again.
 *
 * @author Philip Helger
 */
public final class SourceSilenceCheck
{
  private static final Logger LOGGER = LoggerFactory.getLogger (SourceSilenceCheck.class);

  private final ISourceManager m_aSourceMgr;
  private final Clock m_aClock;
  private final Duration m_aMaxSilence;

  /**
   * @param aSourceMgr
   *        The source store. May not be <code>null</code>.
   * @param aClock
   *        The clock. May not be <code>null</code>.
   * @param aMaxSilence
   *        The time after which a source without submission is silent. May not be
   *        <code>null</code>.
   */
  public SourceSilenceCheck (@NonNull final ISourceManager aSourceMgr,
                             @NonNull final Clock aClock,
                             @NonNull final Duration aMaxSilence)
  {
    ValueEnforcer.notNull (aSourceMgr, "SourceMgr");
    ValueEnforcer.notNull (aClock, "Clock");
    ValueEnforcer.notNull (aMaxSilence, "MaxSilence");
    m_aSourceMgr = aSourceMgr;
    m_aClock = aClock;
    m_aMaxSilence = aMaxSilence;
  }

  /**
   * Notify the sources that became silent. Does nothing without a notification handler, so that a
   * handler added later still learns about the sources that are silent then.
   *
   * @return The number of sources notified.
   */
  public int notifySilentSources ()
  {
    if (!CollectorNotificationManager.hasNotificationHandlers ())
      return 0;

    final OffsetDateTime aSilentBefore = OffsetDateTime.ofInstant (m_aClock.instant (), ZoneOffset.UTC)
                                                       .minus (m_aMaxSilence);
    int ret = 0;
    for (final CollectorSource aSource : CompletenessHelper.getEnabledSourcesNotSeenSince (m_aSourceMgr.getAllSources (),
                                                                                         aSilentBefore))
      if (m_aSourceMgr.markSilenceNotified (aSource.getSourceID (), aSilentBefore).isChanged ())
      {
        LOGGER.warn ("Source '" +
                     aSource.getSourceID () +
                     "' is silent: " +
                     (aSource.getLastSubmissionDT () == null ? "it never submitted"
                                                             : "no submission since " + aSource.getLastSubmissionDT ()));
        CollectorNotificationManager.getNotifier ()
                                    .onSourceSilent (aSource.getSourceID (), aSource.getLastSubmissionDT ());
        ret++;
      }
    return ret;
  }
}
