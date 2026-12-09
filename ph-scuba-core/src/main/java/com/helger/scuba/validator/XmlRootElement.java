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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.string.StringHelper;
import com.helger.base.wrapper.Wrapper;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.xml.sax.WrappedCollectingSAXErrorHandler;
import com.helger.xml.serialize.read.SAXReader;
import com.helger.xml.serialize.read.SAXReaderSettings;

/**
 * The root element of an XML document, read with a SAX parser. The whole document is parsed, so
 * that it is checked for well-formedness, but no DOM is built, so that the memory needed does not
 * depend on the size of the document.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
@Immutable
final class XmlRootElement
{
  private final String m_sNamespaceURI;
  private final String m_sLocalName;

  private XmlRootElement (@Nullable final String sNamespaceURI, @NonNull final String sLocalName)
  {
    m_sNamespaceURI = sNamespaceURI;
    m_sLocalName = sLocalName;
  }

  /**
   * @return The namespace URI of the root element or <code>null</code> if it has none.
   */
  @Nullable
  String getNamespaceURI ()
  {
    return m_sNamespaceURI;
  }

  /**
   * @return The local name of the root element. Never <code>null</code>.
   */
  @NonNull
  String getLocalName ()
  {
    return m_sLocalName;
  }

  /**
   * Parse the provided XML document and get its root element.
   *
   * @param aBytes
   *        The XML document. May not be <code>null</code>.
   * @param aSettings
   *        The reader settings with the parser features to use. The content handler, the error
   *        handler and the exception callbacks are set by this method. May not be
   *        <code>null</code>.
   * @param aErrorList
   *        The error list to collect the parsing errors into. May not be <code>null</code>.
   * @return The root element or <code>null</code> if the document is not well-formed (the errors
   *         were added).
   */
  @Nullable
  static XmlRootElement read (final byte @NonNull [] aBytes,
                              @NonNull final SAXReaderSettings aSettings,
                              @NonNull final ErrorList aErrorList)
  {
    final Wrapper <XmlRootElement> aRoot = new Wrapper <> ();
    aSettings.setErrorHandler (new WrappedCollectingSAXErrorHandler (aErrorList))
             .setContentHandler (new DefaultHandler ()
             {
               @Override
               public void startElement (final String sURI,
                                         final String sLocalName,
                                         final String sQName,
                                         final Attributes aAttributes)
               {
                 // Only the first element is the root element
                 if (aRoot.get () == null)
                   aRoot.set (new XmlRootElement (StringHelper.isEmpty (sURI) ? null : sURI,
                                                  StringHelper.isEmpty (sLocalName) ? sQName : sLocalName));
               }
             });
    aSettings.exceptionCallbacks ()
             .set (ex -> aErrorList.add (SingleError.builderError ()
                                                    .errorText ("Error parsing XML")
                                                    .linkedException (ex)
                                                    .build ()));
    if (SAXReader.readXMLSAX (new NonBlockingByteArrayInputStream (aBytes), aSettings).isFailure ())
      return null;
    return aRoot.get ();
  }
}
