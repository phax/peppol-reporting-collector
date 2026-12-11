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

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.style.UsedViaReflection;
import com.helger.base.exception.InitializationException;
import com.helger.config.fallback.ConfigWithFallback;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfileProviderSPI;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.scope.IScope;
import com.helger.scope.singleton.AbstractGlobalSingleton;

/**
 * Holds the sending profile of this deployment (ADR 0017) and the parties of the reports. The
 * profile is created and initialised once, when the application starts; a failure stops the
 * start.
 *
 * @author Philip Helger
 */
public final class CollectorSendingManager extends AbstractGlobalSingleton
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorSendingManager.class);

  private String m_sProfileID;
  private IReportSendingProfile m_aProfile;
  private ReportSendingParties m_aParties;

  @Deprecated (forRemoval = false)
  @UsedViaReflection
  public CollectorSendingManager ()
  {}

  @Override
  protected void onAfterInstantiation (@NonNull final IScope aScope)
  {
    final ErrorList aErrors = new ErrorList ();
    final ReportSendingParties aParties = ReportSendingParties.createFromConfig (aErrors);
    final String sProfileID = CollectorConfig.getSendingProfileID ();
    final IReportSendingProfileProviderSPI aProvider = SendingProfileProviders.findProvider (SendingProfileProviders.getAllProviders (),
                                                                                            sProfileID,
                                                                                            ReportSendingParties.CHECK_NAME,
                                                                                            aErrors);
    if (aErrors.containsAtLeastOneError ())
      throw new InitializationException ("Failed to set up the sending: " +
                                         aErrors.getFirstOrNull ().getErrorText (Locale.ROOT));

    final IReportSendingProfile aProfile = aProvider.createSendingProfile ();
    final String sKeyPrefix = CollectorConfig.SENDING_PROFILE_KEY_PREFIX + sProfileID + ".";
    // The profile gets the same configuration sources as the collector
    final ConfigWithFallback aConfig = new ConfigWithFallback (CollectorConfig.getConfig ()
                                                                              .getConfigurationValueProvider ());
    if (aProfile.initFromConfiguration (aConfig, sKeyPrefix).isFailure ())
      throw new InitializationException ("The sending profile '" +
                                         sProfileID +
                                         "' could not be initialised - check the configuration keys '" +
                                         sKeyPrefix +
                                         "*'");

    m_sProfileID = sProfileID;
    m_aProfile = aProfile;
    m_aParties = aParties;
    LOGGER.info ("Using the sending profile '" +
                 sProfileID +
                 "' (" +
                 (aProfile.isStatusQuerySupported () ? "with" : "without") +
                 " status query); " +
                 aParties);
  }

  @NonNull
  public static CollectorSendingManager getInstance ()
  {
    return getGlobalSingleton (CollectorSendingManager.class);
  }

  /**
   * @return The ID of the sending profile. Never <code>null</code>.
   */
  @NonNull
  public static String getProfileID ()
  {
    return getInstance ().m_sProfileID;
  }

  /**
   * @return The initialised sending profile. Never <code>null</code>.
   */
  @NonNull
  public static IReportSendingProfile getProfile ()
  {
    return getInstance ().m_aProfile;
  }

  /**
   * @return Sender, receiver and C1 country code of the reports. Never <code>null</code>.
   */
  @NonNull
  public static ReportSendingParties getParties ()
  {
    return getInstance ().m_aParties;
  }
}
