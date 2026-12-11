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
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;

/**
 * The delivery status of a handed-over report, as reported by the status query of a sending profile
 * (ADR 0017). It is shown and gates replacements; it never changes the state of a run.
 *
 * @author Philip Helger
 */
public enum EReportDeliveryStatus implements IHasID <String>
{
  /** The AP has not finished the transmission yet */
  IN_PROGRESS ("IN_PROGRESS"),
  /** The AP sent the report successfully. Final. */
  SENT ("SENT"),
  /** The AP gave up on the transmission. Final. */
  FAILED ("FAILED"),
  /** The AP does not know the report, or answered with an unknown value. Not final. */
  UNKNOWN ("UNKNOWN");

  private final String m_sID;

  EReportDeliveryStatus (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * @return <code>true</code> if the status does not change any more.
   */
  public boolean isFinal ()
  {
    return this == SENT || this == FAILED;
  }

  @Nullable
  public static EReportDeliveryStatus getFromIDOrNull (@Nullable final String sID)
  {
    return EnumHelper.getFromIDOrNull (EReportDeliveryStatus.class, sID);
  }
}
