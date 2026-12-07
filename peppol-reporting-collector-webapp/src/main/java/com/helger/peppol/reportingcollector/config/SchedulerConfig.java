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
package com.helger.peppol.reportingcollector.config;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.notification.SourceSilenceCheck;
import com.helger.peppol.reportingcollector.run.ItemRetention;
import com.helger.peppol.reportingcollector.run.MonthlyRunTrigger;
import com.helger.peppol.reportingcollector.run.ReportCreator;
import com.helger.peppol.reportingcollector.run.ReportHandOver;
import com.helger.peppol.reportingcollector.run.RunWorker;
import com.helger.peppol.reportingcollector.run.RunWorkerSettings;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.scope.mgr.ScopeManager;

/**
 * Schedules the monthly trigger, the worker loop that processes the runs (ADR 0010, ADR 0011), the
 * retention job and the check for silent sources (ADR 0016), as
 * phoss AP schedules its jobs. Every instance runs them; the unique key of the runs makes the
 * trigger idempotent, and the leases make sure that each run is processed by one instance at a
 * time.
 *
 * @author Philip Helger
 */
@Configuration
@EnableScheduling
public class SchedulerConfig implements SchedulingConfigurer, DisposableBean
{
  /** The pause between two passes of the retention job */
  public static final Duration RETENTION_INTERVAL = Duration.ofHours (1);

  private static final Logger LOGGER = LoggerFactory.getLogger (SchedulerConfig.class);

  // Extends the leases while a step runs; daemon threads, so that it never blocks the shutdown
  private final ScheduledExecutorService m_aHeartbeatExecutor = Executors.newSingleThreadScheduledExecutor (r -> {
    final Thread ret = new Thread (r, "collector-lease-heartbeat");
    ret.setDaemon (true);
    return ret;
  });

  private static boolean _isApplicationInitialised (@NonNull final String sWhat)
  {
    // The database is set up together with the ph-oton global scope
    if (ScopeManager.isGlobalScopePresent ())
      return true;
    LOGGER.info ("The application is not initialised (yet) - skipping " + sWhat);
    return false;
  }

  private static void _runMonthlyTrigger ()
  {
    if (!_isApplicationInitialised ("the monthly trigger"))
      return;

    try
    {
      new MonthlyRunTrigger (CollectorDBManager.getRunMgr (),
                             Clock.systemUTC (),
                             CollectorConfig.getScheduleDayOfMonth (),
                             CollectorConfig.getScheduleHour (),
                             CollectorConfig.getScheduleMinute (),
                             CollectorConfig.getScheduleTimeZone (),
                             CollectorConfig.isScheduleHold ()).createDueRuns ();
    }
    catch (final RuntimeException ex)
    {
      // Keep the trigger alive
      LOGGER.error ("The monthly trigger failed", ex);
    }
  }

  private static void _runRetention ()
  {
    if (!_isApplicationInitialised ("the retention job"))
      return;

    try
    {
      new ItemRetention (CollectorDBManager.getItemMgr (),
                         CollectorDBManager.getRunMgr (),
                         Clock.systemUTC (),
                         CollectorConfig.getRetentionItemMonths ()).deleteExpiredItems ();
    }
    catch (final RuntimeException ex)
    {
      // Keep the job alive
      LOGGER.error ("The retention job failed", ex);
    }
  }

  private static void _runSilenceCheck ()
  {
    if (!_isApplicationInitialised ("the silence check"))
      return;

    try
    {
      new SourceSilenceCheck (CollectorDBManager.getSourceMgr (),
                              Clock.systemUTC (),
                              CollectorConfig.getCompletenessMaxSilence ()).notifySilentSources ();
    }
    catch (final RuntimeException ex)
    {
      // Keep the check alive
      LOGGER.error ("The silence check failed", ex);
    }
  }

