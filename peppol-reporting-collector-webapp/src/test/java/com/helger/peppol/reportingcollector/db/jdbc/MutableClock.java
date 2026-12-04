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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.jspecify.annotations.NonNull;

/**
 * A clock for tests that only moves when told to.
 *
 * @author Philip Helger
 */
public final class MutableClock extends Clock
{
  private volatile Instant m_aInstant;

  public MutableClock (@NonNull final Instant aInstant)
  {
    m_aInstant = aInstant;
  }

  public void advance (@NonNull final Duration aDuration)
  {
    m_aInstant = m_aInstant.plus (aDuration);
  }

  @Override
  public ZoneId getZone ()
  {
    return ZoneOffset.UTC;
  }

  @Override
  public Clock withZone (final ZoneId aZone)
  {
    throw new UnsupportedOperationException ();
  }

  @Override
  public Instant instant ()
  {
    return m_aInstant;
  }
}
