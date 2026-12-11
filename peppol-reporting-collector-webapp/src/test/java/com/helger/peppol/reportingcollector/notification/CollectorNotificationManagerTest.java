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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.helger.peppol.reportingcollector.api.notification.ICollectorLifecycleEventSPI;
import com.helger.peppol.reportingcollector.api.notification.ICollectorNotificationHandlerSPI;
import com.helger.peppol.reportingcollector.api.notification.ReportRunInfo;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;

/**
 * Test class for class {@link CollectorNotificationManager} and its dispatchers.
 *
 * @author Philip Helger
 */
public final class CollectorNotificationManagerTest
{
  private static final ReportRunInfo RUN = new ReportRunInfo (1, "tsr10", YearMonth.of (2026, 11), 1);

  private static Object _createThrowingHandler ()
  {
    return Proxy.newProxyInstance (CollectorNotificationManagerTest.class.getClassLoader (),
                                   new Class <?> [] { ICollectorNotificationHandlerSPI.class,
                                                      ICollectorLifecycleEventSPI.class },
                                   (aProxy, aMethod, aArgs) -> {
                                     throw new IllegalStateException ("Handler failure in the test");
                                   });
  }

  @Test
  public void testFailingNotificationHandlerDoesNotStopTheOthers ()
  {
    final RecordingHandler aFirst = new RecordingHandler ();
    final RecordingHandler aLast = new RecordingHandler ();
    new NotificationHandlerDispatcher (List.of (aFirst,
                                                (ICollectorNotificationHandlerSPI) _createThrowingHandler (),
                                                aLast)).onRunFailed (RUN, "x");
    assertEquals ("[onRunFailed tsr10 2026-11 1]", aFirst.getEvents ().toString ());
    assertEquals ("[onRunFailed tsr10 2026-11 1]", aLast.getEvents ().toString ());
  }

  @Test
  public void testFailingLifecycleHandlerDoesNotStopTheOthers ()
  {
    final RecordingHandler aFirst = new RecordingHandler ();
    final RecordingHandler aLast = new RecordingHandler ();
    new LifecycleEventDispatcher (List.of (aFirst,
                                           (ICollectorLifecycleEventSPI) _createThrowingHandler (),
                                           aLast)).onDeliveryStatusChanged (RUN, EReportDeliveryStatus.SENT, null);
    assertEquals ("[onDeliveryStatusChanged tsr10 2026-11 1 SENT]", aFirst.getEvents ().toString ());
    assertEquals ("[onDeliveryStatusChanged tsr10 2026-11 1 SENT]", aLast.getEvents ().toString ());
  }

  @Test
  public void testRegistration ()
  {
    final boolean bHadNotificationHandlers = CollectorNotificationManager.hasNotificationHandlers ();
    try (final RecordingHandler aHandler = RecordingHandler.register ())
    {
      assertTrue (CollectorNotificationManager.hasNotificationHandlers ());
      assertTrue (CollectorNotificationManager.hasLifecycleHandlers ());
      CollectorNotificationManager.getNotifier ().onSourceSilent ("src", null);
      CollectorNotificationManager.getLifecycle ().onEnvelopeStored ("src", 1, 2, 3);
      assertEquals ("[onSourceSilent src, onEnvelopeStored src 1 2 3]", aHandler.getEvents ().toString ());
    }
    assertEquals (Boolean.valueOf (bHadNotificationHandlers),
                  Boolean.valueOf (CollectorNotificationManager.hasNotificationHandlers ()));
  }
}
