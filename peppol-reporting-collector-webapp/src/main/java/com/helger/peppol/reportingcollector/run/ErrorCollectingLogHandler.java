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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * A log handler that logs everything to a logger and also keeps the first error messages, so that
 * they can be shown with the run (<code>rc_run.last_error</code>).
 *
 * @author Philip Helger
 */
public final class ErrorCollectingLogHandler implements ILogHandler
{
  /** The maximum number of error messages kept */
  public static final int MAX_ERRORS = 20;

  private final ILogHandler m_aDelegate;
  private final ICommonsList <String> m_aErrors = new CommonsArrayList <> ();
  private int m_nErrorCount = 0;

  /**
   * @param aLogger
   *        The logger to log to. May not be <code>null</code>.
   */
  public ErrorCollectingLogHandler (@NonNull final Logger aLogger)
  {
    ValueEnforcer.notNull (aLogger, "Logger");
    m_aDelegate = ILogHandler.createForLogger (aLogger);
  }

  public void trace (@NonNull final String sMsg, @Nullable final Throwable aThrowable)
  {
    m_aDelegate.trace (sMsg, aThrowable);
  }

  public void debug (@NonNull final String sMsg, @Nullable final Throwable aThrowable)
  {
    m_aDelegate.debug (sMsg, aThrowable);
  }

  public void info (@NonNull final String sMsg, @Nullable final Throwable aThrowable)
  {
    m_aDelegate.info (sMsg, aThrowable);
  }

  public void warn (@NonNull final String sMsg, @Nullable final Throwable aThrowable)
  {
    m_aDelegate.warn (sMsg, aThrowable);
  }

  public void error (@NonNull final String sMsg, @Nullable final Throwable aThrowable)
  {
    m_aDelegate.error (sMsg, aThrowable);
    m_nErrorCount++;
    if (m_aErrors.size () < MAX_ERRORS)
      m_aErrors.add (aThrowable == null ? sMsg : sMsg + ": " + aThrowable.getMessage ());
  }

  /**
   * @return The number of errors logged.
   */
  public int getErrorCount ()
  {
    return m_nErrorCount;
  }

  /**
   * @return The first {@value #MAX_ERRORS} error messages, one per line, followed by the number of
   *         the omitted ones. <code>null</code> if no error was logged.
   */
  @Nullable
  public String getErrorText ()
  {
    if (m_nErrorCount == 0)
      return null;
    final StringBuilder aSB = new StringBuilder ();
    for (final String sError : m_aErrors)
    {
      if (aSB.length () > 0)
        aSB.append ('\n');
      aSB.append (sError);
    }
    if (m_nErrorCount > m_aErrors.size ())
      aSB.append ("\n... and ").append (m_nErrorCount - m_aErrors.size ()).append (" more errors");
    return aSB.toString ();
  }
}
