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
package com.helger.peppol.reportingcollector.domain;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;

/**
 * The states of a reporting run (ADR 0010). The ID is stored in <code>rc_run.state</code>.
 *
 * @author Philip Helger
 */
public enum ERunState implements IHasID <String>
{
  /** Created by the scheduler or an operator */
  PLANNED ("PLANNED"),
  /** Report built, valid and stored */
  CREATED ("CREATED"),
  /** Schematron errors; the report is stored but never sent. Final. */
  INVALID ("INVALID"),
  /** Message ID stored, hand-over in progress, refused or unclear */
  SUBMITTING ("SUBMITTING"),
  /** The sending profile handed the report over. Final. */
  HANDED_OVER ("HANDED_OVER"),
  /** A replacement that was not handed over before the deadline. Final. */
  FAILED ("FAILED");

  private final String m_sID;

  ERunState (@NonNull @Nonempty final String sID)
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
   * @return <code>true</code> if no further transition leaves this state.
   */
  public boolean isFinal ()
  {
    return this == INVALID || this == HANDED_OVER || this == FAILED;
  }

  @Nullable
  public static ERunState getFromIDOrNull (@Nullable final String sID)
  {
    return EnumHelper.getFromIDOrNull (ERunState.class, sID);
  }
}
