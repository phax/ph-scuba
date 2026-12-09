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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * Test class for {@link XsdContentValidator}.
 *
 * @author Philip Helger
 */
public final class XsdContentValidatorTest
{
  private static final XsdContentValidator VALIDATOR = new XsdContentValidator ();

  @Test
  public void testSupportedExtensions () throws Exception
  {
    assertNotNull (VALIDATOR.getSupportedFileExtensions ());
    assertTrue (VALIDATOR.getSupportedFileExtensions ().contains (".xsd"));
  }

  @Test
  public void testValidXsd () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:element name='test' type='xs:string'/>\n" +
                        "</xs:schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (VALIDATOR.isValidContent (".xsd",
                                          new NonBlockingByteArrayInputStream (sXsd.getBytes (StandardCharsets.UTF_8)), null,
                                          aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testInvalidXml () throws Exception
  {
    final ErrorList aErrors = new ErrorList ();
    assertFalse (VALIDATOR.isValidContent (".xsd",
                                           new NonBlockingByteArrayInputStream ("not xml".getBytes (StandardCharsets.UTF_8)), null,
                                           aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  @Test
  public void testWrongRootElement () throws Exception
  {
    final String sXml = "<?xml version='1.0' encoding='UTF-8'?>\n" + "<root xmlns='http://www.w3.org/2001/XMLSchema'/>";
    final ErrorList aErrors = new ErrorList ();
    assertFalse (VALIDATOR.isValidContent (".xsd",
                                           new NonBlockingByteArrayInputStream (sXml.getBytes (StandardCharsets.UTF_8)), null,
                                           aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  @Test
  public void testWrongNamespace () throws Exception
  {
    final String sXml = "<?xml version='1.0' encoding='UTF-8'?>\n" + "<schema xmlns='urn:wrong'/>";
    final ErrorList aErrors = new ErrorList ();
    assertFalse (VALIDATOR.isValidContent (".xsd",
                                           new NonBlockingByteArrayInputStream (sXml.getBytes (StandardCharsets.UTF_8)), null,
                                           aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  private static boolean _isValid (@NonNull final String sXsd, @NonNull final ErrorList aErrors) throws IOException
  {
    return VALIDATOR.isValidContent (".xsd",
                                     new NonBlockingByteArrayInputStream (sXsd.getBytes (StandardCharsets.UTF_8)), null,
                                     aErrors);
  }

  @Test
  public void testInternalDoctype () throws Exception
  {
    // Like UBL-xmldsig-core-schema-2.1.xsd of UBL 2.1
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<!DOCTYPE schema\n" +
                        " [\n" +
                        "   <!ATTLIST schema xmlns:ds CDATA #FIXED 'http://www.w3.org/2000/09/xmldsig#'>\n" +
                        "   <!ENTITY dsig 'http://www.w3.org/2000/09/xmldsig#'>\n" +
                        "   <!ENTITY % p ''>\n" +
                        "   <!ENTITY % s ''>\n" +
                        "  ]>\n" +
                        "<schema xmlns='http://www.w3.org/2001/XMLSchema' targetNamespace='&dsig;'>\n" +
                        "  <element name='test' type='string'/>\n" +
                        "</schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));
    assertTrue (aErrors.toString (), aErrors.isEmpty ());
  }

  @Test
  public void testExternalDtdNotLoaded () throws Exception
  {
    // The file does not exist - loading it would fail
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<!DOCTYPE schema SYSTEM 'file:///does/not/exist/XMLSchema.dtd'>\n" +
                        "<schema xmlns='http://www.w3.org/2001/XMLSchema'/>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));
  }

  @Test
  public void testExternalParameterEntityNotLoaded () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<!DOCTYPE schema [\n" +
                        "  <!ENTITY % ext SYSTEM 'file:///does/not/exist/ext.dtd'>\n" +
                        "  %ext;\n" +
                        "]>\n" +
                        "<schema xmlns='http://www.w3.org/2001/XMLSchema'/>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));
  }

  @Test
  public void testExternalGeneralEntityNotLoaded () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<!DOCTYPE schema [\n" +
                        "  <!ENTITY ext SYSTEM 'file:///does/not/exist/secret.txt'>\n" +
                        "]>\n" +
                        "<schema xmlns='http://www.w3.org/2001/XMLSchema'><annotation><documentation>&ext;</documentation></annotation></schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));
  }

  @Test
  public void testEntityExpansionLimit () throws Exception
  {
    // "Billion laughs" - 10^10 expansions
    final StringBuilder aSB = new StringBuilder ("<?xml version='1.0' encoding='UTF-8'?>\n<!DOCTYPE schema [\n");
    aSB.append ("  <!ENTITY lol0 'lol'>\n");
    for (int i = 1; i <= 10; ++i)
    {
      aSB.append ("  <!ENTITY lol").append (i).append (" '");
      for (int j = 0; j < 10; ++j)
        aSB.append ("&lol").append (i - 1).append (';');
      aSB.append ("'>\n");
    }
    aSB.append ("]>\n<schema xmlns='http://www.w3.org/2001/XMLSchema'><annotation><documentation>&lol10;</documentation></annotation></schema>");
    final ErrorList aErrors = new ErrorList ();
    assertFalse (_isValid (aSB.toString (), aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  private static boolean _isValidCompiled (@NonNull final String sXsd, @NonNull final ErrorList aErrors) throws IOException
  {
    final XsdContentValidator aValidator = new XsdContentValidator ();
    aValidator.setCompileXsd (true);
    return aValidator.isValidContent (".xsd",
                                      new NonBlockingByteArrayInputStream (sXsd.getBytes (StandardCharsets.UTF_8)), null,
                                      aErrors);
  }

  @Test
  public void testCompileDefault () throws Exception
  {
    assertFalse (new XsdContentValidator ().isCompileXsd ());

    // An unresolvable type is only detected when compiling
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:element name='test' type='xs:doesNotExist'/>\n" +
                        "</xs:schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));

    assertFalse (_isValidCompiled (sXsd, aErrors));
    assertTrue (aErrors.toString (), aErrors.containsAtLeastOneError ());
  }

  @Test
  public void testCompileValid () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:element name='test' type='xs:string'/>\n" +
                        "</xs:schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValidCompiled (sXsd, aErrors));
    assertTrue (aErrors.toString (), aErrors.isEmpty ());
  }

  @Test
  public void testCompileInternalDoctype () throws Exception
  {
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<!DOCTYPE schema\n" +
                        " [\n" +
                        "   <!ATTLIST schema xmlns:ds CDATA #FIXED 'http://www.w3.org/2000/09/xmldsig#'>\n" +
                        "   <!ENTITY dsig 'http://www.w3.org/2000/09/xmldsig#'>\n" +
                        "  ]>\n" +
                        "<schema xmlns='http://www.w3.org/2001/XMLSchema' targetNamespace='&dsig;'>\n" +
                        "  <element name='test' type='string'/>\n" +
                        "</schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValidCompiled (sXsd, aErrors));
  }

  @Test
  public void testCompileIncludeNotResolvable () throws Exception
  {
    // A single XSD has no other files to resolve against
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:include schemaLocation='common.xsd'/>\n" +
                        "  <xs:element name='test' type='xs:string'/>\n" +
                        "</xs:schema>";
    ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValid (sXsd, aErrors));

    aErrors = new ErrorList ();
    assertFalse (_isValidCompiled (sXsd, aErrors));
    assertEquals (aErrors.toString (), 1, aErrors.getErrorCount ());
    assertTrue (aErrors.toString (),
                aErrors.getFirstOrNull ()
                       .getAsStringLocaleIndepdent ()
                       .contains ("Cannot resolve the schema reference 'common.xsd'"));
  }

  @Test
  public void testCompileExternalReferencesNotLoaded () throws Exception
  {
    for (final String sLocation : new String [] { "http://www.w3.org/2001/xml.xsd",
                                                  "file:///does/not/exist/common.xsd",
                                                  "../common.xsd",
                                                  "/etc/common.xsd" })
    {
      final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                          "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                          "  <xs:import namespace='http://www.w3.org/XML/1998/namespace' schemaLocation='" +
                          sLocation +
                          "'/>\n" +
                          "  <xs:element name='test' type='xs:string'/>\n" +
                          "</xs:schema>";
      final ErrorList aErrors = new ErrorList ();
      assertFalse (sLocation, _isValidCompiled (sXsd, aErrors));
      assertTrue (aErrors.toString (),
                  aErrors.getFirstOrNull ()
                         .getAsStringLocaleIndepdent ()
                         .contains ("Cannot resolve the schema reference"));
    }
  }

  @Test
  public void testCompileImportWithoutLocation () throws Exception
  {
    // Nothing to load, and nothing of the namespace is used
    final String sXsd = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>\n" +
                        "  <xs:import namespace='urn:other'/>\n" +
                        "  <xs:element name='test' type='xs:string'/>\n" +
                        "</xs:schema>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (aErrors.toString (), _isValidCompiled (sXsd, aErrors));
  }
}
