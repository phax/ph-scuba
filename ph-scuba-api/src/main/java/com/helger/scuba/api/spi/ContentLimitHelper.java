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
package com.helger.scuba.api.spi;

import java.io.IOException;
import java.io.InputStream;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.scuba.api.ScubaUploaderSettings;

/**
 * Helper for content validators to read the content to check with a size limit (see
 * {@link ScubaUploaderSettings#getMaxContentBytes()}), so that oversized content (e.g. a highly
 * compressed entry of a ZIP archive) is refused before it is parsed.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
@Immutable
public final class ContentLimitHelper
{
  // The largest array size that is safe on all JVMs
  private static final int MAX_ARRAY_SIZE = Integer.MAX_VALUE - 8;

  private ContentLimitHelper ()
  {}

  /**
   * Read the whole content of the provided input stream, but not more than the provided maximum.
   *
   * @param aIS
   *        The input stream to read. It is not closed. May not be <code>null</code>.
   * @param nMaxBytes
   *        The maximum number of bytes. Must be &gt; 0.
   * @param aErrorList
   *        The error list, to which an error is added if the content is too large. May not be
   *        <code>null</code>.
   * @return The content or <code>null</code> if the content exceeds the maximum size (an error was
   *         added).
   * @throws IOException
   *         On IO error
   */
  public static byte @Nullable [] readAllBytes (@NonNull final InputStream aIS,
                                                final long nMaxBytes,
                                                @NonNull final ErrorList aErrorList) throws IOException
  {
    ValueEnforcer.notNull (aIS, "InputStream");
    ValueEnforcer.isGT0 (nMaxBytes, "MaxBytes");
    ValueEnforcer.notNull (aErrorList, "ErrorList");

    // A byte array cannot hold more
    final int nRealMaxBytes = (int) Math.min (nMaxBytes, MAX_ARRAY_SIZE - 1);

    // Read one byte more than allowed, to detect content that is too large. readNBytes allocates
    // the buffer step by step, so a high limit does not allocate it upfront.
    final byte [] ret = aIS.readNBytes (nRealMaxBytes + 1);
    if (ret.length > nRealMaxBytes)
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The content exceeds the maximum size of " + nRealMaxBytes + " bytes")
                                 .build ());
      return null;
    }
    return ret;
  }
}
