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
package com.helger.peppol.reportingcollector.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Test class for class {@link SourceTokenHelper}.
 *
 * @author Philip Helger
 */
public final class SourceTokenHelperTest
{
  @Test
  public void testCreateToken ()
  {
    final Set <String> aTokens = new HashSet <> ();
    for (int i = 0; i < 100; ++i)
    {
      final String sToken = SourceTokenHelper.createToken ();
      // 32 bytes in URL-safe Base64 without padding
      assertEquals (43, sToken.length ());
      assertTrue (sToken.matches ("[A-Za-z0-9_-]+"), sToken);
      assertTrue (aTokens.add (sToken));
    }
  }

  @Test
  public void testTokenHash ()
  {
    // SHA-256 of "abc" (FIPS 180-2 test vector)
    assertEquals ("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                  SourceTokenHelper.getTokenHash ("abc"));

    final String sToken = SourceTokenHelper.createToken ();
    final String sHash = SourceTokenHelper.getTokenHash (sToken);
    assertEquals (64, sHash.length ());
    assertEquals (sHash, SourceTokenHelper.getTokenHash (sToken));
    assertNotEquals (sHash, SourceTokenHelper.getTokenHash (sToken + "x"));

    assertTrue (SourceTokenHelper.isTokenHashEqual (sHash, SourceTokenHelper.getTokenHash (sToken)));
    assertFalse (SourceTokenHelper.isTokenHashEqual (sHash, SourceTokenHelper.getTokenHash ("other")));
    assertFalse (SourceTokenHelper.isTokenHashEqual (sHash, null));
    assertFalse (SourceTokenHelper.isTokenHashEqual (null, null));
  }
}
