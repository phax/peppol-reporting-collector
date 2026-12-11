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
package com.helger.peppol.reportingcollector.notification;

import java.time.YearMonth;
import java.util.ServiceLoader;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsCopyOnWriteArrayList;
import com.helger.peppol.reportingcollector.api.notification.ICollectorLifecycleEventSPI;
import com.helger.peppol.reportingcollector.api.notification.ICollectorNotificationHandlerSPI;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingsupport.EPeppolReportType;

/**
 * Holds the handlers of the notification and lifecycle SPIs (ADR 0016) and gives access to them as
 * one handler each, that calls all registered ones. Without a registered handler every call does
 * nothing.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class CollectorNotificationManager
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorNotificationManager.class);

  private static final CommonsCopyOnWriteArrayList <ICollectorNotificationHandlerSPI> s_aNotificationHandlers = new CommonsCopyOnWriteArrayList <> ();
  private static final CommonsCopyOnWriteArrayList <ICollectorLifecycleEventSPI> s_aLifecycleHandlers = new CommonsCopyOnWriteArrayList <> ();
  private static final ICollectorNotificationHandlerSPI s_aNotifier = new NotificationHandlerDispatcher (s_aNotificationHandlers);
  private static final ICollectorLifecycleEventSPI s_aLifecycle = new LifecycleEventDispatcher (s_aLifecycleHandlers);

  private CollectorNotificationManager ()
  {}

  /**
   * Load the handlers via {@link ServiceLoader}, replacing the ones loaded before. Called once when
   * the application starts.
   */
  public static void initSPI ()
  {
    s_aNotificationHandlers.clear ();
    for (final ICollectorNotificationHandlerSPI aHandler : ServiceLoader.load (ICollectorNotificationHandlerSPI.class))
    {
      s_aNotificationHandlers.add (aHandler);
      LOGGER.info ("Found notification handler " + aHandler.getClass ().getName ());
    }
    s_aLifecycleHandlers.clear ();
    for (final ICollectorLifecycleEventSPI aHandler : ServiceLoader.load (ICollectorLifecycleEventSPI.class))
    {
      s_aLifecycleHandlers.add (aHandler);
      LOGGER.info ("Found lifecycle event handler " + aHandler.getClass ().getName ());
    }
  }

  /**
   * Register a notification handler in addition to the ones found via {@link ServiceLoader}.
   *
   * @param aHandler
   *        The handler. May not be <code>null</code>.
   */
  public static void registerNotificationHandler (@NonNull final ICollectorNotificationHandlerSPI aHandler)
  {
    ValueEnforcer.notNull (aHandler, "Handler");
    s_aNotificationHandlers.add (aHandler);
  }

  /**
   * @param aHandler
   *        The handler to remove. May not be <code>null</code>.
   */
  public static void unregisterNotificationHandler (@NonNull final ICollectorNotificationHandlerSPI aHandler)
  {
    ValueEnforcer.notNull (aHandler, "Handler");
    s_aNotificationHandlers.remove (aHandler);
  }

  /**
   * Register a lifecycle event handler in addition to the ones found via {@link ServiceLoader}.
   *
   * @param aHandler
   *        The handler. May not be <code>null</code>.
   */
  public static void registerLifecycleHandler (@NonNull final ICollectorLifecycleEventSPI aHandler)
  {
    ValueEnforcer.notNull (aHandler, "Handler");
    s_aLifecycleHandlers.add (aHandler);
  }

  /**
   * @param aHandler
   *        The handler to remove. May not be <code>null</code>.
   */
  public static void unregisterLifecycleHandler (@NonNull final ICollectorLifecycleEventSPI aHandler)
  {
    ValueEnforcer.notNull (aHandler, "Handler");
    s_aLifecycleHandlers.remove (aHandler);
  }

  /**
   * @return <code>true</code> if at least one notification handler is registered. Used to skip
   *         work that only serves the handlers.
   */
  public static boolean hasNotificationHandlers ()
  {
    return !s_aNotificationHandlers.isEmpty ();
  }

  /**
   * @return <code>true</code> if at least one lifecycle event handler is registered.
   */
  public static boolean hasLifecycleHandlers ()
  {
    return !s_aLifecycleHandlers.isEmpty ();
  }

  /**
   * @return The handler that calls all registered notification handlers. Never <code>null</code>.
   */
  @NonNull
  public static ICollectorNotificationHandlerSPI getNotifier ()
  {
    return s_aNotifier;
  }

  /**
   * @return The handler that calls all registered lifecycle event handlers. Never
   *         <code>null</code>.
   */
  @NonNull
  public static ICollectorLifecycleEventSPI getLifecycle ()
  {
    return s_aLifecycle;
  }

  /**
   * Tell the lifecycle event handlers about a run that was just created. The run is read again,
   * because its ID is only known after the insert; without a handler nothing is read.
   *
   * @param aRunMgr
   *        The run store. May not be <code>null</code>.
   * @param aPeriod
   *        The period of the run. May not be <code>null</code>.
   * @param eReportType
   *        The report type of the run. May not be <code>null</code>.
   * @param nGeneration
   *        The generation of the run.
   * @param sCreatedBy
   *        <code>scheduler</code> or the ID of the user. May not be <code>null</code>.
   */
  public static void notifyRunCreated (@NonNull final IRunManager aRunMgr,
                                       @NonNull final YearMonth aPeriod,
                                       @NonNull final EPeppolReportType eReportType,
                                       final int nGeneration,
                                       @NonNull final String sCreatedBy)
  {
    if (!hasLifecycleHandlers ())
      return;
    final CollectorRun aRun = aRunMgr.getRun (aPeriod, eReportType, nGeneration);
    if (aRun != null)
      s_aLifecycle.onRunCreated (aRun.getAsRunInfo (), sCreatedBy);
  }
}
