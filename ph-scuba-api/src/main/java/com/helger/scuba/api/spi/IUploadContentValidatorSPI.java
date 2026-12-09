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

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIInterface;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * SPI interface for content validation based on file extension. Implementations are discovered via
 * {@link java.util.ServiceLoader} and registered in
 * {@code META-INF/services/com.helger.scuba.api.spi.IUploadContentValidatorSPI}.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface IUploadContentValidatorSPI
{
  /**
   * @return The set of file extensions this validator can handle. Each extension must start with a
   *         dot and must be in lower case (e.g., ".xsd", ".sch"), because file extensions are
   *         matched case-insensitively. Never <code>null</code> and never empty.
   */
  @NonNull
  @Nonempty
  ICommonsSet <String> getSupportedFileExtensions ();

  /**
   * Initialize this validator. Called once after SPI discovery, before any content is validated.
   * Validators that need the repository storage, the registry for recursive validation or the
   * settings of the uploader take them from the context.
   *
   * @param aContext
   *        The initialization context. May not be <code>null</code>.
   * @since 2.0.0
   */
  default void init (@NonNull final IUploadContentValidatorInitContext aContext)
  {
    // Default: do nothing. Override if validation needs the context.
  }

  /**
   * Validate the content of a file with the given extension that may be located in a container,
   * e.g. a ZIP archive. Validators that need the other entries of the container (e.g. to resolve
   * the includes of an XSD) use the container, all others ignore it.
   *
   * @param sFileExt
   *        The file extension including the leading dot in lower case (e.g., ".xsd"). Never
   *        <code>null</code>.
   * @param aIS
   *        The input stream to read the content from. Will be closed by the caller. Never
   *        <code>null</code>.
   * @param aContainer
   *        The container of the content. <code>null</code> if the content is not located in a
   *        container (top level).
   * @param aErrorList
   *        The error list to collect all validation errors into. Never <code>null</code>.
   * @return {@code true} if the content is valid for this file type, {@code false} otherwise.
   * @throws IOException
   *         On IO error
   * @since 2.0.0 with the container parameter
   */
  boolean isValidContent (@NonNull String sFileExt,
                          @NonNull InputStream aIS,
                          @Nullable IUploadContainerContext aContainer,
                          @NonNull ErrorList aErrorList) throws IOException;
}
