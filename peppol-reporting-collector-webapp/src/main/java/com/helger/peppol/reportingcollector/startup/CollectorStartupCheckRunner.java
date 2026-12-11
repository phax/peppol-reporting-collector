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
package com.helger.peppol.reportingcollector.startup;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.exception.InitializationException;
import com.helger.diagnostics.error.IError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diagnostics.error.list.IErrorList;
import com.helger.peppol.reportingcollector.api.startup.CollectorStartupCheckError;
import com.helger.peppol.reportingcollector.api.startup.ICollectorStartupCheckSPI;

/**
 * Runs the startup checks and aborts the start if one of them reports an error.
 * <p>
 * All checks run even after the first error. An operator who has three things to fix is better
 * served by learning all three at once than by three restarts.
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorStartupCheckRunner
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorStartupCheckRunner.class);

  private CollectorStartupCheckRunner ()
  {}

  /**
   * Run all provided checks and collect the findings.
   *
   * @param aChecks
   *        The checks to run, in the order they should run. May not be <code>null</code>.
   * @return The findings of all checks. Never <code>null</code>. Empty means everything is in
   *         order.
   */
  @NonNull
  public static ErrorList performAllChecks (@NonNull final Iterable <? extends ICollectorStartupCheckSPI> aChecks)
  {
    ValueEnforcer.notNull (aChecks, "Checks");

    final ErrorList ret = new ErrorList ();
    for (final ICollectorStartupCheckSPI aCheck : aChecks)
    {
      final int nBefore = ret.size ();
      try
      {
        aCheck.performCheck (ret);
      }
      catch (final RuntimeException ex)
      {
        // A check that throws instead of reporting is a defect in the check, not a passed check.
        // Swallowing it would turn the defect into a green start
        ret.add (CollectorStartupCheckError.create (aCheck.getCheckName (),
                                                    "The check itself failed: " +
                                                                            ex.getClass ().getSimpleName () +
                                                                            ": " +
                                                                            ex.getMessage (),
                                                    ex));
      }
      if (ret.size () == nBefore)
        LOGGER.info ("Startup check '" + aCheck.getCheckName () + "' passed");
    }
    return ret;
  }

  /**
   * Run all provided checks and abort the start if one of them reports an error. Warnings are
   * logged but do not abort.
   *
   * @param aChecks
   *        The checks to run, in the order they should run. May not be <code>null</code>.
   * @throws InitializationException
   *         if at least one check reported an error. The message lists all errors.
   */
  public static void performAllChecksOrThrow (@NonNull final Iterable <? extends ICollectorStartupCheckSPI> aChecks)
  {
    LOGGER.info ("Running the startup checks");

    final ErrorList aFindings = performAllChecks (aChecks);

    // A warning does not prevent the start, but it must not be invisible either
    for (final IError aFinding : aFindings)
      if (!aFinding.isError ())
        LOGGER.warn ("Startup check '" + aFinding.getErrorFieldName () + "': " + aFinding.getErrorText (Locale.ROOT));

    if (aFindings.containsAtLeastOneError ())
    {
      final IErrorList aErrors = aFindings.getAllErrors ();
      final StringBuilder aSB = new StringBuilder ();
      for (final IError aError : aErrors)
      {
        aSB.append ("\n  * ")
           .append (aError.getErrorFieldName ())
           .append (": ")
           .append (aError.getErrorText (Locale.ROOT));
      }
      final String sMsg = "peppol-reporting-collector does not start: " +
                          aErrors.size () +
                          " error(s) in the startup checks - fix the configuration" +
                          aSB;
      LOGGER.error (sMsg);
      throw new InitializationException (sMsg);
    }
    LOGGER.info ("All startup checks passed");
  }

  /**
   * Run all checks of the {@link CollectorStartupCheckManager} and abort the start if one of them
   * reports an error. Warnings are logged but do not abort.
   *
   * @throws InitializationException
   *         if at least one check reported an error. The message lists all errors.
   */
  public static void performAllChecksOrThrow ()
  {
    performAllChecksOrThrow (CollectorStartupCheckManager.getAllChecks ());
  }
}
