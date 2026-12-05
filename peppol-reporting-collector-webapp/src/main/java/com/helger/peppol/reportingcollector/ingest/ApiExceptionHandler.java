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

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.helger.base.string.StringImplode;

/**
 * Answers the errors that Spring MVC raises before a controller is called with the plain status
 * code. Otherwise Spring uses <code>sendError</code>, and the error page of the ph-oton UI turns the
 * status into a redirect to an HTML page, which an API client cannot interpret.
 *
 * @author Philip Helger
 */
@RestControllerAdvice
public class ApiExceptionHandler
{
  @ExceptionHandler (HttpMediaTypeNotSupportedException.class)
  public ResponseEntity <Void> handleMediaTypeNotSupported (final HttpMediaTypeNotSupportedException ex)
  {
    return ResponseEntity.status (HttpStatus.UNSUPPORTED_MEDIA_TYPE).build ();
  }

  @ExceptionHandler (HttpRequestMethodNotSupportedException.class)
  public ResponseEntity <Void> handleMethodNotSupported (final HttpRequestMethodNotSupportedException ex)
  {
    final ResponseEntity.BodyBuilder aBuilder = ResponseEntity.status (HttpStatus.METHOD_NOT_ALLOWED);
    if (ex.getSupportedMethods () != null)
      aBuilder.header (HttpHeaders.ALLOW, StringImplode.getImploded (", ", ex.getSupportedMethods ()));
    return aBuilder.build ();
  }
}
