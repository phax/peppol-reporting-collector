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
package com.helger.peppol.reportingcollector.ingest;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.http.CHttp;
import com.helger.json.JsonObject;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponse;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponseJsonHelper;

/**
 * The outcome of one ingest request: the HTTP status code and the JSON body (Ingest API page,
 * "Responses").
 *
 * @author Philip Helger
 */
@Immutable
public final class IngestResult
{
  /** The error text of phoss AP for a missing or wrong token */
  public static final String ERROR_INVALID_TOKEN = "Invalid or missing API token";

  private final int m_nStatusCode;
  private final String m_sJsonBody;

  private IngestResult (final int nStatusCode, @Nullable final String sJsonBody)
  {
    m_nStatusCode = nStatusCode;
    m_sJsonBody = sJsonBody;
  }

  public int getStatusCode ()
  {
    return m_nStatusCode;
  }

  /**
   * @return The JSON body. May be <code>null</code> for responses without a body.
   */
  @Nullable
  public String getJsonBody ()
  {
    return m_sJsonBody;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("StatusCode", m_nStatusCode)
                                       .append ("JsonBody", m_sJsonBody)
                                       .getToString ();
  }

  /**
   * @param aResponse
   *        The submission response. May not be <code>null</code>.
   * @return HTTP 200 for an accepted, HTTP 400 for a rejected envelope.
   */
  @NonNull
  public static IngestResult createResponse (@NonNull final PeppolReportingSubmissionResponse aResponse)
  {
    return new IngestResult (aResponse.isAccepted () ? CHttp.HTTP_OK : CHttp.HTTP_BAD_REQUEST,
                             PeppolReportingSubmissionResponseJsonHelper.toJsonString (aResponse));
  }

  /**
   * @param nStatusCode
   *        The HTTP status code.
   * @param sError
   *        The error text, in English. May not be <code>null</code>.
   * @return A result with the body <code>{"error":"..."}</code>.
   */
  @NonNull
  public static IngestResult createError (final int nStatusCode, @NonNull final String sError)
  {
    return new IngestResult (nStatusCode, new JsonObject ().add ("error", sError).getAsJsonString ());
  }

  /**
   * @param nStatusCode
   *        The HTTP status code.
   * @return A result without a body.
   */
  @NonNull
  public static IngestResult createEmpty (final int nStatusCode)
  {
    return new IngestResult (nStatusCode, null);
  }
}