  private void _runWorkerPass ()
  {
    if (!_isApplicationInitialised ("the worker pass"))
      return;

    try
    {
      final RunWorkerSettings aSettings = RunWorkerSettings.builder ()
                                                           .instanceID (CollectorConfig.getInstanceID ())
                                                           .lease (CollectorConfig.getWorkerLease ())
                                                           .statusInterval (CollectorConfig.getSendingStatusInterval ())
                                                           .statusMaxAge (CollectorConfig.getSendingStatusMaxAge ())
                                                           .completenessMaxSilence (CollectorConfig.getCompletenessMaxSilence ())
                                                           .completenessBlock (CollectorConfig.isCompletenessBlock ())
                                                           .sendingAlertAfter (CollectorConfig.getSendingAlertAfter ())
                                                           .build ();
      final RunWorker aWorker = new RunWorker (CollectorDBManager.getRunMgr (),
                                               CollectorDBManager.getSourceMgr (),
                                               new ReportCreator (CollectorDBManager.getItemMgr (),
                                                                  CollectorDBManager.getReportStorage (),
                                                                  CollectorConfig.getSeatID ()),
                                               new ReportHandOver (CollectorDBManager.getReportStorage (),
                                                                   CollectorDBManager.getReportStorageReader (),
                                                                   CollectorSendingManager.getProfileID (),
                                                                   CollectorSendingManager.getProfile (),
                                                                   CollectorSendingManager.getParties ()),
                                               m_aHeartbeatExecutor,
                                               Clock.systemUTC (),
                                               aSettings);
      final int nProcessed = aWorker.processAllDueRuns ();
      if (nProcessed > 0)
        LOGGER.info ("The worker processed " + nProcessed + " runs");
    }
    catch (final RuntimeException ex)
    {
      // Keep the loop alive
      LOGGER.error ("The worker pass failed", ex);
    }
  }

  public void configureTasks (@NonNull final ScheduledTaskRegistrar aTaskRegistrar)
  {
    final Duration aInterval = CollectorConfig.getWorkerInterval ();
    if (CollectorConfig.isScheduleEnabled ())
    {
      LOGGER.info ("Creating the runs of the previous month from day " +
                   CollectorConfig.getScheduleDayOfMonth () +
                   " " +
                   LocalTime.of (CollectorConfig.getScheduleHour (), CollectorConfig.getScheduleMinute ()) +
                   " (" +
                   CollectorConfig.getScheduleTimeZone ().getId () +
                   ") on, checked every " +
                   aInterval +
                   (CollectorConfig.isScheduleHold () ? "; the runs are held after the creation" : ""));
      aTaskRegistrar.addFixedDelayTask (new FixedDelayTask (SchedulerConfig::_runMonthlyTrigger, aInterval, aInterval));
    }
    else
      LOGGER.info ("The monthly trigger is disabled per configuration - the runs are only created by operators");

    final int nItemMonths = CollectorConfig.getRetentionItemMonths ();
    if (nItemMonths > 0)
    {
      LOGGER.info ("Deleting the items of a period " +
                   nItemMonths +
                   " months after both reports were handed over, checked every " +
                   RETENTION_INTERVAL);
      aTaskRegistrar.addFixedDelayTask (new FixedDelayTask (SchedulerConfig::_runRetention,
                                                            RETENTION_INTERVAL,
                                                            aInterval));
    }
    else
      LOGGER.info ("The deletion of old items is disabled per configuration");

    if (CollectorConfig.isWorkerEnabled ())
    {
      LOGGER.info ("Scheduling the worker loop every " +
                   aInterval +
                   " with a lease of " +
                   CollectorConfig.getWorkerLease () +
                   " as instance '" +
                   CollectorConfig.getInstanceID () +
                   "'" +
                   (CollectorConfig.isCompletenessBlock () ? "; the build waits for silent sources" : ""));
      // The first pass after one interval, when the application is up
      aTaskRegistrar.addFixedDelayTask (new FixedDelayTask (this::_runWorkerPass, aInterval, aInterval));
      // Silent sources for the notification handlers (ADR 0016)
      aTaskRegistrar.addFixedDelayTask (new FixedDelayTask (SchedulerConfig::_runSilenceCheck, aInterval, aInterval));
    }
    else
      LOGGER.info ("The worker loop is disabled per configuration - this instance does not process runs");
  }

  public void destroy ()
  {
    m_aHeartbeatExecutor.shutdownNow ();
  }
}
