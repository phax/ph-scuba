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
package com.helger.scuba.validator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.repo.ERepoDeletable;
import com.helger.diver.repo.ERepoWritable;
import com.helger.diver.repo.impl.RepoStorageInMemory;
import com.helger.io.zip.ZipWalkerSettings;
import com.helger.scuba.api.ScubaUploaderSettings;
import com.helger.scuba.api.spi.IUploadContainerContext;
import com.helger.scuba.api.spi.IUploadContentValidatorRegistry;
import com.helger.scuba.api.spi.UploadContentValidatorInitContext;

/**
 * Test class for {@link ZipContentValidator}.
 *
 * @author Philip Helger
 */
public final class ZipContentValidatorTest
{
  private static final ZipContentValidator VALIDATOR = new ZipContentValidator ();

  @Test
  public void testValidZip () throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream zos = new ZipOutputStream (aBAOS))
    {
      zos.putNextEntry (new ZipEntry ("test.txt"));
      zos.write ("hello".getBytes (StandardCharsets.UTF_8));
      zos.closeEntry ();
    }

    final ErrorList aErrors = new ErrorList ();
    assertTrue (VALIDATOR.isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testEmptyZip () throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream zos = new ZipOutputStream (aBAOS))
    {
      // empty
    }

    final ErrorList aErrors = new ErrorList ();
    assertTrue (VALIDATOR.isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testInvalidZip () throws Exception
  {
    final ErrorList aErrors = new ErrorList ();
    // ZipInputStream silently returns 0 entries for non-ZIP data - the header must be checked
    final boolean bResult = VALIDATOR.isValidContent (".zip",
                                                      new NonBlockingByteArrayInputStream ("not a zip".getBytes (StandardCharsets.UTF_8)), null,
                                                      aErrors);
    assertFalse (bResult);
    assertEquals (1, aErrors.size ());
    assertTrue (aErrors.get (0).getAsStringLocaleIndepdent ().contains ("not a ZIP archive"));

    // Empty content
    aErrors.clear ();
    assertFalse (VALIDATOR.isValidContent (".zip", new NonBlockingByteArrayInputStream (new byte [0]), null, aErrors));
    assertEquals (1, aErrors.size ());
  }

  /**
   * Create a {@link ZipContentValidator} wired with a simple registry that supports .zip and .xsd
   * validation recursively.
   */
  @NonNull
  private static ZipContentValidator _createValidatorWithRegistry ()
  {
    final ZipContentValidator aZipValidator = new ZipContentValidator ();
    final XsdContentValidator aXsdValidator = new XsdContentValidator ();

    final IUploadContentValidatorRegistry aRegistry = new IUploadContentValidatorRegistry ()
    {
      public boolean hasValidatorForExtension (final String sFileExt)
      {
        return ".zip".equals (sFileExt) || ".xsd".equals (sFileExt);
      }

      public boolean validateContent (final String sContextPath,
                                      final String sFileExt,
                                      final InputStream aIS,
                                      final IUploadContainerContext aContainer,
                                      final ErrorList aErrorList) throws IOException
      {
        if (".zip".equals (sFileExt))
          return aZipValidator.isValidContent (sFileExt, aIS, aContainer, aErrorList);
        if (".xsd".equals (sFileExt))
          return aXsdValidator.isValidContent (sFileExt, aIS, aContainer, aErrorList);
        return true;
      }
    };
    aZipValidator.init (new UploadContentValidatorInitContext (RepoStorageInMemory.createDefault ("test",
                                                                                                ERepoWritable.WITH_WRITE,
                                                                                                ERepoDeletable.WITH_DELETE),
                                                               aRegistry,
                                                               new ScubaUploaderSettings ()));
    return aZipValidator;
  }

  @NonNull
  private static byte [] _createInnerZip (@NonNull final String sEntryName,
                                          final byte @NonNull [] aContent) throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      aZOS.putNextEntry (new ZipEntry (sEntryName));
      aZOS.write (aContent);
      aZOS.closeEntry ();
    }
    return aBAOS.toByteArray ();
  }

  @Test
  public void testNestedZipWithInvalidXsd () throws Exception
  {
    // Inner zip contains an invalid .xsd (not valid XML)
    final byte [] aInnerZip = _createInnerZip ("bad.xsd", "not xml at all".getBytes (StandardCharsets.UTF_8));

    // Outer zip contains the inner zip
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      aZOS.putNextEntry (new ZipEntry ("inner.zip"));
      aZOS.write (aInnerZip);
      aZOS.closeEntry ();
    }

    final ErrorList aErrors = new ErrorList ();
    final ZipContentValidator aValidator = _createValidatorWithRegistry ();
    assertFalse (aValidator.isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
    assertFalse (aErrors.isEmpty ());
    assertEquals (3, aErrors.size ());
    assertTrue (aErrors.get (0).getAsStringLocaleIndepdent (),
                aErrors.get (0).getAsStringLocaleIndepdent ().contains ("org.xml.sax.SAXParseException"));
    assertTrue (aErrors.get (1).getAsStringLocaleIndepdent (),
                aErrors.get (1).getAsStringLocaleIndepdent ().contains ("org.xml.sax.SAXParseException"));
    assertTrue (aErrors.get (2).getAsStringLocaleIndepdent (),
                aErrors.get (2).getAsStringLocaleIndepdent ().contains ("XSD is not well-formed XML"));
  }

  @Test
  public void testNestedZipNotAZip () throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      aZOS.putNextEntry (new ZipEntry ("inner.zip"));
      aZOS.write ("not a zip".getBytes (StandardCharsets.UTF_8));
      aZOS.closeEntry ();
    }

    final ErrorList aErrors = new ErrorList ();
    assertFalse (_createValidatorWithRegistry ().isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
    assertEquals (1, aErrors.size ());
    assertTrue (aErrors.get (0).getAsStringLocaleIndepdent (),
                aErrors.get (0)
                       .getAsStringLocaleIndepdent ()
                       .contains ("zip:inner.zip: The content is not a ZIP archive"));
  }

  @Test
  public void testMaxNestingDepth () throws Exception
  {
    // Exactly the maximum depth is okay
    byte [] aZip = _createInnerZip ("test.txt", "hello".getBytes (StandardCharsets.UTF_8));
    for (int i = 0; i < ZipWalkerSettings.DEFAULT_MAX_NESTING_DEPTH; ++i)
      aZip = _createInnerZip ("level" + i + ".zip", aZip);

    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (),
                _createValidatorWithRegistry ().isValidContent (".zip",
                                                                new NonBlockingByteArrayInputStream (aZip), null,
                                                                aErrors));

    // One more level is too deep
    aZip = _createInnerZip ("toodeep.zip", aZip);
    aErrors = new ErrorList ();
    assertFalse (_createValidatorWithRegistry ().isValidContent (".zip",
                                                                 new NonBlockingByteArrayInputStream (aZip), null,
                                                                 aErrors));
    assertEquals (1, aErrors.size ());
    assertTrue (aErrors.get (0).getAsStringLocaleIndepdent (),
                aErrors.get (0).getAsStringLocaleIndepdent ().contains ("maximum nesting depth"));
  }

  @Test
  public void testUpperCaseNestedZip () throws Exception
  {
    final byte [] aInnerZip = _createInnerZip ("bad.xsd", "not xml at all".getBytes (StandardCharsets.UTF_8));
    final byte [] aZip = _createInnerZip ("INNER.ZIP", aInnerZip);

    final ErrorList aErrors = new ErrorList ();
    assertFalse (_createValidatorWithRegistry ().isValidContent (".zip",
                                                                 new NonBlockingByteArrayInputStream (aZip), null,
                                                                 aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  @Test
  public void testNestedZipWithValidXsd () throws Exception
  {
    // Inner zip contains a valid dummy .xsd
    final String sXsd = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                        "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">\n" +
                        "  <xs:element name=\"dummy\" type=\"xs:string\" />\n" +
                        "</xs:schema>\n";
    final byte [] aInnerZip = _createInnerZip ("dummy.xsd", sXsd.getBytes (StandardCharsets.UTF_8));

    // Outer zip contains the inner zip
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      aZOS.putNextEntry (new ZipEntry ("inner.zip"));
      aZOS.write (aInnerZip);
      aZOS.closeEntry ();
    }

    final ErrorList aErrors = new ErrorList ();
    final ZipContentValidator aValidator = _createValidatorWithRegistry ();
    assertTrue (aValidator.isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testCustomSettings () throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      for (final String sName : new String [] { "a.txt", "b.txt" })
      {
        aZOS.putNextEntry (new ZipEntry (sName));
        aZOS.write (sName.getBytes (StandardCharsets.UTF_8));
        aZOS.closeEntry ();
      }
    }

    final ZipWalkerSettings aOld = ZipContentValidator.getSettings ();
    try
    {
      ZipContentValidator.setSettings (new ZipWalkerSettings ().setMaxEntryCount (1));
      final ErrorList aErrors = new ErrorList ();
      assertFalse (VALIDATOR.isValidContent (".zip", aBAOS.getAsInputStream (), null, aErrors));
      assertEquals (1, aErrors.size ());
      assertTrue (aErrors.get (0).getAsStringLocaleIndepdent (),
                  aErrors.get (0)
                         .getAsStringLocaleIndepdent ()
                         .contains ("zip:b.txt: The ZIP archive contains more than 1 entries"));
    }
    finally
    {
      ZipContentValidator.setSettings (aOld);
    }

    // Default again
    assertTrue (VALIDATOR.isValidContent (".zip", aBAOS.getAsInputStream (), null, new ErrorList ()));
  }

  private static final String XSD_MAIN = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                                         "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                                         "  <xs:include schemaLocation='common/common.xsd'/>\n" +
                                         "  <xs:element name='test' type='CommonType'/>\n" +
                                         "</xs:schema>";
  private static final String XSD_COMMON = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                                           "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                                           "  <xs:include schemaLocation='../types.xsd'/>\n" +
                                           "  <xs:complexType name='CommonType'><xs:sequence><xs:element name='a' type='AType'/></xs:sequence></xs:complexType>\n" +
                                           "</xs:schema>";
  private static final String XSD_TYPES = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                                          "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                                          "  <xs:simpleType name='AType'><xs:restriction base='xs:string'/></xs:simpleType>\n" +
                                          "</xs:schema>";

  @NonNull
  private static byte [] _createZip (@NonNull final String... aNamesAndContents) throws Exception
  {
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    try (final ZipOutputStream aZOS = new ZipOutputStream (aBAOS))
    {
      for (int i = 0; i < aNamesAndContents.length; i += 2)
      {
        aZOS.putNextEntry (new ZipEntry (aNamesAndContents[i]));
        aZOS.write (aNamesAndContents[i + 1].getBytes (StandardCharsets.ISO_8859_1));
        aZOS.closeEntry ();
      }
    }
    return aBAOS.toByteArray ();
  }

  private static boolean _isValid (@NonNull final ScubaUploaderSettings aSettings,
                                   final byte @NonNull [] aZip,
                                   @NonNull final ErrorList aErrors) throws Exception
  {
    final UploadContentValidator aValidator = new UploadContentValidator (RepoStorageInMemory.createDefault ("test",
                                                                                                             ERepoWritable.WITHOUT_WRITE,
                                                                                                             ERepoDeletable.WITHOUT_DELETE),
                                                                          aSettings);
    return aValidator.validateContent ("", ".zip", new NonBlockingByteArrayInputStream (aZip), null, aErrors);
  }

  @Test
  public void testCompileXsdWithIncludesInZip () throws Exception
  {
    // The main XSD comes first, so the included ones are not yet walked
    final byte [] aZip = _createZip ("schema/main.xsd",
                                     XSD_MAIN,
                                     "schema/common/common.xsd",
                                     XSD_COMMON,
                                     "schema/types.xsd",
                                     XSD_TYPES);
    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings ().setCompileXsd (true), aZip, aErrors));
    assertTrue (aErrors.toString (), aErrors.isEmpty ());

    // Missing include
    final byte [] aZipMissing = _createZip ("schema/main.xsd", XSD_MAIN, "schema/common/common.xsd", XSD_COMMON);
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setCompileXsd (true), aZipMissing, aErrors));
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ()
                       .getAsStringLocaleIndepdent ()
                       .contains ("zip:schema/main.xsd: Cannot resolve the schema reference '../types.xsd'"));

    // Without compiling, it is fine
    aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings (), aZipMissing, aErrors));
  }

  @Test
  public void testCompileXsdIncludeOutsideOfZip () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:include schemaLocation='../types.xsd'/>\n" +
                        "</xs:schema>";
    final ErrorList aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setCompileXsd (true),
                           _createZip ("main.xsd", sXsd, "types.xsd", XSD_TYPES),
                           aErrors));
    assertTrue (aErrors.toString (), aErrors.containsAtLeastOneError ());
  }

  @Test
  public void testCompileXsdInNestedZip () throws Exception
  {
    // The includes are resolved inside the nested archive
    final byte [] aInner = _createZip ("main.xsd", XSD_MAIN, "common/common.xsd", XSD_COMMON, "types.xsd", XSD_TYPES);
    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (),
                _isValid (new ScubaUploaderSettings ().setCompileXsd (true),
                          _createZip ("inner.zip", new String (aInner, StandardCharsets.ISO_8859_1)),
                          aErrors));

    // Files of the outer archive are not visible to the nested one
    final byte [] aInnerMissing = _createZip ("main.xsd", XSD_MAIN, "common/common.xsd", XSD_COMMON);
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setCompileXsd (true),
                           _createZip ("inner.zip",
                                       new String (aInnerMissing, StandardCharsets.ISO_8859_1),
                                       "types.xsd",
                                       XSD_TYPES),
                           aErrors));
    assertTrue (aErrors.toString (), aErrors.containsAtLeastOneError ());
  }

  @Test
  public void testMacOsFolder () throws Exception
  {
    // AppleDouble metadata files with the extension of the real file
    final byte [] aZip = _createZip ("schema/main.xsd",
                                     XSD_TYPES,
                                     "__MACOSX/schema/._main.xsd",
                                     "\u0000\u0005\u0016\u0007binary",
                                     "__MACOSX/._inner.zip",
                                     "\u0000\u0005\u0016\u0007binary");
    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings (), aZip, aErrors));
    assertTrue (aErrors.toString (), aErrors.isEmpty ());

    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setSkipZipMacOsFolder (false), aZip, aErrors));
    assertTrue (aErrors.toString (), aErrors.toString ().contains ("zip:__MACOSX/schema/._main.xsd"));

    // Only in the root of an archive
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings (),
                           _createZip ("sub/__MACOSX/._main.xsd", "\u0000\u0005\u0016\u0007binary"),
                           aErrors));

    // Also in the root of nested archives
    aErrors = new ErrorList ();
    assertTrue (aErrors.toString (),
                _isValid (new ScubaUploaderSettings (),
                          _createZip ("inner.zip", new String (aZip, StandardCharsets.ISO_8859_1)),
                          aErrors));
  }

  @Test
  public void testInstanceSettings () throws Exception
  {
    final byte [] aZip = _createZip ("a.txt", "a", "b.txt", "b");

    final ZipContentValidator aValidator = new ZipContentValidator ();
    assertNull (aValidator.getZipWalkerSettings ());
    assertTrue (aValidator.isValidContent (".zip", new NonBlockingByteArrayInputStream (aZip), null, new ErrorList ()));

    aValidator.setZipWalkerSettings (new ZipWalkerSettings ().setMaxEntryCount (1));
    final ErrorList aErrors = new ErrorList ();
    assertFalse (aValidator.isValidContent (".zip", new NonBlockingByteArrayInputStream (aZip), null, aErrors));
    assertTrue (aErrors.toString (), aErrors.toString ().contains ("more than 1 entries"));

    // Other instances and the global settings are not affected
    assertTrue (VALIDATOR.isValidContent (".zip", new NonBlockingByteArrayInputStream (aZip), null, new ErrorList ()));
    assertEquals (ZipWalkerSettings.DEFAULT_MAX_ENTRY_COUNT, ZipContentValidator.getSettings ().getMaxEntryCount ());

    // Via the settings of the uploader
    assertFalse (_isValid (new ScubaUploaderSettings ().setZipWalkerSettings (new ZipWalkerSettings ().setMaxEntryCount (1)),
                           aZip,
                           new ErrorList ()));
    assertTrue (_isValid (new ScubaUploaderSettings (), aZip, new ErrorList ()));
  }

  @Test
  public void testDefaultMaxTotalUncompressedBytes ()
  {
    assertEquals (ZipContentValidator.DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES,
                  ZipContentValidator.getSettings ().getMaxTotalUncompressedBytes ());
  }

  @Test
  public void testEntryExceedsMaxContentBytes () throws Exception
  {
    final byte [] aZip = _createZip ("main.xsd", XSD_TYPES);
    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings (), aZip, aErrors));

    // The entry is larger than the limit - the ZIP archive itself is not limited by it
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setMaxContentBytes (10), aZip, aErrors));
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ()
                       .getAsStringLocaleIndepdent ()
                       .contains ("zip:main.xsd: The content exceeds the maximum size of 10 bytes"));
  }

  @NonNull
  private static String _asString (final byte @NonNull [] aBytes)
  {
    return new String (aBytes, StandardCharsets.ISO_8859_1);
  }

  @Test
  public void testDuplicateEntryName () throws Exception
  {
    // ZipOutputStream refuses duplicate names, so the second name is replaced in the bytes. Both
    // names have the same length, so the archive stays valid.
    final byte [] aZip = _createZip ("dup_A.xsd", XSD_TYPES, "dup_B.xsd", XSD_TYPES);
    final byte [] aDuplicate = _asString (aZip).replace ("dup_B.xsd", "dup_A.xsd").getBytes (StandardCharsets.ISO_8859_1);

    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings (), aZip, aErrors));

    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings (), aDuplicate, aErrors));
    assertEquals (aErrors.toString (), 1, aErrors.size ());
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ().getAsStringLocaleIndepdent ().contains ("zip:dup_A.xsd: The path of the ZIP entry is not unique"));
  }

  @Test
  public void testEntryCollidesWithNestedArchive () throws Exception
  {
    final String sInner = _asString (_createZip ("a.xsd", XSD_TYPES));

    // The entry comes after the nested archive
    ErrorList aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings (), _createZip ("inner.zip", sInner, "inner.zip/a.xsd", XSD_TYPES), aErrors));
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ().getAsStringLocaleIndepdent ().contains ("zip:inner.zip/a.xsd: The path of the ZIP entry is not unique"));

    // The entry comes before the nested archive
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings (), _createZip ("inner.zip/a.xsd", XSD_TYPES, "inner.zip", sInner), aErrors));
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ().getAsStringLocaleIndepdent ().contains ("zip:inner.zip/a.xsd: The path of the ZIP entry is not unique"));

    // A different name in the folder is fine
    aErrors = new ErrorList ();
    assertTrue (aErrors.toString (),
                _isValid (new ScubaUploaderSettings (), _createZip ("inner.zip", sInner, "other/a.xsd", XSD_TYPES), aErrors));
  }

  @Test
  public void testSiblingNestedArchives () throws Exception
  {
    // Each nested archive resolves its includes against its own entries only
    final String sComplete = _asString (_createZip ("main.xsd",
                                                    XSD_MAIN,
                                                    "common/common.xsd",
                                                    XSD_COMMON,
                                                    "types.xsd",
                                                    XSD_TYPES));
    final String sMissingTypes = _asString (_createZip ("main.xsd", XSD_MAIN, "common/common.xsd", XSD_COMMON));

    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (),
                _isValid (new ScubaUploaderSettings ().setCompileXsd (true),
                          _createZip ("a.zip", sComplete, "b.zip", sComplete, "c.xsd", XSD_TYPES),
                          aErrors));

    // The types of a.zip are not visible to b.zip
    aErrors = new ErrorList ();
    assertFalse (_isValid (new ScubaUploaderSettings ().setCompileXsd (true),
                           _createZip ("a.zip", sComplete, "b.zip", sMissingTypes),
                           aErrors));
    assertTrue (aErrors.toString (), aErrors.containsAtLeastOneError ());
  }

  @Test
  public void testManyNestedArchives () throws Exception
  {
    // Many empty nested archives - the effort per entry must not depend on the number of archives
    final String sEmpty = _asString (_createZip ());
    final String [] aNamesAndContents = new String [2 * 20_000];
    for (int i = 0; i < 20_000; ++i)
    {
      aNamesAndContents[2 * i] = "folder/n" + i + ".zip";
      aNamesAndContents[2 * i + 1] = sEmpty;
    }
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (new ScubaUploaderSettings (), _createZip (aNamesAndContents), aErrors));
  }
}
