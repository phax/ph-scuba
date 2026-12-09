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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;

/**
 * The container (e.g. a ZIP archive) in which a validated content is located. It gives a content
 * validator access to the other entries of the same container, e.g. to resolve the includes and
 * imports of an XSD. All paths are relative to the root of the container and use <code>/</code> as
 * separator.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
public interface IUploadContainerContext
{
  /**
   * @return The path of the validated entry, relative to the root of its container, e.g.
   *         <code>schema/main.xsd</code>. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  String getEntryPath ();

  /**
   * Get the content of another entry of the same container.
   *
   * @param sPath
   *        The normalised path of the entry, relative to the root of the container, without
   *        <code>.</code> or <code>..</code> segments, e.g. <code>schema/common.xsd</code>. May not
   *        be <code>null</code>.
   * @return The content of the entry or <code>null</code> if the container has no file entry with
   *         that path.
   * @throws IOException
   *         If the container cannot be read
   */
  byte @Nullable [] getEntryContent (@NonNull String sPath) throws IOException;
}
