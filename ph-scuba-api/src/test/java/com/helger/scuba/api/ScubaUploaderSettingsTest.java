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
package com.helger.scuba.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.io.zip.ZipWalkerSettings;

/**
 * Test class for {@link ScubaUploaderSettings}.
 *
 * @author Philip Helger
 */
public final class ScubaUploaderSettingsTest
{
  @Test
  public void testDefaults ()
  {
    final ScubaUploaderSettings aSettings = new ScubaUploaderSettings ();
    assertFalse (aSettings.isAllowUploadWithUnknownExtension ());
    assertFalse (aSettings.isAllowOverwriteExisting ());
    assertNull (aSettings.getZipWalkerSettings ());
    assertTrue (aSettings.isSkipZipMacOsFolder ());
    assertFalse (aSettings.isCompileXsd ());
    assertEquals (ScubaUploaderSettings.DEFAULT_MAX_CONTENT_BYTES, aSettings.getMaxContentBytes ());
  }

  @Test
  public void testChaining ()
  {
    final ScubaUploaderSettings aSettings = new ScubaUploaderSettings ().setAllowUploadWithUnknownExtension (true)
                                                                        .setAllowOverwriteExisting (true);
    assertTrue (aSettings.isAllowUploadWithUnknownExtension ());
    assertTrue (aSettings.isAllowOverwriteExisting ());
  }

  @Test
  public void testAssignFrom ()
  {
    final ScubaUploaderSettings aSource = new ScubaUploaderSettings ().setAllowUploadWithUnknownExtension (true)
                                                                      .setAllowOverwriteExisting (true)
                                                                      .setZipWalkerSettings (new ZipWalkerSettings ().setMaxEntryCount (5))
                                                                      .setSkipZipMacOsFolder (false)
                                                                      .setCompileXsd (true)
                                                                      .setMaxContentBytes (100);
    final ScubaUploaderSettings aTarget = new ScubaUploaderSettings ();
    aTarget.assignFrom (aSource);
    assertEquals (aSource, aTarget);
  }

  @Test
  public void testEqualsAndHashCode ()
  {
    final ScubaUploaderSettings a = new ScubaUploaderSettings ().setAllowUploadWithUnknownExtension (true);
    final ScubaUploaderSettings b = new ScubaUploaderSettings ().setAllowUploadWithUnknownExtension (true);
    assertEquals (a, b);
    assertEquals (a.hashCode (), b.hashCode ());
  }

  @Test
  public void testZipWalkerSettingsCopied ()
  {
    final ZipWalkerSettings aZWS = new ZipWalkerSettings ().setMaxEntryCount (5);
    final ScubaUploaderSettings aSettings = new ScubaUploaderSettings ().setZipWalkerSettings (aZWS);
    aZWS.setMaxEntryCount (6);
    assertEquals (5, aSettings.getZipWalkerSettings ().getMaxEntryCount ());
    aSettings.getZipWalkerSettings ().setMaxEntryCount (7);
    assertEquals (5, aSettings.getZipWalkerSettings ().getMaxEntryCount ());

    assertEquals (aSettings, aSettings.getClone ());
    assertNotEquals (aSettings, new ScubaUploaderSettings ());
    assertNotEquals (new ScubaUploaderSettings ().setCompileXsd (true), new ScubaUploaderSettings ());
    assertNotEquals (new ScubaUploaderSettings ().setSkipZipMacOsFolder (false), new ScubaUploaderSettings ());
    assertNotEquals (new ScubaUploaderSettings ().setMaxContentBytes (100), new ScubaUploaderSettings ());
  }

  @Test (expected = IllegalArgumentException.class)
  public void testMaxContentBytesMustBePositive ()
  {
    new ScubaUploaderSettings ().setMaxContentBytes (0);
  }
}
