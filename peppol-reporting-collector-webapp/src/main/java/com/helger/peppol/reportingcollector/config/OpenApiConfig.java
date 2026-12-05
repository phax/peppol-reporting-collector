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

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.helger.peppol.reportingcollector.api.CCollectorVersion;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;

/**
 * Top-level metadata of the OpenAPI description of the ingest API, as in phoss AP (ADR 0004). The
 * description is produced at runtime by springdoc-openapi at <code>/openapi/v3/api-docs</code> and
 * <code>/openapi/v3/api-docs.yaml</code>; no UI is bundled.
 *
 * @author Philip Helger
 */
@Configuration
@SecurityScheme (name = OpenApiConfig.SECURITY_SCHEME_NAME,
                 type = SecuritySchemeType.APIKEY,
                 in = SecuritySchemeIn.HEADER,
                 paramName = "X-Token",
                 description = "The token of the source, shown once when the source was created or its token was replaced in the collector UI.")
public class OpenApiConfig
{
  /** Name referenced by <code>@SecurityRequirement</code> on the protected controllers */
  public static final String SECURITY_SCHEME_NAME = "SourceToken";

  @Bean
  public OpenAPI collectorOpenAPI ()
  {
    return new OpenAPI ().info (new Info ().title ("Peppol Reporting Collector API")
                                           .description ("Receives Peppol Reporting items from the Access Points of one service provider " +
                                                         "(server side of peppol-reporting-backend-httpclient).")
                                           .version (CCollectorVersion.BUILD_VERSION)
                                           .license (new License ().name ("Apache License, Version 2.0")
                                                                   .url ("https://www.apache.org/licenses/LICENSE-2.0")));
  }
}
