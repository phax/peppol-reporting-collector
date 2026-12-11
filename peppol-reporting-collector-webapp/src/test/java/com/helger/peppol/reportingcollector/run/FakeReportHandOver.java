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

import java.util.function.Function;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.domain.CollectorRun;

/**
 * An {@link IReportHandOver} for the tests: the outcomes are set by the test, the calls are
 * recorded.
 *
 * @author Philip Helger
 */
final class FakeReportHandOver implements IReportHandOver
{
  private final String m_sProfileID;
  private final boolean m_bStatusQuerySupported;
  private final ICommonsList <String> m_aHandedOverMessageIDs = new CommonsArrayList <> ();
  private final ICommonsList <String> m_aQueriedMessageIDs = new CommonsArrayList <> ();
  private Function <CollectorRun, ReportHandOverResult> m_aHandOver = x -> {
    throw new IllegalStateException ("Must not be called");
  };
  private ReportDeliveryStatus m_aStatus;

  FakeReportHandOver (@NonNull final String sProfileID, final boolean bStatusQuerySupported)
  {
    m_sProfileID = sProfileID;
    m_bStatusQuerySupported = bStatusQuerySupported;
  }

  @NonNull
  FakeReportHandOver setHandOver (@NonNull final Function <CollectorRun, ReportHandOverResult> aHandOver)
  {
    m_aHandOver = aHandOver;
    return this;
  }

  @NonNull
  FakeReportHandOver setStatus (@Nullable final ReportDeliveryStatus aStatus)
  {
    m_aStatus = aStatus;
    return this;
  }

  @NonNull
  ICommonsList <String> getHandedOverMessageIDs ()
  {
    return m_aHandedOverMessageIDs;
  }

  @NonNull
  ICommonsList <String> getQueriedMessageIDs ()
  {
    return m_aQueriedMessageIDs;
  }

  @NonNull
  @Nonempty
  public String getProfileID ()
  {
    return m_sProfileID;
  }

  public boolean isStatusQuerySupported ()
  {
    return m_bStatusQuerySupported;
  }

  @NonNull
  public ReportHandOverResult handOver (@NonNull final CollectorRun aRun, @NonNull @Nonempty final String sMessageID)
  {
    m_aHandedOverMessageIDs.add (sMessageID);
    return m_aHandOver.apply (aRun);
  }

  @Nullable
  public ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty final String sMessageID)
  {
    m_aQueriedMessageIDs.add (sMessageID);
    return m_aStatus;
  }
}
