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
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Set;
import java.util.function.Supplier;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.state.EChange;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.db.api.EDatabaseSystemType;
import com.helger.db.jdbc.callback.ConstantPreparedStatementDataProvider;
import com.helger.db.jdbc.executor.DBExecutor;
import com.helger.db.jdbc.executor.DBResultRow;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.ERunState;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * JDBC implementation of {@link IRunManager}. The lease claim is a conditional <code>UPDATE</code>:
 * of several instances that try to claim the same run, exactly one gets one affected row (ADR
 * 0010).
 *
 * @author Philip Helger
 */
public class RunManagerJdbc extends AbstractCollectorJdbcManager implements IRunManager
{
  /** The maximum number of candidates read per claim */
  private static final int CLAIM_CANDIDATES = 10;
  private static final String COLS = "id, period_year, period_month, report_type, generation, state, sending_profile, hold, item_count, items_until_dt," +
                                     " report_id, sending_report_id, delivery_status, delivery_status_raw, delivery_status_dt, release_confirmed_by, sbdh_instance_id," +
                                     " lease_owner, lease_until, attempt_count, next_attempt_dt, last_error, created_dt, submitted_dt, completed_dt, created_by," +
                                     " completeness_warning, completeness_override_by";

  private final String m_sTableName;
  private final String m_sCreateSQL;

  public RunManagerJdbc (@NonNull final Supplier <? extends DBExecutor> aDBExecSupplier,
                         @NonNull final String sTableNamePrefix,
                         @NonNull final Clock aClock,
                         @NonNull final EDatabaseSystemType eDBType)
  {
    super (aDBExecSupplier, sTableNamePrefix, aClock);
    ValueEnforcer.notNull (eDBType, "DBType");
    m_sTableName = getTableName ("rc_run");
    final String sInsert = "INSERT INTO " +
                           m_sTableName +
                           " (period_year, period_month, report_type, generation, state, hold, attempt_count, created_dt, created_by)" +
                           " VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)";
    m_sCreateSQL = switch (eDBType)
    {
      // 1 affected row = created, 0 = exists already
      case POSTGRESQL -> sInsert + " ON CONFLICT (period_year, period_month, report_type, generation) DO NOTHING";
      default -> throw new IllegalArgumentException ("The database type " +
                                                     eDBType.getID () +
                                                     " is not supported for runs");
    };
  }

  @NonNull
  private static CollectorRun _toRun (@NonNull final DBResultRow aRow)
  {
    return CollectorRun.builder ()
                       .id (aRow.getAsLong (0))
                       .period (YearMonth.of (aRow.getAsInt (1), aRow.getAsInt (2)))
                       .reportType (EPeppolReportType.getFromIDOrNull (aRow.getAsString (3)))
                       .generation (aRow.getAsInt (4))
                       .state (ERunState.getFromIDOrNull (aRow.getAsString (5)))
                       .sendingProfile (aRow.getAsString (6))
                       .hold (aRow.getAsBoolean (7))
                       .itemCount (aRow.getAsIntObj (8))
                       .itemsUntilDT (fromDB (aRow.getAsLocalDateTime (9)))
                       .reportID (aRow.getAsString (10))
                       .sendingReportID (aRow.getAsString (11))
                       .deliveryStatus (EReportDeliveryStatus.getFromIDOrNull (aRow.getAsString (12)))
                       .deliveryStatusRaw (aRow.getAsString (13))
                       .deliveryStatusDT (fromDB (aRow.getAsLocalDateTime (14)))
                       .releaseConfirmedBy (aRow.getAsString (15))
                       .sbdhInstanceID (aRow.getAsString (16))
                       .leaseOwner (aRow.getAsString (17))
                       .leaseUntil (fromDB (aRow.getAsLocalDateTime (18)))
                       .attemptCount (aRow.getAsInt (19))
                       .nextAttemptDT (fromDB (aRow.getAsLocalDateTime (20)))
                       .lastError (aRow.getAsString (21))
                       .createdDT (fromDB (aRow.getAsLocalDateTime (22)))
                       .submittedDT (fromDB (aRow.getAsLocalDateTime (23)))
                       .completedDT (fromDB (aRow.getAsLocalDateTime (24)))
                       .createdBy (aRow.getAsString (25))
                       .completenessWarning (aRow.getAsString (26))
                       .completenessOverrideBy (aRow.getAsString (27))
                       .build ();
  }

