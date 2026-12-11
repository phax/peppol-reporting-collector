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
package com.helger.peppol.reportingcollector.run;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.domain.CollectorRun;

/**
 * The hand-over of the reports through the sending profile of the deployment (ADR 0017), as used by
 * the {@link RunWorker}.
 *
 * @author Philip Helger
 */
public interface IReportHandOver
{
  /**
   * @return The ID of the sending profile, stored with every run handed over. Never
   *         <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  String getProfileID ();

  /**
   * @return <code>true</code> if the sending profile can query the delivery status.
   */
  boolean isStatusQuerySupported ();

  /**
   * Hand the stored report of a run over. Must not throw an exception.
   *
   * @param aRun
   *        The run with its stored report. May not be <code>null</code>.
   * @param sMessageID
   *        The message ID of the run. May neither be <code>null</code> nor empty.
   * @return The outcome. Never <code>null</code>.
   */
  @NonNull
  ReportHandOverResult handOver (@NonNull CollectorRun aRun, @NonNull @Nonempty String sMessageID);

  /**
   * Query the delivery status of a run handed over. Must not throw an exception.
   *
   * @param sMessageID
   *        The message ID of the run. May neither be <code>null</code> nor empty.
   * @return The status or <code>null</code> if the query failed.
   */
  @Nullable
  ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty String sMessageID);
}
