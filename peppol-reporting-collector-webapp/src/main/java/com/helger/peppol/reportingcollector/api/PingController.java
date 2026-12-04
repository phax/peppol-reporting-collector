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
package com.helger.peppol.reportingcollector.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The health check (liveness): it only tells that the process is alive and that the web application
 * responds. It needs no login and depends on nothing else. A Spring MVC controller like all REST
 * endpoints of the collector (ADR 0002).
 *
 * @author Philip Helger
 */
@RestController
public class PingController
{
  public static final String PATH = "/ping";

  @GetMapping (path = PATH, produces = MediaType.TEXT_PLAIN_VALUE)
  public ResponseEntity <String> ping ()
  {
    return ResponseEntity.ok ().cacheControl (CacheControl.noCache ()).body ("pong");
  }
}
