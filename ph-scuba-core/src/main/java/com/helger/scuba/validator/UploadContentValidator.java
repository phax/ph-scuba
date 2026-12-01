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
import java.util.Locale;
import java.util.ServiceLoader;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.repo.toc.IRepoStorageWithToc;
import com.helger.io.zip.ZipWalkerSettings;
import com.helger.scuba.api.spi.IUploadContainerContext;
import com.helger.scuba.api.spi.IUploadContentValidatorRegistry;
import com.helger.scuba.api.spi.IUploadContentValidatorSPI;
import com.helger.scuba.upload.ScubaUploaderSettings;

/**
 * Central content validation dispatcher. Loads all {@link IUploadContentValidatorSPI}
 * implementations via {@link ServiceLoader} and dispatches validation by file extension.
 * <p>
 * Supports nested context paths for hierarchical validation (e.g., ZIP entries). Error messages are
 * prefixed with the context path so the user can identify where in a nested structure an error
 * occurred.
 *
 * @author Philip Helger
 */
public class UploadContentValidator implements IUploadContentValidatorRegistry
{
  private static final Logger LOGGER = LoggerFactory.getLogger (UploadContentValidator.class);
  private final ICommonsList <IUploadContentValidatorSPI> m_aValidators;

  @NonNull
  private static String _unifyFileExt (@NonNull final String sFileExt)
  {
    return sFileExt.toLowerCase (Locale.ROOT);
  }

  @Nullable
  private IUploadContentValidatorSPI _findValidator (@NonNull final String sFileExt)
  {
    final String sRealFileExt = _unifyFileExt (sFileExt);
    // First match wins, so the validator loaded first takes precedence
    for (final IUploadContentValidatorSPI aValidator : m_aValidators)
      if (aValidator.getSupportedFileExtensions ().contains (sRealFileExt))
        return aValidator;
    return null;
  }

  /**
   * Pass the content check related settings to the built-in validators that were loaded.
   *
   * @param aSettings
   *        The settings to apply. May not be <code>null</code>.
   */
  private void _applySettings (@NonNull final ScubaUploaderSettings aSettings)
  {
    final ZipContentValidator aZipValidator = getValidatorOfClass (ZipContentValidator.class);
    if (aZipValidator != null)
    {
      final ZipWalkerSettings aZipWalkerSettings = aSettings.getZipWalkerSettings ();
      if (aZipWalkerSettings != null)
        aZipValidator.setZipWalkerSettings (aZipWalkerSettings);
      aZipValidator.setSkipMacOsFolder (aSettings.isSkipZipMacOsFolder ());
    }

    final XsdContentValidator aXsdValidator = getValidatorOfClass (XsdContentValidator.class);
    if (aXsdValidator != null)
      aXsdValidator.setCompileSchema (aSettings.isCompileXsd ());
  }

  /**
   * Constructor with the default settings. Loads all {@link IUploadContentValidatorSPI}
   * implementations via {@link ServiceLoader} and initializes them with the provided repository
   * storage.
   *
   * @param aRepo
   *        The repository storage. May not be <code>null</code>.
   */
  public UploadContentValidator (@NonNull final IRepoStorageWithToc aRepo)
  {
    this (aRepo, new ScubaUploaderSettings ());
  }

  /**
   * Constructor. Loads all {@link IUploadContentValidatorSPI} implementations via
   * {@link ServiceLoader}, initializes them with the provided repository storage and passes the
   * content check related settings (ZIP limits, handling of the macOS folder in ZIP archives, XSD
   * compilation) to the built-in validators. The validator instances belong to this object, so the
   * settings do not affect other instances.
   *
   * @param aRepo
   *        The repository storage. May not be <code>null</code>.
   * @param aSettings
   *        The settings to apply. May not be <code>null</code>.
   * @since 1.2.1
   */
  public UploadContentValidator (@NonNull final IRepoStorageWithToc aRepo,
                                 @NonNull final ScubaUploaderSettings aSettings)
  {
    ValueEnforcer.notNull (aRepo, "Repo");
    ValueEnforcer.notNull (aSettings, "Settings");

    // Load all SPI validators
    m_aValidators = new CommonsArrayList <> ();
    for (final IUploadContentValidatorSPI aValidator : ServiceLoader.load (IUploadContentValidatorSPI.class))
    {
      // Check all supported file extensions for duplicates
      for (final String sFileExt : aValidator.getSupportedFileExtensions ())
      {
        final IUploadContentValidatorSPI aExisting = _findValidator (sFileExt);
        if (aExisting != null)
          LOGGER.warn ("The upload content validator '" +
                       aValidator.getClass ().getName () +
                       "' is ignored for file extension '" +
                       sFileExt +
                       "' because '" +
                       aExisting.getClass ().getName () +
                       "' was loaded before for it");
      }
      aValidator.initRepoStorage (aRepo);
      aValidator.initContentValidatorRegistry (this);
      m_aValidators.add (aValidator);
      LOGGER.info ("Loaded upload content validator '" +
                   aValidator.getClass ().getName () +
                   "' for extensions " +
                   aValidator.getSupportedFileExtensions ());
    }
    _applySettings (aSettings);
  }

