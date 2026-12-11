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
package com.helger.peppol.reportingcollector.startup;

import java.util.Comparator;
import java.util.ServiceLoader;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.peppol.reportingcollector.api.startup.ICollectorStartupCheckSPI;

/**
 * Provides all startup checks: the ones loaded via {@link ServiceLoader} (built-in ones are
 * registered the same way as the ones of extensions), ordered by their name - the
 * {@link ServiceLoader} order is not part of its contract.
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorStartupCheckManager
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorStartupCheckManager.class);

  private CollectorStartupCheckManager ()
  {}

  /**
   * @return All startup checks, ordered by their name. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <ICollectorStartupCheckSPI> getAllChecks ()
  {
    final ICommonsList <ICollectorStartupCheckSPI> ret = new CommonsArrayList <> ();
    for (final ICollectorStartupCheckSPI aCheck : ServiceLoader.load (ICollectorStartupCheckSPI.class))
    {
      LOGGER.info ("Found startup check '" + aCheck.getCheckName () + "' (" + aCheck.getClass ().getName () + ")");
      ret.add (aCheck);
    }
    ret.sort (Comparator.comparing (ICollectorStartupCheckSPI::getCheckName));
    return ret;
  }
}
