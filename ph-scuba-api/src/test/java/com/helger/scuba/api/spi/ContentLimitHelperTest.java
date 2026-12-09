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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * Test class for {@link ContentLimitHelper}.
 *
 * @author Philip Helger
 */
public final class ContentLimitHelperTest
{
  @Test
  public void testReadAllBytes () throws Exception
  {
    final byte [] aContent = { 1, 2, 3, 4, 5 };

    // Below and exactly at the limit
    ErrorList aErrors = new ErrorList ();
    assertArrayEquals (aContent,
                       ContentLimitHelper.readAllBytes (new NonBlockingByteArrayInputStream (aContent), 6, aErrors));
    assertArrayEquals (aContent,
                       ContentLimitHelper.readAllBytes (new NonBlockingByteArrayInputStream (aContent), 5, aErrors));
    assertTrue (aErrors.isEmpty ());

    // Above the limit
    assertNull (ContentLimitHelper.readAllBytes (new NonBlockingByteArrayInputStream (aContent), 4, aErrors));
    assertEquals (1, aErrors.size ());
    assertTrue (aErrors.getFirstOrNull ().getAsStringLocaleIndepdent ().contains ("maximum size of 4 bytes"));

    // Empty content
    aErrors = new ErrorList ();
    assertEquals (0,
                  ContentLimitHelper.readAllBytes (new NonBlockingByteArrayInputStream (new byte [0]), 1, aErrors).length);
    assertTrue (aErrors.isEmpty ());
  }

  @Test (expected = IllegalArgumentException.class)
  public void testInvalidLimit () throws Exception
  {
    ContentLimitHelper.readAllBytes (new NonBlockingByteArrayInputStream (new byte [0]), 0, new ErrorList ());
  }
}
