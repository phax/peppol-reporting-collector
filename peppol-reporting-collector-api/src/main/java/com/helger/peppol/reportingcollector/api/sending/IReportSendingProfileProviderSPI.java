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
package com.helger.peppol.reportingcollector.api.sending;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIInterface;
import com.helger.annotation.style.ReturnsMutableObject;

/**
 * SPI that provides a sending profile (ADR 0017). Exactly one profile is used per deployment: the
 * one whose ID is configured in <code>peppol.collector.sending.profile</code>. The built-in profile
 * <code>phoss-ap</code> is registered the same way as the profiles of extensions.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface IReportSendingProfileProviderSPI
{
  /**
   * @return The stable ID of the profile, used in the configuration, e.g. <code>phoss-ap</code>.
   *         Never <code>null</code> nor empty. It is stored per run, so it must not change between
   *         versions.
   */
  @NonNull
  @Nonempty
  String getID ();

  /**
   * @return A new, not yet initialised sending profile. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableObject
  IReportSendingProfile createSendingProfile ();
}
