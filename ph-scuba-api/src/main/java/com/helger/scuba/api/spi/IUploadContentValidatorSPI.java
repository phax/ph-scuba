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
import com.helger.diver.repo.toc.IRepoStorageWithToc;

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
   * Initialize this validator with the repository storage. Called once after SPI discovery.
   *
   * @param aRepo
   *        The repository storage to use for resolution checks. May not be <code>null</code>.
   */
  default void initRepoStorage (@NonNull final IRepoStorageWithToc aRepo)
  {
    // Default: do nothing. Override if validation needs repository access.
  }

  /**
   * Initialize this validator with the content validator registry. Called once after SPI discovery.
   * Validators that need to recursively validate nested content (e.g., files inside a ZIP) should
   * store this reference and use it for recursive dispatch.
   *
   * @param aRegistry
   *        The content validator registry for recursive validation. May not be <code>null</code>.
   */
  default void initContentValidatorRegistry (@NonNull final IUploadContentValidatorRegistry aRegistry)
  {
    // Default: do nothing. Override if recursive validation is needed.
  }

  /**
   * Validate the content of a file with the given extension.
   *
   * @param sFileExt
   *        The file extension including the leading dot in lower case (e.g., ".xsd"). Never
   *        <code>null</code>.
   * @param aIS
   *        The input stream to read the content from. Will be closed by the caller. Never
   *        <code>null</code>.
   * @param aErrorList
   *        The error list to collect all validation errors into. Never <code>null</code>.
   * @return {@code true} if the content is valid for this file type, {@code false} otherwise.
   * @throws IOException
   *         On IO error
   */
  boolean isValidContent (@NonNull String sFileExt,
                          @NonNull InputStream aIS,
                          @NonNull ErrorList aErrorList) throws IOException;

  /**
   * Validate the content of a file with the given extension that may be located in a container,
   * e.g. a ZIP archive. Validators that need the other entries of the container (e.g. to resolve
   * the includes of an XSD) override this method. The default implementation ignores the container
   * and calls {@link #isValidContent(String, InputStream, ErrorList)}.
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
   * @since 1.2.1
   */
  default boolean isValidContent (@NonNull final String sFileExt,
                                  @NonNull final InputStream aIS,
                                  @Nullable final IUploadContainerContext aContainer,
                                  @NonNull final ErrorList aErrorList) throws IOException
  {
    return isValidContent (sFileExt, aIS, aErrorList);
  }
}