  @NonNull
  @ReturnsMutableCopy
  private ICommonsList <CollectorRun> _query (@NonNull final String sWhereAndOrder, @NonNull final Object... aParams)
  {
    final ICommonsList <DBResultRow> aRows = newExecutor ().queryAll ("SELECT " +
                                                                      COLS +
                                                                      " FROM " +
                                                                      m_sTableName +
                                                                      " " +
                                                                      sWhereAndOrder,
                                                                      new ConstantPreparedStatementDataProvider (aParams));
    final ICommonsList <CollectorRun> ret = new CommonsArrayList <> ();
    if (aRows != null)
      for (final DBResultRow aRow : aRows)
        ret.add (_toRun (aRow));
    return ret;
  }

  @NonNull
  private static String _getPlaceholders (final int nCount)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < nCount; ++i)
      aSB.append (i == 0 ? "?" : ", ?");
    return aSB.toString ();
  }

  @NonNull
  public EChange createRunIfAbsent (@NonNull final YearMonth aPeriod,
                                    @NonNull final EPeppolReportType eReportType,
                                    final int nGeneration,
                                    final boolean bHold,
                                    @NonNull @Nonempty final String sCreatedBy)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    ValueEnforcer.notNull (eReportType, "ReportType");
    ValueEnforcer.isGT0 (nGeneration, "Generation");
    ValueEnforcer.notEmpty (sCreatedBy, "CreatedBy");
    ValueEnforcer.isTrue (sCreatedBy.length () <= CollectorRun.MAX_LEN_CREATED_BY,
                          () -> "CreatedBy is longer than " + CollectorRun.MAX_LEN_CREATED_BY + " characters");

    final long nCreated = newExecutor ().insertOrUpdateOrDelete (m_sCreateSQL,
                                                                 new ConstantPreparedStatementDataProvider (Integer.valueOf (aPeriod.getYear ()),
                                                                                                            Integer.valueOf (aPeriod.getMonthValue ()),
                                                                                                            eReportType.getID (),
                                                                                                            Integer.valueOf (nGeneration),
                                                                                                            ERunState.PLANNED.getID (),
                                                                                                            Boolean.valueOf (bHold),
                                                                                                            toDB (now ()),
                                                                                                            sCreatedBy));
    return EChange.valueOf (nCreated == 1);
  }

  @Nullable
  public CollectorRun getRunOfID (final long nID)
  {
    return _query ("WHERE id=?", Long.valueOf (nID)).getFirstOrNull ();
  }

  @Nullable
  public CollectorRun getRun (@NonNull final YearMonth aPeriod,
                              @NonNull final EPeppolReportType eReportType,
                              final int nGeneration)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    ValueEnforcer.notNull (eReportType, "ReportType");
    return _query ("WHERE period_year=? AND period_month=? AND report_type=? AND generation=?",
                   Integer.valueOf (aPeriod.getYear ()),
                   Integer.valueOf (aPeriod.getMonthValue ()),
                   eReportType.getID (),
                   Integer.valueOf (nGeneration)).getFirstOrNull ();
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <CollectorRun> getAllRunsOfPeriod (@NonNull final YearMonth aPeriod)
  {
    ValueEnforcer.notNull (aPeriod, "Period");
    return _query ("WHERE period_year=? AND period_month=? ORDER BY report_type, generation",
                   Integer.valueOf (aPeriod.getYear ()),
                   Integer.valueOf (aPeriod.getMonthValue ()));
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <CollectorRun> getAllRuns (final int nMaxCount)
  {
    ValueEnforcer.isGT0 (nMaxCount, "MaxCount");
    return _query ("ORDER BY period_year DESC, period_month DESC, report_type, generation DESC LIMIT " + nMaxCount);
  }

  @Nullable
  private CollectorRun _claim (@NonNull @Nonempty final String sLeaseOwner,
                               @NonNull final Duration aLeaseDuration,
                               @NonNull final OffsetDateTime aNow,
                               @NonNull final String sDueCondition,
                               @NonNull final ICommonsList <Object> aDueParams)
  {
    final DBExecutor aExecutor = newExecutor ();
    final ICommonsList <DBResultRow> aCandidates = aExecutor.queryAll ("SELECT id FROM " +
                                                                       m_sTableName +
                                                                       " WHERE " +
                                                                       sDueCondition +
                                                                       " ORDER BY id LIMIT " +
                                                                       CLAIM_CANDIDATES,
                                                                       new ConstantPreparedStatementDataProvider (aDueParams.toArray ()));
    if (aCandidates != null)
      for (final DBResultRow aCandidate : aCandidates)
      {
        final Long aID = Long.valueOf (aCandidate.getAsLong (0));
        // Repeat the due condition: another instance may have claimed the run in between
        final ICommonsList <Object> aParams = new CommonsArrayList <> ();
        aParams.add (sLeaseOwner);
        aParams.add (toDB (aNow.plus (aLeaseDuration)));
        aParams.add (aID);
        aParams.addAll (aDueParams);
        final long nUpdated = aExecutor.insertOrUpdateOrDelete ("UPDATE " +
                                                                m_sTableName +
                                                                " SET lease_owner=?, lease_until=? WHERE id=? AND " +
                                                                sDueCondition,
                                                                new ConstantPreparedStatementDataProvider (aParams.toArray ()));
        if (nUpdated == 1)
          return getRunOfID (aID.longValue ());
      }
    return null;
  }

  @Nullable
  public CollectorRun claimNextDueRun (@NonNull @Nonempty final String sLeaseOwner,
                                       @NonNull final Duration aLeaseDuration,
                                       @NonNull @Nonempty final Set <ERunState> aStates)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notNull (aLeaseDuration, "LeaseDuration");
    ValueEnforcer.isTrue (aLeaseDuration.isPositive (), "LeaseDuration must be positive");
    ValueEnforcer.notEmptyNoNullValue (aStates, "States");

    final OffsetDateTime aNow = now ();
    // A held run stays in CREATED until an operator releases it
    final String sDueCondition = "state IN (" +
                                 _getPlaceholders (aStates.size ()) +
                                 ") AND NOT (state=? AND hold=TRUE)" +
                                 " AND (lease_until IS NULL OR lease_until < ?) AND (next_attempt_dt IS NULL OR next_attempt_dt <= ?)";
    final ICommonsList <Object> aDueParams = new CommonsArrayList <> ();
    // Stable order of the states, so that the statement text is reused
    for (final ERunState eState : ERunState.values ())
      if (aStates.contains (eState))
        aDueParams.add (eState.getID ());
    aDueParams.add (ERunState.CREATED.getID ());
    aDueParams.add (toDB (aNow));
    aDueParams.add (toDB (aNow));
    return _claim (sLeaseOwner, aLeaseDuration, aNow, sDueCondition, aDueParams);
  }

  @Nullable
  public CollectorRun claimNextStatusQuery (@NonNull @Nonempty final String sLeaseOwner,
                                            @NonNull final Duration aLeaseDuration,
                                            @NonNull final Duration aMaxAge)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notNull (aLeaseDuration, "LeaseDuration");
    ValueEnforcer.isTrue (aLeaseDuration.isPositive (), "LeaseDuration must be positive");
    ValueEnforcer.notNull (aMaxAge, "MaxAge");

    final OffsetDateTime aNow = now ();
    final String sDueCondition = "state=? AND next_attempt_dt IS NOT NULL AND next_attempt_dt <= ? AND submitted_dt >= ?" +
                                 " AND (lease_until IS NULL OR lease_until < ?)";
    final ICommonsList <Object> aDueParams = new CommonsArrayList <> ();
    aDueParams.add (ERunState.HANDED_OVER.getID ());
    aDueParams.add (toDB (aNow));
    aDueParams.add (toDB (aNow.minus (aMaxAge)));
    aDueParams.add (toDB (aNow));
    return _claim (sLeaseOwner, aLeaseDuration, aNow, sDueCondition, aDueParams);
  }

  @NonNull
  public EChange extendLease (final long nID,
                              @NonNull @Nonempty final String sLeaseOwner,
                              @NonNull final Duration aLeaseDuration)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notNull (aLeaseDuration, "LeaseDuration");
    ValueEnforcer.isTrue (aLeaseDuration.isPositive (), "LeaseDuration must be positive");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET lease_until=? WHERE id=? AND lease_owner=?",
                                                                 new ConstantPreparedStatementDataProvider (toDB (now ().plus (aLeaseDuration)),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange releaseLease (final long nID, @NonNull @Nonempty final String sLeaseOwner)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET lease_owner=NULL, lease_until=NULL WHERE id=? AND lease_owner=?",
                                                                 new ConstantPreparedStatementDataProvider (Long.valueOf (nID),
                                                                                                            sLeaseOwner));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setReportStored (final long nID,
                                  @NonNull @Nonempty final String sLeaseOwner,
                                  @NonNull final ERunState eNewState,
                                  @NonNull @Nonempty final String sReportID,
                                  final int nItemCount,
                                  @Nullable final OffsetDateTime aItemsUntilDT,
                                  @Nullable final String sError)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.isTrue (eNewState == ERunState.CREATED || eNewState == ERunState.INVALID,
                          () -> "The state " + eNewState + " does not follow on a stored report");
    ValueEnforcer.notEmpty (sReportID, "ReportID");
    ValueEnforcer.isGE0 (nItemCount, "ItemCount");

    // INVALID is final
    final OffsetDateTime aNow = now ();
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET state=?, report_id=?, item_count=?, items_until_dt=?, last_error=?, next_attempt_dt=NULL," +
                                                                 " completed_dt=?, lease_owner=NULL, lease_until=NULL" +
                                                                 " WHERE id=? AND lease_owner=? AND state=?",
                                                                 new ConstantPreparedStatementDataProvider (eNewState.getID (),
                                                                                                            sReportID,
                                                                                                            Integer.valueOf (nItemCount),
                                                                                                            toDB (aItemsUntilDT),
                                                                                                            sError,
                                                                                                            eNewState.isFinal () ? toDB (aNow)
                                                                                                                                 : null,
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.PLANNED.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setStepFailed (final long nID,
                                @NonNull @Nonempty final String sLeaseOwner,
                                @NonNull @Nonempty final String sError,
                                @NonNull final Duration aRetryDelay)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notEmpty (sError, "Error");
    ValueEnforcer.notNull (aRetryDelay, "RetryDelay");
    ValueEnforcer.isFalse (aRetryDelay.isNegative (), "RetryDelay must not be negative");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET attempt_count=attempt_count+1, last_error=?, next_attempt_dt=?, lease_owner=NULL, lease_until=NULL" +
                                                                 " WHERE id=? AND lease_owner=?",
                                                                 new ConstantPreparedStatementDataProvider (sError,
                                                                                                            toDB (now ().plus (aRetryDelay)),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setSubmitting (final long nID,
                                @NonNull @Nonempty final String sLeaseOwner,
                                @NonNull @Nonempty final String sMessageID,
                                @NonNull @Nonempty final String sSendingProfile)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notEmpty (sMessageID, "MessageID");
    ValueEnforcer.isTrue (sMessageID.length () <= CollectorRun.MAX_LEN_SBDH_INSTANCE_ID,
                          () -> "MessageID is longer than " + CollectorRun.MAX_LEN_SBDH_INSTANCE_ID + " characters");
    ValueEnforcer.notEmpty (sSendingProfile, "SendingProfile");
    ValueEnforcer.isTrue (sSendingProfile.length () <= CollectorRun.MAX_LEN_SENDING_PROFILE,
                          () -> "SendingProfile is longer than " + CollectorRun.MAX_LEN_SENDING_PROFILE + " characters");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET state=?, sbdh_instance_id=?, sending_profile=?" +
                                                                 " WHERE id=? AND lease_owner=? AND state IN (?, ?)",
                                                                 new ConstantPreparedStatementDataProvider (ERunState.SUBMITTING.getID (),
                                                                                                            sMessageID,
                                                                                                            sSendingProfile,
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.CREATED.getID (),
                                                                                                            ERunState.SUBMITTING.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setHandedOver (final long nID,
                                @NonNull @Nonempty final String sLeaseOwner,
                                @Nullable final String sSendingReportID,
                                @Nullable final Duration aStatusQueryDelay)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");

    final OffsetDateTime aNow = now ();
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET state=?, sending_report_id=?, last_error=NULL, next_attempt_dt=?, submitted_dt=?, completed_dt=?," +
                                                                 " lease_owner=NULL, lease_until=NULL" +
                                                                 " WHERE id=? AND lease_owner=? AND state=?",
                                                                 new ConstantPreparedStatementDataProvider (ERunState.HANDED_OVER.getID (),
                                                                                                            sSendingReportID,
                                                                                                            aStatusQueryDelay == null ? null
                                                                                                                                      : toDB (aNow.plus (aStatusQueryDelay)),
                                                                                                            toDB (aNow),
                                                                                                            toDB (aNow),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.SUBMITTING.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setDeliveryStatus (final long nID,
                                    @NonNull @Nonempty final String sLeaseOwner,
                                    @NonNull final EReportDeliveryStatus eStatus,
                                    @Nullable final String sStatusRaw,
                                    @Nullable final Duration aNextQueryDelay)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notNull (eStatus, "Status");

    final OffsetDateTime aNow = now ();
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET delivery_status=?, delivery_status_raw=?, delivery_status_dt=?, next_attempt_dt=?," +
                                                                 " lease_owner=NULL, lease_until=NULL" +
                                                                 " WHERE id=? AND lease_owner=? AND state=?",
                                                                 new ConstantPreparedStatementDataProvider (eStatus.getID (),
                                                                                                            sStatusRaw,
                                                                                                            toDB (aNow),
                                                                                                            aNextQueryDelay == null ? null
                                                                                                                                    : toDB (aNow.plus (aNextQueryDelay)),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.HANDED_OVER.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange postpone (final long nID, @NonNull @Nonempty final String sLeaseOwner, @Nullable final Duration aDelay)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    if (aDelay != null)
      ValueEnforcer.isFalse (aDelay.isNegative (), "Delay must not be negative");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET next_attempt_dt=?, lease_owner=NULL, lease_until=NULL WHERE id=? AND lease_owner=?",
                                                                 new ConstantPreparedStatementDataProvider (aDelay == null ? null
                                                                                                                           : toDB (now ().plus (aDelay)),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setReleaseConfirmed (final long nID, @NonNull @Nonempty final String sConfirmedBy)
  {
    ValueEnforcer.notEmpty (sConfirmedBy, "ConfirmedBy");
    ValueEnforcer.isTrue (sConfirmedBy.length () <= CollectorRun.MAX_LEN_RELEASE_CONFIRMED_BY,
                          () -> "ConfirmedBy is longer than " + CollectorRun.MAX_LEN_RELEASE_CONFIRMED_BY + " characters");

    // The next pass of the worker hands the run over; the lease is not needed
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET release_confirmed_by=?, next_attempt_dt=NULL" +
                                                                 " WHERE id=? AND state=? AND release_confirmed_by IS NULL",
                                                                 new ConstantPreparedStatementDataProvider (sConfirmedBy,
                                                                                                            Long.valueOf (nID),
                                                                                                            ERunState.CREATED.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setCompletenessWarning (final long nID,
                                         @NonNull @Nonempty final String sLeaseOwner,
                                         @Nullable final String sWarning)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");

    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET completeness_warning=? WHERE id=? AND lease_owner=? AND state=?",
                                                                 new ConstantPreparedStatementDataProvider (sWarning,
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.PLANNED.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setCompletenessOverride (final long nID, @NonNull @Nonempty final String sOverrideBy)
  {
    ValueEnforcer.notEmpty (sOverrideBy, "OverrideBy");
    ValueEnforcer.isTrue (sOverrideBy.length () <= CollectorRun.MAX_LEN_COMPLETENESS_OVERRIDE_BY,
                          () -> "OverrideBy is longer than " + CollectorRun.MAX_LEN_COMPLETENESS_OVERRIDE_BY + " characters");

    // The next pass of the worker builds the report; the lease is not needed
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET completeness_override_by=?, next_attempt_dt=NULL" +
                                                                 " WHERE id=? AND state=? AND completeness_override_by IS NULL",
                                                                 new ConstantPreparedStatementDataProvider (sOverrideBy,
                                                                                                            Long.valueOf (nID),
                                                                                                            ERunState.PLANNED.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setHold (final long nID, final boolean bHold)
  {
    // Only the hold flag changes; a run held by the worker at the moment keeps its lease
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET hold=? WHERE id=? AND state IN (?, ?) AND hold<>?",
                                                                 new ConstantPreparedStatementDataProvider (Boolean.valueOf (bHold),
                                                                                                            Long.valueOf (nID),
                                                                                                            ERunState.PLANNED.getID (),
                                                                                                            ERunState.CREATED.getID (),
                                                                                                            Boolean.valueOf (bHold)));
    return EChange.valueOf (nUpdated == 1);
  }

  @NonNull
  public EChange setFailed (final long nID, @NonNull @Nonempty final String sLeaseOwner, @NonNull @Nonempty final String sError)
  {
    ValueEnforcer.notEmpty (sLeaseOwner, "LeaseOwner");
    ValueEnforcer.notEmpty (sError, "Error");

    final OffsetDateTime aNow = now ();
    final long nUpdated = newExecutor ().insertOrUpdateOrDelete ("UPDATE " +
                                                                 m_sTableName +
                                                                 " SET state=?, last_error=?, next_attempt_dt=NULL, completed_dt=?, lease_owner=NULL, lease_until=NULL" +
                                                                 " WHERE id=? AND lease_owner=? AND state=?",
                                                                 new ConstantPreparedStatementDataProvider (ERunState.FAILED.getID (),
                                                                                                            sError,
                                                                                                            toDB (aNow),
                                                                                                            Long.valueOf (nID),
                                                                                                            sLeaseOwner,
                                                                                                            ERunState.CREATED.getID ()));
    return EChange.valueOf (nUpdated == 1);
  }
}
