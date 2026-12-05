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
import java.time.OffsetDateTime;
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
   *        <code>true</code> to stop at {@link ERunState#CREATED} until an operator releases the
   *        run.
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
   * @param nMaxCount
   *        The maximum number of runs to return. Must be &gt; 0.
   * @return The runs of the newest periods first, within a period ordered by report type and the
   *         newest generation first. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <CollectorRun> getAllRuns (int nMaxCount);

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

  /**
   * Record the report stored for a run in state {@link ERunState#PLANNED} that the caller holds,
   * and release the lease. The next attempt and the error are reset, except for the errors of an
   * invalid report.
   *
   * @param nID
   *        The run ID.
   * @param sLeaseOwner
   *        The ID of the holding instance. May neither be <code>null</code> nor empty.
   * @param eNewState
   *        {@link ERunState#CREATED} or {@link ERunState#INVALID}. May not be <code>null</code>.
   * @param sReportID
   *        The storage ID of the report. May neither be <code>null</code> nor empty.
   * @param nItemCount
   *        The number of items read for the report. Must be &ge; 0.
   * @param aItemsUntilDT
   *        The highest receive time of the items included. May be <code>null</code> if there were
   *        no items.
   * @param sError
   *        The validation errors of an invalid report. May be <code>null</code>.
   * @return {@link EChange#CHANGED} if the run was updated, {@link EChange#UNCHANGED} if the caller
   *         does not hold the lease any more or the run is not in state PLANNED.
   */
  @NonNull
  EChange setReportStored (long nID,
                           @NonNull @Nonempty String sLeaseOwner,
                           @NonNull ERunState eNewState,
                           @NonNull @Nonempty String sReportID,
                           int nItemCount,
                           @Nullable OffsetDateTime aItemsUntilDT,
                           @Nullable String sError);

  /**
   * Record a failed step of a run that the caller holds: the attempt count is increased, the error
   * and the time of the next attempt are set and the lease is released. The state is not changed.
   *
   * @param nID
   *        The run ID.
   * @param sLeaseOwner
   *        The ID of the holding instance. May neither be <code>null</code> nor empty.
   * @param sError
   *        The reason. May neither be <code>null</code> nor empty.
   * @param aRetryDelay
   *        The time from now until the next attempt. Must not be negative.
   * @return {@link EChange#CHANGED} if the run was updated, {@link EChange#UNCHANGED} if the caller
   *         does not hold the lease any more.
   */
  @NonNull
  EChange setStepFailed (long nID,
                         @NonNull @Nonempty String sLeaseOwner,
                         @NonNull @Nonempty String sError,
                         @NonNull Duration aRetryDelay);
}
