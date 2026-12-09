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

import org.jspecify.annotations.NonNull;

import com.helger.diver.repo.toc.IRepoStorageWithToc;
import com.helger.scuba.api.ScubaUploaderSettings;

/**
 * The context passed to {@link IUploadContentValidatorSPI#init(IUploadContentValidatorInitContext)}
 * once after SPI discovery. It gives a validator access to everything it may need besides the
 * content to validate.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
public interface IUploadContentValidatorInitContext
{
  /**
   * @return The repository storage the content is uploaded to, e.g. for resolution checks. Never
   *         <code>null</code>.
   */
  @NonNull
  IRepoStorageWithToc getRepoStorage ();

  /**
   * @return The content validator registry. Validators that need to recursively validate nested
   *         content (e.g., the files inside a ZIP archive) use it for recursive dispatch. Never
   *         <code>null</code>.
   */
  @NonNull
  IUploadContentValidatorRegistry getRegistry ();

  /**
   * @return The settings of the uploader the validator belongs to. A validator reads the settings
   *         relevant to it (e.g. the ZIP limits) and must not modify them. Never <code>null</code>.
   */
  @NonNull
  ScubaUploaderSettings getSettings ();
}
