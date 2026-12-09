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

import com.helger.diagnostics.error.list.ErrorList;

/**
 * Registry for content validators. Provides a central dispatch point for validating content by file
 * extension, with support for nested context paths (e.g., when validating files inside a ZIP
 * archive).
 * <p>
 * The context path is prepended to error messages so that nested validation errors carry the full
 * path context. For example, validating a file inside a ZIP produces errors like:
 * {@code "zip:inner-dir/schema.xsd: The root element ..."}, and for a file inside a nested ZIP
 * {@code "zip:inner.zip/schema.xsd: The root element ..."}
 *
 * @author Philip Helger
 */
public interface IUploadContentValidatorRegistry
{
  /**
   * Check if a validator is registered for the given file extension.
   *
   * @param sFileExt
   *        The file extension including the leading dot. Never <code>null</code>.
   * @return {@code true} if a validator exists for this extension.
   */
  boolean hasValidatorForExtension (@NonNull String sFileExt);

  /**
   * Validate the content of a file with the given extension that may be located in a container
   * (e.g. a ZIP archive), using the provided context path for error message prefixing. The
   * container is passed to the validator, so that it can access the other entries of the
   * container.
   *
   * @param sContextPath
   *        The context path for error messages. May be empty for top-level validation. For nested
   *        validation (e.g., inside a ZIP), this contains the prefix "zip:" and the full path of
   *        the entry in the archive (e.g., "zip:subdir/schema.xsd"). Never <code>null</code>.
   * @param sFileExt
   *        The file extension including the leading dot (e.g., ".xsd"). Never <code>null</code>.
   * @param aIS
   *        The input stream to read the content from. Never <code>null</code>.
   * @param aContainer
   *        The container of the content. May be <code>null</code> if the content is not located in
   *        a container.
   * @param aErrorList
   *        The error list to collect all validation errors into. Never <code>null</code>.
   * @return {@code true} if the content is valid, {@code false} otherwise.
   * @throws IOException
   *         On IO error
   * @since 2.0.0 with the container parameter
   */
  boolean validateContent (@NonNull String sContextPath,
                           @NonNull String sFileExt,
                           @NonNull InputStream aIS,
                           @Nullable IUploadContainerContext aContainer,
                           @NonNull ErrorList aErrorList) throws IOException;
}
