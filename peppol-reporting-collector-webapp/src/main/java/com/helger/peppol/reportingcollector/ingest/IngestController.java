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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.helger.base.string.StringHelper;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.config.OpenApiConfig;
import com.helger.peppol.reportingcollector.db.CollectorDBManager;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The HTTP ingest API <code>POST /api/reporting/items</code> (ADR 0004, Ingest API page). The body
 * is read here, with the size limit; everything else is done by the {@link IngestService}.
 *
 * @author Philip Helger
 */
@RestController
@Tag (name = "Reporting items", description = "Submission of Peppol Reporting items by the Access Points")
@SecurityRequirement (name = OpenApiConfig.SECURITY_SCHEME_NAME)
public class IngestController
{
  public static final String PATH = "/api/reporting/items";
  public static final String HEADER_X_TOKEN = "X-Token";

  private static final Logger LOGGER = LoggerFactory.getLogger (IngestController.class);
  private static final String EXAMPLE_ENVELOPE = "{\"version\":1,\"seatid\":\"POP000123\",\"sourceid\":\"5f0c6b1e-0a43-4d5c-9b0e-2c3e5c1f7a10\"," +
                                                 "\"data\":[{\"id\":\"0e5f3c2a-6f57-4a39-8d21-0c2b6b4f9a77\",\"item\":{\"version\":1," +
                                                 "\"exchangedt\":\"2026-11-04T10:15:30.123Z\",\"direction\":\"send\",\"c2id\":\"POP000123\"," +
                                                 "\"c3id\":\"POP000456\",\"dtidscheme\":\"busdox-docid-qns\"," +
                                                 "\"dtidvalue\":\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2::Invoice##urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0::2.1\"," +
                                                 "\"procidscheme\":\"cenbii-procid-ubl\",\"procidvalue\":\"urn:fdc:peppol.eu:2017:poacc:billing:01:1.0\"," +
                                                 "\"transportid\":\"peppol-transport-as4-v2_0\",\"c1cc\":\"AT\",\"enduserid\":\"9915:sender\"}}]}";

  private static ResponseEntity <String> _toResponse (final IngestResult aResult)
  {
    final ResponseEntity.BodyBuilder aBuilder = ResponseEntity.status (aResult.getStatusCode ());
    if (aResult.getJsonBody () == null)
      return aBuilder.build ();
    return aBuilder.contentType (MediaType.APPLICATION_JSON).body (aResult.getJsonBody ());
  }

  @PostMapping (path = PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation (summary = "Submit Peppol Reporting items",
              description = "Submits an envelope of 1 to 100 reporting items of one source, as sent by peppol-reporting-backend-httpclient. " +
                            "All checks run before anything is stored; the envelope is accepted or rejected as a whole. " +
                            "Items that are already stored for the source (same item ID) are counted as duplicates; the first stored version is kept. " +
                            "Items with a document type that is not eligible for reporting are skipped.",
              requestBody = @RequestBody (required = true,
                                          description = "The envelope (PeppolReportingEnvelope of peppol-reporting)",
                                          content = @Content (mediaType = MediaType.APPLICATION_JSON_VALUE,
                                                              examples = @ExampleObject (value = EXAMPLE_ENVELOPE))))
  @ApiResponses ({ @ApiResponse (responseCode = "200",
                                 description = "All items stored, already present or skipped: {\"version\":1,\"accepted\":n,\"duplicates\":m,\"rejected\":[]}",
                                 content = @Content (mediaType = MediaType.APPLICATION_JSON_VALUE)),
                   @ApiResponse (responseCode = "400",
                                 description = "At least one item is invalid (body lists them in \"rejected\", nothing stored), or the envelope cannot be parsed, " +
                                               "has a wrong version or a wrong Seat ID ({\"error\":\"...\"}). The client does not retry.",
                                 content = @Content (mediaType = MediaType.APPLICATION_JSON_VALUE)),
                   @ApiResponse (responseCode = "401",
                                 description = "Missing or unknown token, or disabled source. The client does not retry.",
                                 content = @Content (mediaType = MediaType.APPLICATION_JSON_VALUE)),
                   @ApiResponse (responseCode = "403",
                                 description = "The source ID of the envelope is not the one of the token. The client does not retry.",
                                 content = @Content (mediaType = MediaType.APPLICATION_JSON_VALUE)),
                   @ApiResponse (responseCode = "404",
                                 description = "The HTTP ingest API is disabled",
                                 content = @Content),
                   @ApiResponse (responseCode = "413",
                                 description = "The request is larger than the configured limit. The client does not retry.",
                                 content = @Content),
                   @ApiResponse (responseCode = "415",
                                 description = "The request is not JSON. The client does not retry.",
                                 content = @Content),
                   @ApiResponse (responseCode = "503",
                                 description = "The database is not available. The client retries with back-off.",
                                 content = @Content) })
  public ResponseEntity <String> submitItems (final HttpServletRequest aRequest) throws IOException
  {
    if (!CollectorConfig.isIngestHttpEnabled ())
      return ResponseEntity.notFound ().build ();

    final long nMaxBytes = CollectorConfig.getApiMaxRequestSizeBytes ();
    final long nContentLength = aRequest.getContentLengthLong ();
    if (nContentLength > nMaxBytes)
      return ResponseEntity.status (413).build ();

    final byte [] aBody;
    try (final InputStream aIS = aRequest.getInputStream ())
    {
      // Read one byte more than allowed to detect requests without or with a wrong content length
      aBody = aIS.readNBytes ((int) Math.min (nMaxBytes + 1, Integer.MAX_VALUE));
    }
    if (aBody.length > nMaxBytes)
      return ResponseEntity.status (413).build ();

    final String sSeatID = CollectorConfig.getSeatID ();
    if (StringHelper.isEmpty (sSeatID))
    {
      // Cannot happen after the startup check
      LOGGER.error ("The Seat ID is not configured");
      return ResponseEntity.status (503).build ();
    }

    final IngestService aService = new IngestService (CollectorDBManager.getSourceMgr (),
                                                      CollectorDBManager.getItemMgr (),
                                                      CollectorDBManager.getRunMgr (),
                                                      sSeatID);
    final IngestResult aResult = aService.ingest (aRequest.getHeader (HEADER_X_TOKEN),
                                                  new String (aBody, StandardCharsets.UTF_8));
    return _toResponse (aResult);
  }
}
