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
package com.helger.peppol.reportingcollector.sending;

import java.util.ServiceLoader;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfileProviderSPI;
import com.helger.peppol.reportingcollector.api.startup.CollectorStartupCheckError;

/**
 * Finds the sending profile providers registered via {@link ServiceLoader}: the built-in ones and
 * the ones of extensions (ADR 0016).
 *
 * @author Philip Helger
 */
@Immutable
public final class SendingProfileProviders
{
  private static final Logger LOGGER = LoggerFactory.getLogger (SendingProfileProviders.class);

  private SendingProfileProviders ()
  {}

  /**
   * @return All providers on the classpath. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <IReportSendingProfileProviderSPI> getAllProviders ()
  {
    final ICommonsList <IReportSendingProfileProviderSPI> ret = new CommonsArrayList <> ();
    for (final IReportSendingProfileProviderSPI aProvider : ServiceLoader.load (IReportSendingProfileProviderSPI.class))
      ret.add (aProvider);
    return ret;
  }

  /**
   * Find the provider with the provided ID. It must exist exactly once.
   *
   * @param aProviders
   *        The providers to search. May not be <code>null</code>.
   * @param sProfileID
   *        The ID of the profile. May neither be <code>null</code> nor empty.
   * @param sCheckName
   *        The name of the startup check for the findings. May neither be <code>null</code> nor
   *        empty.
   * @param aErrors
   *        Receives a finding if there is no or more than one provider. May not be
   *        <code>null</code>.
   * @return The provider or <code>null</code>.
   */
  @Nullable
  public static IReportSendingProfileProviderSPI findProvider (@NonNull final Iterable <? extends IReportSendingProfileProviderSPI> aProviders,
                                                               @NonNull @Nonempty final String sProfileID,
                                                               @NonNull @Nonempty final String sCheckName,
                                                               @NonNull final ErrorList aErrors)
  {
    ValueEnforcer.notNull (aProviders, "Providers");
    ValueEnforcer.notEmpty (sProfileID, "ProfileID");
    ValueEnforcer.notEmpty (sCheckName, "CheckName");
    ValueEnforcer.notNull (aErrors, "Errors");

    final ICommonsList <String> aAllIDs = new CommonsArrayList <> ();
    final ICommonsList <IReportSendingProfileProviderSPI> aMatching = new CommonsArrayList <> ();
    for (final IReportSendingProfileProviderSPI aProvider : aProviders)
    {
      LOGGER.info ("Found sending profile '" + aProvider.getID () + "' (" + aProvider.getClass ().getName () + ")");
      aAllIDs.add (aProvider.getID ());
      if (sProfileID.equals (aProvider.getID ()))
        aMatching.add (aProvider);
    }

    if (aMatching.isEmpty ())
    {
      aErrors.add (CollectorStartupCheckError.create (sCheckName,
                                                      "No sending profile with the ID '" +
                                                                  sProfileID +
                                                                  "' (configured in 'peppol.collector.sending.profile') is on the classpath - available: " +
                                                                  (aAllIDs.isEmpty () ? "none"
                                                                                      : StringImplode.getImploded (", ",
                                                                                                                   aAllIDs))));
      return null;
    }

    if (aMatching.size () > 1)
    {
      aErrors.add (CollectorStartupCheckError.create (sCheckName,
                                                      "The sending profile ID '" +
                                                                  sProfileID +
                                                                  "' is used by " +
                                                                  aMatching.size () +
                                                                  " providers: " +
                                                                  StringImplode.getImplodedMapped (", ",
                                                                                                   aMatching,
                                                                                                   x -> x.getClass ()
                                                                                                         .getName ())));
      return null;
    }

    return aMatching.getFirstOrNull ();
  }
}
