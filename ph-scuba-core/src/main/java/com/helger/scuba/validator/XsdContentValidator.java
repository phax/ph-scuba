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
import java.net.URI;
import java.net.URISyntaxException;

import javax.xml.XMLConstants;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.SAXException;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.io.streamprovider.ByteArrayInputStreamProvider;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.scuba.api.spi.IUploadContainerContext;
import com.helger.scuba.api.spi.IUploadContentValidatorSPI;
import com.helger.xml.EXMLParserFeature;
import com.helger.xml.ls.ResourceLSInput;
import com.helger.xml.XMLHelper;
import com.helger.xml.sax.WrappedCollectingSAXErrorHandler;
import com.helger.xml.serialize.read.DOMReader;
import com.helger.xml.serialize.read.DOMReaderSettings;

/**
 * Content validator for XML Schema files (.xsd). Checks XML well-formedness and verifies root
 * element is {@code schema} in the W3C XML Schema namespace. Like phive loads XSDs, a DOCTYPE with
 * an internal subset is allowed, but external DTDs and external entities are never loaded.
 * <p>
 * Optionally ({@link #setCompileSchema(boolean)}) the XSD is also compiled. The includes and
 * imports are only resolved against the other entries of the same ZIP archive (see
 * {@link IUploadContainerContext}); any other reference (another repository artefact, a local file,
 * a network resource) is an error. Nothing is ever loaded from outside of the upload.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class XsdContentValidator implements IUploadContentValidatorSPI
{
  /** The file extension handled by this validator. */
  public static final String FILE_EXT_XSD = ".xsd";

  /**
   * Default: do not compile the XSD
   *
   * @since 1.2.1
   */
  public static final boolean DEFAULT_COMPILE_SCHEMA = false;

  private static final String EXPECTED_LOCAL_NAME = "schema";
  private static final String EXPECTED_NAMESPACE_URI = XMLConstants.W3C_XML_SCHEMA_NS_URI;
  // The URI scheme of the system IDs of the compiled XSDs. Java cannot open it, so nothing outside
  // of the upload can be loaded.
  private static final String SYSTEM_ID_SCHEME = "scuba-upload";
  // The path of a top level XSD, that is not in a container
  private static final String TOP_LEVEL_PATH = "upload.xsd";

  private boolean m_bCompileSchema = DEFAULT_COMPILE_SCHEMA;

  @NonNull
  private static String _getSystemID (@NonNull final String sPath)
  {
    return SYSTEM_ID_SCHEME + ":/" + sPath;
  }

  /**
   * Resolves the includes and imports of a compiled XSD against the other entries of its
   * container. Every reference that cannot be resolved is an error.
   */
  private static final class ContainerLSResourceResolver implements LSResourceResolver
  {
    private final IUploadContainerContext m_aContainer;
    private final ErrorList m_aErrorList;

    ContainerLSResourceResolver (@Nullable final IUploadContainerContext aContainer,
                                 @NonNull final ErrorList aErrorList)
    {
      m_aContainer = aContainer;
      m_aErrorList = aErrorList;
    }

    /**
     * @param sSystemID
     *        The referenced system ID. May not be <code>null</code>.
     * @param sBaseURI
     *        The system ID of the referencing XSD. May be <code>null</code>.
     * @return The normalised path inside the container, or <code>null</code> if the reference does
     *         not point inside the container.
     */
    @Nullable
    private static String _getContainerPath (@NonNull final String sSystemID, @Nullable final String sBaseURI)
    {
      try
      {
        final URI aBase = new URI (sBaseURI != null ? sBaseURI : _getSystemID (TOP_LEVEL_PATH));
        final URI aResolved = aBase.resolve (new URI (sSystemID)).normalize ();
        if (!SYSTEM_ID_SCHEME.equals (aResolved.getScheme ()))
          return null;
        final String sPath = aResolved.getPath ();
        // A reference may not leave the root of the container
        if (sPath == null || !sPath.startsWith ("/") || sPath.startsWith ("/../") || aResolved.getQuery () != null)
          return null;
        return sPath.substring (1);
      }
      catch (final URISyntaxException ex)
      {
        return null;
      }
    }

    @Nullable
    public LSInput resolveResource (@NonNull final String sType,
                                    @Nullable final String sNamespaceURI,
                                    @Nullable final String sPublicID,
                                    @Nullable final String sSystemID,
                                    @Nullable final String sBaseURI)
    {
      if (sSystemID == null)
      {
        // E.g. an import without schemaLocation - there is nothing to load
        return null;
      }

      final String sPath = _getContainerPath (sSystemID, sBaseURI);
      byte [] aContent = null;
      if (sPath != null && m_aContainer != null)
      {
        try
        {
          aContent = m_aContainer.getEntryContent (sPath);
        }
        catch (final IOException ex)
        {
          m_aErrorList.add (SingleError.builderError ()
                                       .errorText ("Failed to read '" + sPath + "' of the ZIP archive")
                                       .linkedException (ex)
                                       .build ());
        }
      }

      if (aContent == null)
      {
        // Returning null lets the SchemaFactory try to load it, which it is not allowed to.
        // Depending on the reference that is only a warning, so it is reported as error here.
        m_aErrorList.add (SingleError.builderError ()
                                     .errorText ("Cannot resolve the schema reference '" +
                                                 sSystemID +
                                                 "'" +
                                                 (sBaseURI != null ? " of '" + sBaseURI + "'" : "") +
                                                 " - only references to other files of the same ZIP archive are supported")
                                     .build ());
        return null;
      }
      return new ResourceLSInput (new ByteArrayInputStreamProvider (aContent), _getSystemID (sPath));
    }
  }

  /** Default constructor. */
  public XsdContentValidator ()
  {}

  /**
   * @return {@code true} if the XSD is compiled, {@code false} if only well-formedness and the root
   *         element are checked. Default is {@value #DEFAULT_COMPILE_SCHEMA}.
   * @since 1.2.1
   */
  public boolean isCompileSchema ()
  {
    return m_bCompileSchema;
  }

  /**
   * Set whether the XSD is compiled.
   *
   * @param bCompile
   *        {@code true} to compile, {@code false} to only check well-formedness and the root
   *        element.
   * @since 1.2.1
   */
  public void setCompileSchema (final boolean bCompile)
  {
    m_bCompileSchema = bCompile;
  }

  @NonNull
  public ICommonsSet <String> getSupportedFileExtensions ()
  {
    return new CommonsHashSet <> (FILE_EXT_XSD);
  }

  /**
   * Compile the XSD.
   *
   * @param aDoc
   *        The parsed XSD. May not be <code>null</code>.
   * @param aContainer
   *        The container of the XSD for resolving includes and imports. May be <code>null</code>.
   * @param aErrorList
   *        The error list to fill. May not be <code>null</code>.
   * @return <code>true</code> if the XSD was compiled without errors.
   */
  private static boolean _compileSchema (@NonNull final Document aDoc,
                                         @Nullable final IUploadContainerContext aContainer,
                                         @NonNull final ErrorList aErrorList)
  {
    final ErrorList aLocalErrors = new ErrorList ();
    final SchemaFactory aSF = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try
    {
      // Never load anything by URL - everything comes from the resolver
      aSF.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, true);
      aSF.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      aSF.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, SYSTEM_ID_SCHEME);
    }
    catch (final SAXException ex)
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The XML Schema implementation does not support the needed security settings - cannot compile the XSD")
                                 .linkedException (ex)
                                 .build ());
      return false;
    }
    aSF.setErrorHandler (new WrappedCollectingSAXErrorHandler (aLocalErrors));
    aSF.setResourceResolver (new ContainerLSResourceResolver (aContainer, aLocalErrors));

    final String sSystemID = _getSystemID (aContainer != null ? aContainer.getEntryPath () : TOP_LEVEL_PATH);
    try
    {
      aSF.newSchema (new DOMSource (aDoc, sSystemID));
    }
    catch (final SAXException ex)
    {
      // Usually reported to the error handler before
      if (!aLocalErrors.containsAtLeastOneError ())
        aLocalErrors.add (SingleError.builderError ()
                                     .errorText ("Failed to compile the XSD")
                                     .linkedException (ex)
                                     .build ());
    }
    aErrorList.addAll (aLocalErrors);
    return !aLocalErrors.containsAtLeastOneError ();
  }

  public boolean isValidContent (@NonNull final String sFileExt,
                                 @NonNull final InputStream aIS,
                                 @NonNull final ErrorList aErrorList)
  {
    return isValidContent (sFileExt, aIS, null, aErrorList);
  }

  @Override
  public boolean isValidContent (@NonNull final String sFileExt,
                                 @NonNull final InputStream aIS,
                                 @Nullable final IUploadContainerContext aContainer,
                                 @NonNull final ErrorList aErrorList)
  {
    // Check well-formedness
    final DOMReaderSettings aDRS = new DOMReaderSettings ().setErrorHandler (new WrappedCollectingSAXErrorHandler (aErrorList));
    // Like phive loads XSDs (XMLSchemaCache.createXSDSchemaFactory): a DOCTYPE with an internal
    // subset is allowed (e.g. the xmldsig XSD of UBL 2.1), but nothing external is loaded. Secure
    // processing limits the entity expansion.
    aDRS.setFeatureValue (EXMLParserFeature.SECURE_PROCESSING, true)
        .setFeatureValue (EXMLParserFeature.DISALLOW_DOCTYPE_DECL, false)
        .setFeatureValue (EXMLParserFeature.EXTERNAL_GENERAL_ENTITIES, false)
        .setFeatureValue (EXMLParserFeature.EXTERNAL_PARAMETER_ENTITIES, false)
        .setFeatureValue (EXMLParserFeature.LOAD_EXTERNAL_DTD, false);
    aDRS.exceptionCallbacks ()
        .set (ex -> aErrorList.add (SingleError.builderError ()
                                               .errorText ("Error parsing XML")
                                               .linkedException (ex)
                                               .build ()));
    final Document aDoc = DOMReader.readXMLDOM (aIS, aDRS);
    if (aDoc == null || aDoc.getDocumentElement () == null)
    {
      aErrorList.add (SingleError.builderError ().errorText ("XSD is not well-formed XML").build ());
      return false;
    }

    // Check root element
    final String sLocalName = XMLHelper.getLocalNameOrTagName (aDoc.getDocumentElement ());
    if (!EXPECTED_LOCAL_NAME.equals (sLocalName))
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The root element name for XSD must be '" +
                                             EXPECTED_LOCAL_NAME +
                                             "' but is '" +
                                             sLocalName +
                                             "'")
                                 .build ());
      return false;
    }

    final String sNamespaceURI = aDoc.getDocumentElement ().getNamespaceURI ();
    if (!EXPECTED_NAMESPACE_URI.equals (sNamespaceURI))
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("The root element namespace URI for XSD must be '" +
                                             EXPECTED_NAMESPACE_URI +
                                             "' but is '" +
                                             sNamespaceURI +
                                             "'")
                                 .build ());
      return false;
    }

    if (m_bCompileSchema)
      return _compileSchema (aDoc, aContainer, aErrorList);
    return true;
  }
}
