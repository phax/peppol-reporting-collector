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
package com.helger.peppol.reportingcollector.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.util.unit.DataSize;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.debug.GlobalDebug;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringHex;
import com.helger.base.string.StringParser;
import com.helger.config.ConfigFactory;
import com.helger.config.IConfig;
import com.helger.peppol.reporting.api.CPeppolReporting;
import com.helger.security.random.VerySecureRandom;

/**
 * Typed access to the configuration as contained in the <code>application.properties</code> file,
 * in system properties or in environment variables (ADR 0013).
 *
 * @author Philip Helger
 */
@Immutable
public final class CollectorConfig
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CollectorConfig.class);

  /** The default <code>max-age</code> of the HSTS header: one year */
  public static final long DEFAULT_HSTS_MAX_AGE_SECONDS = 31_536_000L;
  /** The default maximum size of an ingest API request */
  public static final DataSize DEFAULT_API_MAX_REQUEST_SIZE = DataSize.ofMegabytes (1);
  public static final Duration DEFAULT_WORKER_INTERVAL = Duration.ofMinutes (1);
  public static final Duration DEFAULT_WORKER_LEASE = Duration.ofMinutes (10);
  /** The maximum length of an instance ID (<code>rc_run.lease_owner</code>) */
  public static final int MAX_LEN_INSTANCE_ID = 64;
  /** The value of <code>peppol.collector.network</code> for the production network */
  public static final String NETWORK_PRODUCTION = "production";
  /** The value of <code>peppol.collector.network</code> for the test network */
  public static final String NETWORK_TEST = "test";
  /** The default receiver of the reports on the test network, as phoss AP uses it */
  public static final String DEFAULT_RECEIVER_TEST = "9915:helger";
  /** The ID of the default sending profile */
  public static final String DEFAULT_SENDING_PROFILE = "phoss-ap";
  /** The prefix of the keys of a sending profile; the profile ID and a dot follow */
  public static final String SENDING_PROFILE_KEY_PREFIX = "peppol.collector.sending.";
  public static final Duration DEFAULT_SENDING_STATUS_INTERVAL = Duration.ofMinutes (15);
  public static final Duration DEFAULT_SENDING_STATUS_MAX_AGE = Duration.ofDays (30);
  public static final boolean DEFAULT_SCHEDULE_ENABLED = true;
  public static final int DEFAULT_SCHEDULE_DAY_OF_MONTH = 3;
  public static final int DEFAULT_SCHEDULE_HOUR = 6;
  public static final int DEFAULT_SCHEDULE_MINUTE = 7;
  public static final ZoneId DEFAULT_SCHEDULE_TIME_ZONE = ZoneOffset.UTC;
  public static final Duration DEFAULT_COMPLETENESS_MAX_SILENCE = Duration.ofDays (7);
  public static final int DEFAULT_SENDING_ALERT_AFTER = 5;
  public static final Duration DEFAULT_READY_TIMEOUT = Duration.ofSeconds (2);
  public static final int DEFAULT_RETENTION_ITEM_MONTHS = 13;

  private CollectorConfig ()
  {}

  @NonNull
  public static IConfig getConfig ()
  {
    return ConfigFactory.getDefaultConfig ();
  }

  @Nullable
  public static String getGlobalDebug ()
  {
    return getConfig ().getAsString ("global.debug");
  }

  @Nullable
  public static String getGlobalProduction ()
  {
    return getConfig ().getAsString ("global.production");
  }

  @Nullable
  public static String getDataPath ()
  {
    return getConfig ().getAsString ("global.datapath");
  }

  public static boolean isCheckFileAccess ()
  {
    return getConfig ().getAsBoolean ("webapp.checkfileaccess", false);
  }

  public static boolean isTestVersion ()
  {
    return getConfig ().getAsBoolean ("webapp.testversion", GlobalDebug.isDebugMode ());
  }

  /**
   * @return The initial password of the predefined administrator user, as used when the user is
   *         created the first time. May be <code>null</code> or empty if not configured.
   */
  @Nullable
  public static String getInitialAdminPassword ()
  {
    return getConfig ().getAsString ("peppol.collector.admin.initial-password");
  }

  /**
   * @return <code>true</code> if the application must refuse to start in production mode
   *         (<code>global.production=true</code>) as long as the predefined administrator still has
   *         the default password. Defaults to <code>true</code>.
   */
  public static boolean isRefuseDefaultAdminPasswordInProduction ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.admin.refuse-default-password-in-production", true);
  }

  /**
   * @return <code>true</code> if the header <code>Strict-Transport-Security</code> should be sent.
   *         Defaults to <code>false</code>, because the header is only valid over HTTPS and should
   *         only be sent if the application is reachable via HTTPS only (e.g. behind a TLS
   *         terminating proxy).
   */
  public static boolean isHstsEnabled ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.security.hsts.enabled", false);
  }

  /**
   * @return The <code>max-age</code> in seconds of the HSTS header. Defaults to one year.
   */
  public static long getHstsMaxAgeSeconds ()
  {
    final long ret = getConfig ().getAsLong ("peppol.collector.security.hsts.max-age-seconds",
                                             DEFAULT_HSTS_MAX_AGE_SECONDS);
    return ret >= 0 ? ret : DEFAULT_HSTS_MAX_AGE_SECONDS;
  }

  /**
   * @return The Seat ID of the reporting service provider of this deployment (ADR 0003), e.g.
   *         <code>POP000123</code>. May be <code>null</code> or empty if not configured, which the
   *         startup check <code>seat-id</code> refuses.
   */
  @Nullable
  public static String getSeatID ()
  {
    return getConfig ().getAsString ("peppol.collector.seatid");
  }

  /**
   * @return <code>true</code> if the HTTP ingest API <code>POST /api/reporting/items</code> is
   *         enabled. Defaults to <code>true</code>.
   */
  public static boolean isIngestHttpEnabled ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.ingest.http.enabled", true);
  }

  /**
   * @return The maximum size in bytes of an ingest API request; larger requests are refused with
   *         HTTP 413. Configured in the syntax of Spring Boot, e.g. <code>1MB</code> or
   *         <code>512KB</code>. Defaults to 1 MB.
   */
  public static long getApiMaxRequestSizeBytes ()
  {
    final String sKey = "peppol.collector.api.max-request-size";
    final String sValue = getConfig ().getAsString (sKey);
    if (StringHelper.isNotEmpty (sValue))
    {
      try
      {
        final long ret = DataSize.parse (sValue.trim ()).toBytes ();
        if (ret > 0)
          return ret;
        LOGGER.warn ("The configuration property '" + sKey + "' must be positive - using the default");
      }
      catch (final IllegalArgumentException ex)
      {
        LOGGER.warn ("The configuration property '" +
                     sKey +
                     "' has the invalid value '" +
                     sValue +
                     "' - using the default");
      }
    }
    return DEFAULT_API_MAX_REQUEST_SIZE.toBytes ();
  }

  @NonNull
  private static Duration _getPositiveDuration (@NonNull final String sKey, @NonNull final Duration aDefault)
  {
    final String sValue = getConfig ().getAsString (sKey);
    if (StringHelper.isNotEmpty (sValue))
    {
      try
      {
        final Duration ret = DurationStyle.detectAndParse (sValue.trim ());
        if (ret.isPositive ())
          return ret;
        LOGGER.warn ("The configuration property '" + sKey + "' must be positive - using the default");
      }
      catch (final IllegalArgumentException ex)
      {
        LOGGER.warn ("The configuration property '" +
                     sKey +
                     "' has the invalid value '" +
                     sValue +
                     "' - using the default");
      }
    }
    return aDefault;
  }

  /**
   * @return <code>true</code> if this instance runs the worker loop that processes the runs.
   *         Defaults to <code>true</code>.
   */
  public static boolean isWorkerEnabled ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.worker.enabled", true);
  }

  /**
   * @return The pause between two passes of the worker loop. Configured in the syntax of Spring
   *         Boot, e.g. <code>1m</code> or <code>30s</code>. Defaults to 1 minute.
   */
  @NonNull
  public static Duration getWorkerInterval ()
  {
    return _getPositiveDuration ("peppol.collector.worker.interval", DEFAULT_WORKER_INTERVAL);
  }

  /**
   * @return The lease length of a claimed run. Defaults to 10 minutes.
   */
  @NonNull
  public static Duration getWorkerLease ()
  {
    return _getPositiveDuration ("peppol.collector.worker.lease", DEFAULT_WORKER_LEASE);
  }

  /**
   * @return The C1 country code used when sending the reports: the country where the reporting
   *         service provider is domiciled. May be <code>null</code> if not configured, which the
   *         startup check <code>sending</code> refuses.
   */
  @Nullable
  public static String getCountryCode ()
  {
    return getConfig ().getAsString ("peppol.collector.countrycode");
  }

  /**
   * @return The configured Peppol network, {@value #NETWORK_PRODUCTION} or {@value #NETWORK_TEST}.
   *         Defaults to {@value #NETWORK_TEST}. Any other value is refused by the startup check
   *         <code>sending</code>.
   */
  @NonNull
  public static String getNetwork ()
  {
    final String ret = StringHelper.trim (getConfig ().getAsString ("peppol.collector.network"));
    return StringHelper.isNotEmpty (ret) ? ret : NETWORK_TEST;
  }

  /**
   * @return <code>true</code> if the reports are sent on the production network.
   */
  public static boolean isProductionNetwork ()
  {
    return NETWORK_PRODUCTION.equals (getNetwork ());
  }

  /**
   * @return The receiver participant of the reports, without scheme: the configured value, else
   *         OpenPeppol (<code>9925:be0848934496</code>) on the production network and
   *         {@value #DEFAULT_RECEIVER_TEST} on the test network. Never <code>null</code>.
   */
  @NonNull
  public static String getReceiver ()
  {
    final String ret = StringHelper.trim (getConfig ().getAsString ("peppol.collector.receiver"));
    if (StringHelper.isNotEmpty (ret))
      return ret;
    return isProductionNetwork () ? CPeppolReporting.OPENPEPPOL_PARTICIPANT_ID : DEFAULT_RECEIVER_TEST;
  }

  /**
   * @return The ID of the sending profile (ADR 0017). Defaults to
   *         {@value #DEFAULT_SENDING_PROFILE}. Never <code>null</code>.
   */
  @NonNull
  public static String getSendingProfileID ()
  {
    final String ret = StringHelper.trim (getConfig ().getAsString ("peppol.collector.sending.profile"));
    return StringHelper.isNotEmpty (ret) ? ret : DEFAULT_SENDING_PROFILE;
  }

  /**
   * @return How often the delivery status of a handed-over run is queried. Defaults to 15 minutes.
   */
  @NonNull
  public static Duration getSendingStatusInterval ()
  {
    return _getPositiveDuration ("peppol.collector.sending.status-interval", DEFAULT_SENDING_STATUS_INTERVAL);
  }

  /**
   * @return How long after the hand-over the delivery status is queried at most. Defaults to 30
   *         days.
   */
  @NonNull
  public static Duration getSendingStatusMaxAge ()
  {
    return _getPositiveDuration ("peppol.collector.sending.status-max-age", DEFAULT_SENDING_STATUS_MAX_AGE);
  }

  private static int _getIntInRange (@NonNull final String sKey, final int nMin, final int nMax, final int nDefault)
  {
    final String sValue = StringHelper.trim (getConfig ().getAsString (sKey));
    if (StringHelper.isNotEmpty (sValue))
    {
      final int ret = StringParser.parseInt (sValue, Integer.MIN_VALUE);
      if (ret >= nMin && ret <= nMax)
        return ret;
      LOGGER.warn ("The configuration property '" +
                   sKey +
                   "' has the invalid value '" +
                   sValue +
                   "' (allowed: " +
                   nMin +
                   " to " +
                   nMax +
                   ") - using the default " +
                   nDefault);
    }
    return nDefault;
  }

  /**
   * @return <code>true</code> if the runs of the previous month are created automatically (ADR
   *         0011). Defaults to {@value #DEFAULT_SCHEDULE_ENABLED}.
   */
  public static boolean isScheduleEnabled ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.schedule.enabled", DEFAULT_SCHEDULE_ENABLED);
  }

  /**
   * @return The day of the month on which the runs of the previous month are created, 1 to 15.
   *         Defaults to {@value #DEFAULT_SCHEDULE_DAY_OF_MONTH}.
   */
  public static int getScheduleDayOfMonth ()
  {
    return _getIntInRange ("peppol.collector.schedule.day-of-month", 1, 15, DEFAULT_SCHEDULE_DAY_OF_MONTH);
  }

  /**
   * @return The hour of the day on which the runs are created, 0 to 23. Defaults to
   *         {@value #DEFAULT_SCHEDULE_HOUR}.
   */
  public static int getScheduleHour ()
  {
    return _getIntInRange ("peppol.collector.schedule.hour", 0, 23, DEFAULT_SCHEDULE_HOUR);
  }

  /**
   * @return The minute of the hour on which the runs are created, 0 to 59. Defaults to
   *         {@value #DEFAULT_SCHEDULE_MINUTE}.
   */
  public static int getScheduleMinute ()
  {
    return _getIntInRange ("peppol.collector.schedule.minute", 0, 59, DEFAULT_SCHEDULE_MINUTE);
  }

  /**
   * @return The time zone of the schedule. Defaults to UTC. Never <code>null</code>.
   */
  @NonNull
  public static ZoneId getScheduleTimeZone ()
  {
    final String sKey = "peppol.collector.schedule.time-zone";
    final String sValue = StringHelper.trim (getConfig ().getAsString (sKey));
    if (StringHelper.isNotEmpty (sValue))
    {
      try
      {
        return ZoneId.of (sValue);
      }
      catch (final DateTimeException ex)
      {
        LOGGER.warn ("The configuration property '" +
                     sKey +
                     "' has the invalid value '" +
                     sValue +
                     "' - using the default " +
                     DEFAULT_SCHEDULE_TIME_ZONE.getId ());
      }
    }
    return DEFAULT_SCHEDULE_TIME_ZONE;
  }

  /**
   * @return <code>true</code> if the runs created by the schedule stop at CREATED until an operator
   *         releases them. Defaults to <code>false</code>.
   */
  public static boolean isScheduleHold ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.schedule.hold", false);
  }

  /**
   * @return The time after which an enabled source without submission is reported as silent before
   *         a report is built. Defaults to 7 days.
   */
  @NonNull
  public static Duration getCompletenessMaxSilence ()
  {
    return _getPositiveDuration ("peppol.collector.completeness.max-silence", DEFAULT_COMPLETENESS_MAX_SILENCE);
  }

  /**
   * @return <code>true</code> if a report is only built when every enabled source submitted after
   *         the end of the period, or an operator overrides it. Defaults to <code>false</code>.
   */
  public static boolean isCompletenessBlock ()
  {
    return getConfig ().getAsBoolean ("peppol.collector.completeness.block", false);
  }

  /**
   * @return The number of failed hand-over attempts after which a run in SUBMITTING is shown as an
   *         error. Defaults to {@value #DEFAULT_SENDING_ALERT_AFTER}.
   */
  public static int getSendingAlertAfter ()
  {
    return _getIntInRange ("peppol.collector.sending.alert-after", 1, Integer.MAX_VALUE, DEFAULT_SENDING_ALERT_AFTER);
  }

  /**
   * @return The time limit of the readiness check <code>/ready</code>; a check that takes longer
   *         answers "not ready". Defaults to 2 seconds.
   */
  @NonNull
  public static Duration getReadyTimeout ()
  {
    return _getPositiveDuration ("peppol.collector.ready.timeout", DEFAULT_READY_TIMEOUT);
  }

  /**
   * @return The number of months after the hand-over of both reports of a period after which its
   *         items are deleted (ADR 0006); 0 disables the deletion. Defaults to
   *         {@value #DEFAULT_RETENTION_ITEM_MONTHS}.
   */
  public static int getRetentionItemMonths ()
  {
    return _getIntInRange ("peppol.collector.retention.item-months", 0, 1200, DEFAULT_RETENTION_ITEM_MONTHS);
  }

  private static final class DefaultInstanceIDHolder
  {
    static final String DEFAULT_INSTANCE_ID = _createDefaultInstanceID ();

    @NonNull
    private static String _createDefaultInstanceID ()
    {
      String sHostName;
      try
      {
        sHostName = InetAddress.getLocalHost ().getHostName ();
      }
      catch (final UnknownHostException ex)
      {
        LOGGER.warn ("Failed to determine the host name - using 'collector' in the instance ID");
        sHostName = "collector";
      }
      final byte [] aRandom = new byte [4];
      VerySecureRandom.getInstance ().nextBytes (aRandom);
      final String sSuffix = "-" + StringHex.getHexEncoded (aRandom);
      return StringHelper.getCutAfterLength (sHostName, MAX_LEN_INSTANCE_ID - sSuffix.length ()) + sSuffix;
    }
  }

  /**
   * @return The ID of this instance, used as the lease owner of the runs (ADR 0010): the configured
   *         value, else the host name plus a random suffix created at start. Never
   *         <code>null</code>.
   */
  @NonNull
  public static String getInstanceID ()
  {
    final String sKey = "peppol.collector.instance-id";
    final String sValue = StringHelper.trim (getConfig ().getAsString (sKey));
    if (StringHelper.isNotEmpty (sValue))
    {
      if (sValue.length () <= MAX_LEN_INSTANCE_ID)
        return sValue;
      LOGGER.warn ("The configuration property '" +
                   sKey +
                   "' is longer than " +
                   MAX_LEN_INSTANCE_ID +
                   " characters - using the default");
    }
    return DefaultInstanceIDHolder.DEFAULT_INSTANCE_ID;
  }
}