  public boolean hasValidatorForExtension (@NonNull final String sFileExt)
  {
    return _findValidator (sFileExt) != null;
  }

  /**
   * Get the loaded validator of the provided class, e.g. to configure it. Each validator class is
   * loaded at most once by the {@link ServiceLoader}.
   *
   * @param <T>
   *        The validator type
   * @param aClass
   *        The class of the validator. May not be <code>null</code>.
   * @return <code>null</code> if no validator of that class was loaded. Note: a returned validator
   *         is only used for those file extensions, for which no other validator was loaded before.
   * @since 1.2.0
   */
  @Nullable
  public <T extends IUploadContentValidatorSPI> T getValidatorOfClass (@NonNull final Class <T> aClass)
  {
    ValueEnforcer.notNull (aClass, "Class");
    for (final IUploadContentValidatorSPI aValidator : m_aValidators)
      if (aClass.isInstance (aValidator))
        return aClass.cast (aValidator);
    return null;
  }

  public boolean validateContent (@NonNull final String sContextPath,
                                  @NonNull final String sFileExt,
                                  @NonNull final InputStream aIS,
                                  @NonNull final ErrorList aErrorList) throws IOException
  {
    return validateContent (sContextPath, sFileExt, aIS, null, aErrorList);
  }

  @Override
  public boolean validateContent (@NonNull final String sContextPath,
                                  @NonNull final String sFileExt,
                                  @NonNull final InputStream aIS,
                                  @Nullable final IUploadContainerContext aContainer,
                                  @NonNull final ErrorList aErrorList) throws IOException
  {
    ValueEnforcer.notNull (sContextPath, "ContextPath");
    ValueEnforcer.notNull (sFileExt, "FileExt");
    ValueEnforcer.notNull (aIS, "InputStream");
    ValueEnforcer.notNull (aErrorList, "ErrorList");

    LOGGER.info ("Checking content for" +
                 (sContextPath.isEmpty () ? "" : " '" + sContextPath + "'") +
                 " file extension '" +
                 sFileExt +
                 "'");
    try
    {
      final IUploadContentValidatorSPI aValidator = _findValidator (sFileExt);
      if (aValidator == null)
        throw new IllegalArgumentException ("Unsupported file extension '" +
                                            sFileExt +
                                            "' - no SPI validator registered");

      // Collect errors in a local list so we can prefix them with context path
      final ErrorList aLocalErrors = new ErrorList ();
      // SPI validators register lower case extensions only
      final boolean bValid = aValidator.isValidContent (_unifyFileExt (sFileExt),
                                                     aIS,
                                                     aContainer,
                                                     aLocalErrors);

      // Transfer errors with context path prefix
      for (final IError aError : aLocalErrors)
      {
        if (sContextPath.isEmpty ())
        {
          // No prefix needed at top level
          aErrorList.add (aError);
        }
        else
        {
          // Prefix error text with context path
          aErrorList.add (SingleError.builder (aError)
                                     .errorText (sContextPath + ": " + aError.getErrorText (Locale.ROOT))
                                     .build ());
        }
      }

      return bValid;
    }
    finally
    {
      LOGGER.info ("Finished checking content for" +
                   (sContextPath.isEmpty () ? "" : " '" + sContextPath + "'") +
                   " file extension '" +
                   sFileExt +
                   "'");
    }
  }
}
