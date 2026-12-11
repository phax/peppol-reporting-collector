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
package com.helger.peppol.reportingcollector.sending.phossap;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.state.ESuccess;
import com.helger.base.string.StringHelper;
import com.helger.base.url.URLHelper;
import com.helger.config.fallback.IConfigWithFallback;
import com.helger.http.CHttp;
import com.helger.httpclient.HttpClientManager;
import com.helger.httpclient.HttpClientSettings;
import com.helger.httpclient.HttpClientSettingsConfig;
import com.helger.json.IJsonObject;
import com.helger.json.serialize.JsonReader;
import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.api.sending.EReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.IReportSendingProfile;
import com.helger.peppol.reportingcollector.api.sending.ReportDeliveryStatus;
import com.helger.peppol.reportingcollector.api.sending.ReportSendingResult;
import com.helger.peppol.reportingcollector.api.sending.ReportToSend;

/**
 * The built-in sending profile <code>phoss-ap</code> (ADR 0009): the report is submitted to the
 * outbound API of a phoss AP, which builds the SBDH and sends it via AS4; the delivery status is
 * queried with the status API of the same AP. HTTP and JSON only, no code of phoss AP.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class PhossAPSendingProfile implements IReportSendingProfile
{
  /** The value of <code>custom1</code> of every submitted transaction (Q33) */
  public static final String CUSTOM1 = "peppol-reporting-collector";
  /** The maximum number of characters read from a response of the phoss AP */
  public static final int MAX_RESPONSE_LENGTH = 10 * 1024 * 1024;
  /**
   * The default response timeout: the submit sends synchronously via AS4. It is shorter than the
   * default lease of a run.
   */
  public static final Timeout DEFAULT_RESPONSE_TIMEOUT = Timeout.ofMinutes (2);
  /** The maximum number of characters of a response body in an error text */
  public static final int MAX_ERROR_BODY_LENGTH = 500;
  /** The header with the API token of phoss AP */
  public static final String HEADER_TOKEN = "X-Token";

  private static final Logger LOGGER = LoggerFactory.getLogger (PhossAPSendingProfile.class);

  private String m_sBaseURL;
  private String m_sToken;
  private final HttpClientSettings m_aHCS = new HttpClientSettings ();

  /**
   * Status code and body of an HTTP response.
   */
  private record HttpAnswer (int code, @NonNull String body)
  {}

  public PhossAPSendingProfile ()
  {}

  @NonNull
  public ESuccess initFromConfiguration (@NonNull final IConfigWithFallback aConfig,
                                         @NonNull @Nonempty final String sKeyPrefix)
  {
    ValueEnforcer.notNull (aConfig, "Config");
    ValueEnforcer.notEmpty (sKeyPrefix, "KeyPrefix");

    final String sURLKey = sKeyPrefix + "url";
    final String sURL = StringHelper.trim (aConfig.getAsString (sURLKey));
    if (StringHelper.isEmpty (sURL))
    {
      LOGGER.error ("The URL of the phoss AP is missing - configure '" + sURLKey + "'");
      return ESuccess.FAILURE;
    }
    if (URLHelper.getAsURL (sURL) == null)
    {
      LOGGER.error ("The URL '" + sURL + "' of the phoss AP in '" + sURLKey + "' is invalid");
      return ESuccess.FAILURE;
    }

    final String sTokenKey = sKeyPrefix + "token";
    final String sToken = aConfig.getAsString (sTokenKey);
    if (StringHelper.isEmpty (sToken))
    {
      // Never log the value
      LOGGER.error ("The API token of the phoss AP is missing - configure '" + sTokenKey + "'");
      return ESuccess.FAILURE;
    }

    m_aHCS.setResponseTimeout (DEFAULT_RESPONSE_TIMEOUT);
    m_aHCS.setUserAgent ("peppol-reporting-collector/" + CCollectorVersion.BUILD_VERSION);
    // Keys "<prefix>http.*" overwrite the defaults
    HttpClientSettingsConfig.assignConfigValues (m_aHCS, aConfig, sKeyPrefix);
    // Never follow a redirect: the API token would be sent along, also to another host
    m_aHCS.setFollowRedirects (false);
    if (!sURL.regionMatches (true, 0, "https://", 0, 8))
      LOGGER.warn ("The URL '" +
                   sURL +
                   "' of the phoss AP does not use HTTPS - the API token is sent unencrypted; use this only within a protected network");

    m_sBaseURL = StringHelper.trimEndRepeatedly (sURL, '/');
    m_sToken = sToken;
    LOGGER.info ("Sending the reports to the phoss AP at '" + m_sBaseURL + "'");
    return ESuccess.SUCCESS;
  }

  @NonNull
  private static String _encodePathSegment (@NonNull final String s)
  {
    // URLEncoder encodes for forms, where a space is "+"
    return URLEncoder.encode (s, StandardCharsets.UTF_8).replace ("+", "%20");
  }

  /**
   * @param aReport
   *        The report. May not be <code>null</code>.
   * @return The submit URL with the encoded identifiers. Never <code>null</code>.
   */
  @NonNull
  @VisibleForTesting
  String getSubmitURL (@NonNull final ReportToSend aReport)
  {
    return m_sBaseURL +
           "/api/outbound/submit/" +
           _encodePathSegment (aReport.getSenderID ().getURIEncoded ()) +
           "/" +
           _encodePathSegment (aReport.getReceiverID ().getURIEncoded ()) +
           "/" +
           _encodePathSegment (aReport.getDocTypeID ().getURIEncoded ()) +
           "/" +
           _encodePathSegment (aReport.getProcessID ().getURIEncoded ()) +
           "/" +
           _encodePathSegment (aReport.getC1CountryCode ()) +
           "?sbdhInstanceID=" +
           _encodePathSegment (aReport.getMessageID ()) +
           "&custom1=" +
           _encodePathSegment (CUSTOM1);
  }

  @NonNull
  private HttpAnswer _execute (@NonNull final HttpUriRequestBase aRequest) throws IOException
  {
    aRequest.setHeader (HEADER_TOKEN, m_sToken);
    final HttpClientResponseHandler <HttpAnswer> aHandler = aResponse -> {
      final HttpEntity aEntity = aResponse.getEntity ();
      // Limited, so that a misbehaving AP cannot exhaust the memory
      final String sBody = aEntity == null ? ""
                                           : EntityUtils.toString (aEntity,
                                                                   StandardCharsets.UTF_8,
                                                                   MAX_RESPONSE_LENGTH);
      return new HttpAnswer (aResponse.getCode (), sBody);
    };
    try (final HttpClientManager aHttpClientMgr = HttpClientManager.create (m_aHCS))
    {
      return aHttpClientMgr.execute (aRequest, aHandler);
    }
  }

  @NonNull
  private static String _getBodyStart (@NonNull final String sBody)
  {
    if (sBody.isEmpty ())
      return "(empty body)";
    return sBody.length () <= MAX_ERROR_BODY_LENGTH ? sBody : sBody.substring (0, MAX_ERROR_BODY_LENGTH) + "...";
  }

  /**
   * phoss AP answers 422 in two cases: the transaction was stored but sending failed (the body is
   * the sending report and the AP retries), or the document was not accepted at all (the body has
   * an <code>errorMessage</code>, no transaction exists).
   *
   * @param sBody
   *        The response body. May not be <code>null</code>.
   * @return <code>true</code> if the body is a sending report of phase4.
   */
  @VisibleForTesting
  static boolean isSendingReport (@NonNull final String sBody)
  {
    final IJsonObject aJson = JsonReader.builder ().source (sBody).readAsObject ();
    return aJson != null && aJson.containsKey ("phase4Version");
  }

  @NonNull
  public ReportSendingResult sendReport (@NonNull final ReportToSend aReport)
  {
    ValueEnforcer.notNull (aReport, "Report");

    final String sURL = getSubmitURL (aReport);
    final HttpPost aPost = new HttpPost (sURL);
    aPost.setEntity (new StringEntity (aReport.getReportXML (),
                                       ContentType.APPLICATION_XML.withCharset (StandardCharsets.UTF_8)));
    LOGGER.info ("Submitting " +
                 aReport.getReportTypeID () +
                 " " +
                 aReport.getPeriod () +
                 " generation " +
                 aReport.getGeneration () +
                 " with SBDH instance ID '" +
                 aReport.getMessageID () +
                 "' to '" +
                 sURL +
                 "'");

    final HttpAnswer aAnswer;
    try
    {
      aAnswer = _execute (aPost);
    }
    catch (final IOException ex)
    {
      // The outcome is unknown - the next attempt sends again with the same SBDH instance ID
      return ReportSendingResult.notHandedOver ("The phoss AP could not be reached or did not answer: " +
                                                ex.getMessage () +
                                                " (" +
                                                ex.getClass ().getName () +
                                                ")");
    }

    switch (aAnswer.code ())
    {
      case CHttp.HTTP_OK:
        LOGGER.info ("The phoss AP sent the report with SBDH instance ID '" + aReport.getMessageID () + "'");
        return ReportSendingResult.handedOver (StringHelper.isNotEmpty (aAnswer.body ()) ? aAnswer.body ()
                                                                                         : "HTTP 200");
      case CHttp.HTTP_UNPROCESSABLE_CONTENT:
        if (isSendingReport (aAnswer.body ()))
        {
          // Stored in the AP, which retries on its own
          LOGGER.warn ("The phoss AP stored the report with SBDH instance ID '" +
                       aReport.getMessageID () +
                       "', but the first sending attempt failed - the AP retries");
          return ReportSendingResult.handedOver (aAnswer.body ());
        }
        return ReportSendingResult.notHandedOver ("The phoss AP did not accept the report (HTTP 422): " +
                                                  _getBodyStart (aAnswer.body ()));
      default:
        return ReportSendingResult.notHandedOver ("The phoss AP answered HTTP " +
                                                  aAnswer.code () +
                                                  ": " +
                                                  _getBodyStart (aAnswer.body ()));
    }
  }

  public boolean isStatusQuerySupported ()
  {
    return true;
  }

  /**
   * @param sStatus
   *        The <code>status</code> value of phoss AP. May be <code>null</code>.
   * @return The mapped status. Never <code>null</code>.
   */
  @NonNull
  @VisibleForTesting
  static EReportDeliveryStatus getMappedStatus (@Nullable final String sStatus)
  {
    if (sStatus == null)
      return EReportDeliveryStatus.UNKNOWN;

    return switch (sStatus)
    {
      case "sent" -> EReportDeliveryStatus.SENT;
      case "rejected", "permanently_failed" -> EReportDeliveryStatus.FAILED;
      case "pending", "sending", "failed", "recovering" -> EReportDeliveryStatus.IN_PROGRESS;
      default -> EReportDeliveryStatus.UNKNOWN;
    };
  }

  @Nullable
  public ReportDeliveryStatus queryDeliveryStatus (@NonNull @Nonempty final String sMessageID)
  {
    ValueEnforcer.notEmpty (sMessageID, "MessageID");

    final String sURL = m_sBaseURL + "/api/outbound/status/" + _encodePathSegment (sMessageID) + "?includeArchive=true";
    final HttpAnswer aAnswer;
    try
    {
      aAnswer = _execute (new HttpGet (sURL));
    }
    catch (final IOException ex)
    {
      LOGGER.warn ("Failed to query the status of SBDH instance ID '" +
                   sMessageID +
                   "' at the phoss AP: " +
                   ex.getMessage () +
                   " (" +
                   ex.getClass ().getName () +
                   ")");
      return null;
    }

    switch (aAnswer.code ())
    {
      case CHttp.HTTP_OK:
      {
        final IJsonObject aJson = JsonReader.builder ().source (aAnswer.body ()).readAsObject ();
        final String sStatus = aJson == null ? null : aJson.getAsString ("status");
        final EReportDeliveryStatus eStatus = getMappedStatus (sStatus);
        if (eStatus == EReportDeliveryStatus.UNKNOWN)
          LOGGER.warn ("The phoss AP answered the unknown status '" +
                       sStatus +
                       "' for SBDH instance ID '" +
                       sMessageID +
                       "'");
        return new ReportDeliveryStatus (eStatus,
                                         sStatus == null ? null
                                                         : StringHelper.getCutAfterLength (sStatus,
                                                                                           ReportDeliveryStatus.MAX_LEN_RAW_VALUE));
      }
      case CHttp.HTTP_NOT_FOUND:
        LOGGER.warn ("The phoss AP does not know the SBDH instance ID '" + sMessageID + "'");
        return new ReportDeliveryStatus (EReportDeliveryStatus.UNKNOWN, null);
      default:
        LOGGER.warn ("Failed to query the status of SBDH instance ID '" +
                     sMessageID +
                     "' at the phoss AP: HTTP " +
                     aAnswer.code () +
                     ": " +
                     _getBodyStart (aAnswer.body ()));
        return null;
    }
  }
}
