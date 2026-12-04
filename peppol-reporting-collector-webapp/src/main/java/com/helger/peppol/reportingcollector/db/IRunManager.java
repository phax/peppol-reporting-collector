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
package com.helger.peppol.reportingcollector.db;

import java.time.Duration;
import java.time.YearMonth;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.state.EChange;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Access to the report runs (<code>rc_run</code>), including the leases that make sure only one
 * instance works on a run at a time (ADR 0010).
 *
 * @author Philip Helger
 */
public interface IRunManager
{
  /**
   * Create a run in state {@link ERunState#PLANNED}, unless a run with the same period, report type
   * and generation exists. Safe to call from several instances at the same time.
   *
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @param eReportType
   *        The report type. May not be <code>null</code>.
   * @param nGeneration
   *        The generation, 1 for the regular report. Must be &gt; 0.
   * @param bHold
   *        <code>true</code> to stop at {@link ERunState#CREATED} until an operator releases the run.
   * @param sCreatedBy
   *        <code>scheduler</code> or the ID of the UI user. May neither be <code>null</code> nor
   *        empty.
   * @return {@link EChange#CHANGED} if the run was created, {@link EChange#UNCHANGED} if it existed
   *         already or could not be created.
   */
  @NonNull
  EChange createRunIfAbsent (@NonNull YearMonth aPeriod,
                             @NonNull EPeppolReportType eReportType,
                             int nGeneration,
                             boolean bHold,
                             @NonNull @Nonempty String sCreatedBy);

  /**
   * @param nID
   *        The run ID.
   * @return The run or <code>null</code> if there is none.
   */
  @Nullable
  CollectorRun getRunOfID (long nID);

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @param eReportType
   *        The report type. May not be <code>null</code>.
   * @param nGeneration
   *        The generation.
   * @return The run or <code>null</code> if there is none.
   */
  @Nullable
  CollectorRun getRun (@NonNull YearMonth aPeriod, @NonNull EPeppolReportType eReportType, int nGeneration);

  /**
   * @param aPeriod
   *        The reporting period. May not be <code>null</code>.
   * @return All runs of the period, ordered by report type and generation. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <CollectorRun> getAllRunsOfPeriod (@NonNull YearMonth aPeriod);

  /**
   * Claim one due run: a run in one of the provided states, without a valid lease and whose next
   * attempt is due. Exactly one of several concurrent callers gets a run.
   *
   * @param sLeaseOwner
   *        The ID of the claiming instance. May neither be <code>null</code> nor empty.
   * @param aLeaseDuration
   *        How long the lease lasts. Must be positive.
   * @param aStates
   *        The states to consider. May neither be <code>null</code> nor empty.
   * @return The claimed run with the new lease, or <code>null</code> if no run is due.
   */
  @Nullable
  CollectorRun claimNextDueRun (@NonNull @Nonempty String sLeaseOwner,
                                @NonNull Duration aLeaseDuration,
                                @NonNull @Nonempty Set <ERunState> aStates);

  /**
   * Extend the lease of a run that the caller holds.
   *
   * @param nID
   *        The run ID.
   * @param sLeaseOwner
   *        The ID of the holding instance. May neither be <code>null</code> nor empty.
   * @param aLeaseDuration
   *        The new lease duration from now. Must be positive.
   * @return {@link EChange#CHANGED} if the lease was extended, {@link EChange#UNCHANGED} if the
   *         caller does not hold the lease any more.
   */
  @NonNull
  EChange extendLease (long nID, @NonNull @Nonempty String sLeaseOwner, @NonNull Duration aLeaseDuration);

  /**
   * Release the lease of a run that the caller holds.
   *
   * @param nID
   *        The run ID.
   * @param sLeaseOwner
   *        The ID of the holding instance. May neither be <code>null</code> nor empty.
   * @return {@link EChange#CHANGED} if the lease was released, {@link EChange#UNCHANGED} if the
   *         caller did not hold it.
   */
  @NonNull
  EChange releaseLease (long nID, @NonNull @Nonempty String sLeaseOwner);
}
