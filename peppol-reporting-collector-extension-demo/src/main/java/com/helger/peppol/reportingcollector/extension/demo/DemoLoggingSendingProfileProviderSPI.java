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
package com.helger.peppol.reportingcollector.extension.demo;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableObject;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfileProviderSPI;

/**
 * Demo implementation of {@link IReportSendingProfileProviderSPI}: provides the sending profile
 * {@value #ID}, selected with <code>peppol.collector.sending.profile=demo-logging</code>.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DemoLoggingSendingProfileProviderSPI implements IReportSendingProfileProviderSPI
{
  /** The ID of the profile */
  public static final String ID = "demo-logging";

  private static final Logger LOGGER = LoggerFactory.getLogger (DemoLoggingSendingProfileProviderSPI.class);

  public DemoLoggingSendingProfileProviderSPI ()
  {
    LOGGER.info ("[extension-demo] " +
                 DemoLoggingSendingProfileProviderSPI.class.getSimpleName () +
                 " was loaded via SPI");
  }

  @NonNull
  @Nonempty
  public String getID ()
  {
    return ID;
  }

  @NonNull
  @ReturnsMutableObject
  public IReportSendingProfile createSendingProfile ()
  {
    return new DemoLoggingSendingProfile ();
  }
}
