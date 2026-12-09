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

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.diver.repo.toc.IRepoStorageWithToc;
import com.helger.scuba.api.ScubaUploaderSettings;

/**
 * Default implementation of {@link IUploadContentValidatorInitContext}.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
@Immutable
public final class UploadContentValidatorInitContext implements IUploadContentValidatorInitContext
{
  private final IRepoStorageWithToc m_aRepo;
  private final IUploadContentValidatorRegistry m_aRegistry;
  private final ScubaUploaderSettings m_aSettings;

  /**
   * Constructor.
   *
   * @param aRepo
   *        The repository storage. May not be <code>null</code>.
   * @param aRegistry
   *        The content validator registry. May not be <code>null</code>.
   * @param aSettings
   *        The settings. They are copied. May not be <code>null</code>.
   */
  public UploadContentValidatorInitContext (@NonNull final IRepoStorageWithToc aRepo,
                                            @NonNull final IUploadContentValidatorRegistry aRegistry,
                                            @NonNull final ScubaUploaderSettings aSettings)
  {
    ValueEnforcer.notNull (aRepo, "Repo");
    ValueEnforcer.notNull (aRegistry, "Registry");
    ValueEnforcer.notNull (aSettings, "Settings");
    m_aRepo = aRepo;
    m_aRegistry = aRegistry;
    m_aSettings = aSettings.getClone ();
  }

  @NonNull
  public IRepoStorageWithToc getRepoStorage ()
  {
    return m_aRepo;
  }

  @NonNull
  public IUploadContentValidatorRegistry getRegistry ()
  {
    return m_aRegistry;
  }

  @NonNull
  public ScubaUploaderSettings getSettings ()
  {
    return m_aSettings;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Repo", m_aRepo)
                                       .append ("Registry", m_aRegistry)
                                       .append ("Settings", m_aSettings)
                                       .getToString ();
  }
}
