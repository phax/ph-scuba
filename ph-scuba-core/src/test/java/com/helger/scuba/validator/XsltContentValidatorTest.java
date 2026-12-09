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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * Test class for {@link XsltContentValidator}.
 *
 * @author Philip Helger
 */
public final class XsltContentValidatorTest
{
  private static final XsltContentValidator VALIDATOR = new XsltContentValidator ();

  @Test
  public void testValidXslt () throws Exception
  {
    final String sXslt = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                         "<xsl:stylesheet version='1.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>\n" +
                         "  <xsl:template match='/'/>\n" +
                         "</xsl:stylesheet>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (VALIDATOR.isValidContent (".xslt",
                                          new NonBlockingByteArrayInputStream (sXslt.getBytes (StandardCharsets.UTF_8)), null,
                                          aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testTransformRootElement () throws Exception
  {
    // Synonym of stylesheet
    final String sXslt = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                         "<xsl:transform version='1.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'/>";
    final ErrorList aErrors = new ErrorList ();
    assertTrue (VALIDATOR.isValidContent (".xsl",
                                          new NonBlockingByteArrayInputStream (sXslt.getBytes (StandardCharsets.UTF_8)), null,
                                          aErrors));
    assertTrue (aErrors.isEmpty ());
  }

  @Test
  public void testSupportedExtensions () throws Exception
  {
    assertTrue (VALIDATOR.getSupportedFileExtensions ().contains (".xslt"));
    assertTrue (VALIDATOR.getSupportedFileExtensions ().contains (".xsl"));
  }

  @Test
  public void testWrongRootElement () throws Exception
  {
    final String sXml = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                        "<template xmlns='http://www.w3.org/1999/XSL/Transform'/>";
    final ErrorList aErrors = new ErrorList ();
    assertFalse (VALIDATOR.isValidContent (".xslt",
                                           new NonBlockingByteArrayInputStream (sXml.getBytes (StandardCharsets.UTF_8)), null,
                                           aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  @Test
  public void testInvalidXml () throws Exception
  {
    final ErrorList aErrors = new ErrorList ();
    assertFalse (VALIDATOR.isValidContent (".xslt",
                                           new NonBlockingByteArrayInputStream ("not xml".getBytes (StandardCharsets.UTF_8)), null,
                                           aErrors));
    assertFalse (aErrors.isEmpty ());
  }
}
