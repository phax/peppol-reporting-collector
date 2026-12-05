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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHex;
import com.helger.security.random.VerySecureRandom;

/**
 * Creation and hashing of the API tokens of the sources (ADR 0005): a random token of
 * {@value #TOKEN_BYTES} bytes, URL-safe Base64 encoded, of which only the SHA-256 hash is stored.
 *
 * @author Philip Helger
 */
@Immutable
public final class SourceTokenHelper
{
  /** The number of random bytes of a token */
  public static final int TOKEN_BYTES = 32;

  private SourceTokenHelper ()
  {}

  /**
   * @return A new random token. Never <code>null</code>. It must be shown once and never stored.
   */
  @NonNull
  @Nonempty
  public static String createToken ()
  {
    final byte [] aBytes = new byte [TOKEN_BYTES];
    VerySecureRandom.getInstance ().nextBytes (aBytes);
    return Base64.getUrlEncoder ().withoutPadding ().encodeToString (aBytes);
  }

  /**
   * @param sToken
   *        The token to hash. May neither be <code>null</code> nor empty.
   * @return The lower case hex encoded SHA-256 hash of the UTF-8 bytes of the token, 64 characters.
   *         Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public static String getTokenHash (@NonNull @Nonempty final String sToken)
  {
    ValueEnforcer.notEmpty (sToken, "Token");
    try
    {
      final byte [] aHash = MessageDigest.getInstance ("SHA-256").digest (sToken.getBytes (StandardCharsets.UTF_8));
      return StringHex.getHexEncoded (aHash);
    }
    catch (final NoSuchAlgorithmException ex)
    {
      // Every Java runtime must support SHA-256
      throw new IllegalStateException ("SHA-256 is not available", ex);
    }
  }

  /**
   * Compare two token hashes in constant time.
   *
   * @param sHash1
   *        First hash. May be <code>null</code>.
   * @param sHash2
   *        Second hash. May be <code>null</code>.
   * @return <code>true</code> if both are not <code>null</code> and equal.
   */
  public static boolean isTokenHashEqual (@Nullable final String sHash1, @Nullable final String sHash2)
  {
    if (sHash1 == null || sHash2 == null)
      return false;
    return MessageDigest.isEqual (sHash1.getBytes (StandardCharsets.US_ASCII),
                                  sHash2.getBytes (StandardCharsets.US_ASCII));
  }
}
