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
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.state.ESuccess;
import com.helger.config.fallback.IConfigWithFallback;

/**
 * A sending profile: the only way a report leaves the collector (ADR 0017). It hands a report over
 * to something that sends it to OpenPeppol, e.g. an Access Point. Created by an
 * {@link IReportSendingProfileProviderSPI}; one instance is used by all threads of the collector,
 * so an implementation must be thread-safe after the initialisation.
 * <p>
 * All methods may throw unchecked exceptions; the collector treats an exception of
 * {@link #sendReport(ReportToSend)} as a failed hand-over attempt and an exception of
 * {@link #queryDeliveryStatus(String)} as a failed query.
 *
 * @author Philip Helger
 */
public interface IReportSendingProfile
{
  /**
   * Read the configuration of the profile. Called once, before any other method.
   *
   * @param aConfig
   *        The configuration of the collector. Never <code>null</code>.
   * @param sKeyPrefix
   *        The prefix of the keys of this profile, <code>peppol.collector.sending.&lt;ID&gt;.</code>
   *        including the trailing dot. Never <code>null</code> nor empty.
   * @return {@link ESuccess#SUCCESS} if the profile is usable, {@link ESuccess#FAILURE} if not, which
   *         stops the start of the collector. The reason must be logged.
   */
  @NonNull
  ESuccess initFromConfiguration (@NonNull IConfigWithFallback aConfig, @NonNull @Nonempty String sKeyPrefix);

  /**
   * Hand one report over. The same report may be handed over again with the same message ID if the
   * outcome of a previous attempt is unknown to the collector (e.g. after a crash or a timeout); a
   * profile should use the message ID to avoid a second transmission where it can.
   *
   * @param aReport
   *        The report and all data needed to send it. Never <code>null</code>.
   * @return The outcome. Never <code>null</code>.
   */
  @NonNull
  ReportSendingResult sendReport (@NonNull ReportToSend aReport);

  /**
   * @return <code>true</code> if {@link #queryDeliveryStatus(String)} is supported. Without a status
   *         query, every replacement needs the confirmation of an operator (ADR 0017).
   */
  boolean isStatusQuerySupported ();

  /**
   * Query the delivery status of a report handed over before. Only called if
   * {@link #isStatusQuerySupported()} returns <code>true</code>.
   *
   * @param sMessageID
   *        The message ID the report was handed over with ({@link ReportToSend#getMessageID()}).
   *        Never <code>null</code> nor empty.
   * @return The delivery status, or <code>null</code> if the query failed (e.g. the receiver is not
   *         reachable) - the previous status is kept then.
   */
  @Nullable
  ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty String sMessageID);
}
