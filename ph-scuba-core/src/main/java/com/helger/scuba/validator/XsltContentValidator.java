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

import java.io.IOException;
import java.io.InputStream;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.scuba.api.ScubaUploaderSettings;
import com.helger.scuba.api.spi.ContentLimitHelper;
import com.helger.scuba.api.spi.IUploadContainerContext;
import com.helger.scuba.api.spi.IUploadContentValidatorInitContext;
import com.helger.scuba.api.spi.IUploadContentValidatorSPI;
import com.helger.xml.serialize.read.SAXReaderSettings;

/**
 * Content validator for XSLT files (.xslt and .xsl). Checks XML well-formedness and verifies root
 * element is {@code stylesheet} or its synonym {@code transform} in the XSL Transform namespace.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class XsltContentValidator implements IUploadContentValidatorSPI
{
  /** The file extension handled by this validator. */
  public static final String FILE_EXT_XSLT = ".xslt";
  /**
   * The alternative file extension handled by this validator.
   *
   * @since 1.2.0
   */
  public static final String FILE_EXT_XSL = ".xsl";

  private static final String EXPECTED_LOCAL_NAME = "stylesheet";
  private static final String EXPECTED_LOCAL_NAME_SYNONYM = "transform";
  private static final String EXPECTED_NAMESPACE_URI = "http://www.w3.org/1999/XSL/Transform";

  private long m_nMaxContentBytes = ScubaUploaderSettings.DEFAULT_MAX_CONTENT_BYTES;

  /** Default constructor. */
  public XsltContentValidator ()
  {}

  @Override
  public void init (@NonNull final IUploadContentValidatorInitContext aContext)
  {
    m_nMaxContentBytes = aContext.getSettings ().getMaxContentBytes ();
  }

  @NonNull
  public ICommonsSet <String> getSupportedFileExtensions ()
  {
    return new CommonsHashSet <> (FILE_EXT_XSLT, FILE_EXT_XSL);
  }

  public boolean isValidContent (@NonNull final String sFileExt,
                                 @NonNull final InputStream aIS,
                                 @Nullable final IUploadContainerContext aContainer,
                                 @NonNull final ErrorList aErrorList) throws IOException
  {
    // Refuse oversized content before parsing it
    final byte [] aBytes = ContentLimitHelper.readAllBytes (aIS, m_nMaxContentBytes, aErrorList);
    if (aBytes == null)
      return false;

    // Check well-formedness - streaming, no DOM is built. Unlike for XSDs, the parser defaults stay
    // in place, so no DOCTYPE is allowed.
    final XmlRootElement aRoot = XmlRootElement.read (aBytes, new SAXReaderSettings (), aErrorList);
    if (aRoot == null)
    {
      aErrorList.add (SingleError.builderError ().errorText ("XSLT is not well-formed XML").build ());
      return false;
    }

    // Check root element
    final String sLocalName = aRoot.getLocalName ();
    if (!EXPECTED_LOCAL_NAME.equals (sLocalName) && !EXPECTED_LOCAL_NAME_SYNONYM.equals (sLocalName))
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The root element name for XSLT must be '" +
                                             EXPECTED_LOCAL_NAME +
                                             "' or '" +
                                             EXPECTED_LOCAL_NAME_SYNONYM +
                                             "' but is '" +
                                             sLocalName +
                                             "'")
                                 .build ());
      return false;
    }

    final String sNamespaceURI = aRoot.getNamespaceURI ();
    if (!EXPECTED_NAMESPACE_URI.equals (sNamespaceURI))
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The root element namespace URI for XSLT must be '" +
                                             EXPECTED_NAMESPACE_URI +
                                             "' but is '" +
                                             sNamespaceURI +
                                             "'")
                                 .build ());
      return false;
    }

    return true;
  }
}
