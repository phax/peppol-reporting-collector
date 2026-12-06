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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Test class for class {@link RunPlanningHelper}.
 *
 * @author Philip Helger
 */
public final class RunPlanningHelperTest
{
  private static final YearMonth PERIOD = YearMonth.of (2026, 11);
  private static final OffsetDateTime BEFORE_DEADLINE = OffsetDateTime.parse ("2026-12-15T23:59:59Z");
  private static final OffsetDateTime AFTER_DEADLINE = OffsetDateTime.parse ("2026-12-16T00:00:00Z");

  private static CollectorRun _run (final int nGeneration, final ERunState eState, final OffsetDateTime aSubmittedDT)
  {
    return CollectorRun.builder ()
                       .id (nGeneration)
                       .period (PERIOD)
                       .reportType (EPeppolReportType.TSR_V10)
                       .generation (nGeneration)
                       .state (eState)
                       .createdDT (OffsetDateTime.parse ("2026-12-03T06:07:00Z"))
                       .createdBy ("test")
                       .submittedDT (aSubmittedDT)
                       .build ();
  }

  @Test
  public void testCalendar ()
  {
    assertEquals (OffsetDateTime.parse ("2026-12-01T00:00:00Z"), RunPlanningHelper.getPeriodEnd (PERIOD));
    assertEquals (OffsetDateTime.parse ("2026-12-11T00:00:00Z"), RunPlanningHelper.getReminderDT (PERIOD));
    assertEquals (AFTER_DEADLINE, RunPlanningHelper.getDeadlineEnd (PERIOD));
    // Turn of the year
    assertEquals (OffsetDateTime.parse ("2027-01-16T00:00:00Z"), RunPlanningHelper.getDeadlineEnd (YearMonth.of (2026, 12)));
    assertTrue (RunPlanningHelper.isBeforeDeadline (PERIOD, BEFORE_DEADLINE));
    assertFalse (RunPlanningHelper.isBeforeDeadline (PERIOD, AFTER_DEADLINE));
  }

  @Test
  public void testNextManualGeneration ()
  {
    assertEquals (1, RunPlanningHelper.getNextManualGeneration (null, AFTER_DEADLINE));
    // Retries are always possible
    assertEquals (2, RunPlanningHelper.getNextManualGeneration (_run (1, ERunState.INVALID, null), AFTER_DEADLINE));
    assertEquals (3, RunPlanningHelper.getNextManualGeneration (_run (2, ERunState.FAILED, null), AFTER_DEADLINE));
    // Replacements only until the deadline
    assertEquals (2, RunPlanningHelper.getNextManualGeneration (_run (1, ERunState.HANDED_OVER, BEFORE_DEADLINE), BEFORE_DEADLINE));
    assertEquals (0, RunPlanningHelper.getNextManualGeneration (_run (1, ERunState.HANDED_OVER, BEFORE_DEADLINE), AFTER_DEADLINE));
    // Not while the latest generation is active
    for (final ERunState eState : new ERunState [] { ERunState.PLANNED, ERunState.CREATED, ERunState.SUBMITTING })
      assertEquals (0, RunPlanningHelper.getNextManualGeneration (_run (1, eState, null), BEFORE_DEADLINE));
  }

  @Test
  public void testReplacementAndSentLate ()
  {
    final CollectorRun aGen1 = _run (1, ERunState.HANDED_OVER, BEFORE_DEADLINE);
    final CollectorRun aGen2 = _run (2, ERunState.CREATED, null);
    assertTrue (RunPlanningHelper.isReplacementOfHandedOverReport (aGen2, new CommonsArrayList <> (aGen1, aGen2)));
    assertFalse (RunPlanningHelper.isReplacementOfHandedOverReport (aGen1, new CommonsArrayList <> (aGen1, aGen2)));
    assertFalse (RunPlanningHelper.isReplacementOfHandedOverReport (aGen2,
                                                                    new CommonsArrayList <> (_run (1, ERunState.INVALID, null), aGen2)));

    assertFalse (RunPlanningHelper.isSentLate (aGen1));
    assertTrue (RunPlanningHelper.isSentLate (_run (1, ERunState.HANDED_OVER, AFTER_DEADLINE)));
    assertFalse (RunPlanningHelper.isSentLate (aGen2));
  }
}
