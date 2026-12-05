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

import java.time.Duration;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import com.helger.peppol.reportingcollector.db.CollectorDBManager;
import com.helger.peppol.reportingcollector.run.ReportCreator;
import com.helger.peppol.reportingcollector.run.ReportHandOver;
import com.helger.peppol.reportingcollector.run.RunWorker;
import com.helger.peppol.reportingcollector.sending.CollectorSendingManager;
import com.helger.scope.mgr.ScopeManager;

/**
 * Schedules the worker loop that processes the runs (ADR 0010), as phoss AP schedules its jobs.
 * Every instance runs it; the leases make sure that each run is processed by one instance at a
 * time.
 *
 * @author Philip Helger
 */
@Configuration
@EnableScheduling
public class SchedulerConfig implements SchedulingConfigurer
{
  private static final Logger LOGGER = LoggerFactory.getLogger (SchedulerConfig.class);

  private static void _runWorkerPass ()
  {
    // The database is set up together with the ph-oton global scope
    if (!ScopeManager.isGlobalScopePresent ())
    {
      LOGGER.info ("The application is not initialised (yet) - skipping the worker pass");
      return;
    }

    try
    {
      final RunWorker aWorker = new RunWorker (CollectorDBManager.getRunMgr (),
                                               new ReportCreator (CollectorDBManager.getItemMgr (),
                                                                  CollectorDBManager.getReportStorage (),
                                                                  CollectorConfig.getSeatID ()),
                                               new ReportHandOver (CollectorDBManager.getReportStorage (),
                                                                   CollectorDBManager.getReportStorageReader (),
                                                                   CollectorSendingManager.getProfileID (),
                                                                   CollectorSendingManager.getProfile (),
                                                                   CollectorSendingManager.getParties ()),
                                               CollectorConfig.getInstanceID (),
                                               CollectorConfig.getWorkerLease (),
                                               CollectorConfig.getSendingStatusInterval (),
                                               CollectorConfig.getSendingStatusMaxAge ());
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
    if (CollectorConfig.isWorkerEnabled ())
    {
      final Duration aInterval = CollectorConfig.getWorkerInterval ();
      LOGGER.info ("Scheduling the worker loop every " +
                   aInterval +
                   " with a lease of " +
                   CollectorConfig.getWorkerLease () +
                   " as instance '" +
                   CollectorConfig.getInstanceID () +
                   "'");
      // The first pass after one interval, when the application is up
      aTaskRegistrar.addFixedDelayTask (new FixedDelayTask (SchedulerConfig::_runWorkerPass, aInterval, aInterval));
    }
    else
      LOGGER.info ("The worker loop is disabled per configuration - this instance does not process runs");
  }
}
