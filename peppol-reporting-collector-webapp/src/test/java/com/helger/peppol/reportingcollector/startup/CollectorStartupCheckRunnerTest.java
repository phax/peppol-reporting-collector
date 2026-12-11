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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

import com.helger.base.exception.InitializationException;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.startup.CollectorStartupCheckError;
import com.helger.peppol.reportingcollector.api.startup.ICollectorStartupCheckSPI;

/**
 * Test class for class {@link CollectorStartupCheckRunner}.
 *
 * @author Philip Helger
 */
public final class CollectorStartupCheckRunnerTest
{
  private static final class TestCheck implements ICollectorStartupCheckSPI
  {
    private final String m_sName;
    private final Consumer <ErrorList> m_aAction;

    TestCheck (@NonNull final String sName, @NonNull final Consumer <ErrorList> aAction)
    {
      m_sName = sName;
      m_aAction = aAction;
    }

    @NonNull
    public String getCheckName ()
    {
      return m_sName;
    }

    public void performCheck (@NonNull final ErrorList aErrors)
    {
      m_aAction.accept (aErrors);
    }
  }

  @Test
  public void testWarningDoesNotStopTheStart ()
  {
    final ICollectorStartupCheckSPI aWarn = new TestCheck ("warn",
                                                           x -> x.add (CollectorStartupCheckError.createWarning ("warn",
                                                                                                                 "noteworthy")));
    final ErrorList aFindings = CollectorStartupCheckRunner.performAllChecks (List.of (aWarn));
    assertEquals (1, aFindings.size ());
    assertFalse (aFindings.containsAtLeastOneError ());
    CollectorStartupCheckRunner.performAllChecksOrThrow (List.of (aWarn));
  }

  @Test
  public void testAllChecksRunAndErrorsStopTheStart ()
  {
    final ICollectorStartupCheckSPI aError1 = new TestCheck ("first",
                                                             x -> x.add (CollectorStartupCheckError.create ("first",
                                                                                                            "broken")));
    final ICollectorStartupCheckSPI aThrowing = new TestCheck ("second", x -> {
      throw new IllegalStateException ("defect");
    });
    final ErrorList aFindings = CollectorStartupCheckRunner.performAllChecks (List.of (aError1, aThrowing));
    // A throwing check counts as failed, and it does not hide the finding of the first check
    assertEquals (2, aFindings.getAllErrors ().size ());
    assertTrue (aFindings.getAllErrors ().getLastOrNull ().getErrorText (Locale.ROOT).contains ("defect"));

    final InitializationException ex = assertThrows (InitializationException.class,
                                                     () -> CollectorStartupCheckRunner.performAllChecksOrThrow (List.of (aError1,
                                                                                                                         aThrowing)));
    assertTrue (ex.getMessage ().contains ("first: broken"), ex.getMessage ());
    assertTrue (ex.getMessage ().contains ("second: The check itself failed"), ex.getMessage ());
  }
}
