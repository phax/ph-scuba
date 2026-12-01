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
package com.helger.scuba.upload;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.equals.EqualsHelper;
import com.helger.base.hashcode.HashCodeGenerator;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.io.zip.ZipWalkerSettings;
import com.helger.scuba.validator.ZipContentValidator;

/**
 * Settings for the {@link ScubaUploader}. This class acts as both the settings container and the
 * builder (mutable, chainable setters).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class ScubaUploaderSettings
{
  /** Default: do not allow upload of artifacts with unknown file extensions */
  public static final boolean DEFAULT_ALLOW_UPLOAD_WITH_UNKNOWN_EXTENSION = false;
  /** Default: do not allow overwriting existing artifacts */
  public static final boolean DEFAULT_ALLOW_OVERWRITE_EXISTING = false;
  /**
   * Default: skip the folder <code>__MACOSX/</code> of ZIP archives created on macOS
   *
   * @since 1.2.1
   */
  public static final boolean DEFAULT_SKIP_ZIP_MACOS_FOLDER = ZipContentValidator.DEFAULT_SKIP_MACOS_FOLDER;
  /**
   * Default: do not compile XSDs, only check them for well-formedness and the root element
   *
   * @since 1.2.1
   */
  public static final boolean DEFAULT_COMPILE_XSD = false;

  private boolean m_bAllowUploadWithUnknownExtension = DEFAULT_ALLOW_UPLOAD_WITH_UNKNOWN_EXTENSION;
  private boolean m_bAllowOverwriteExisting = DEFAULT_ALLOW_OVERWRITE_EXISTING;
  private ZipWalkerSettings m_aZipWalkerSettings;
  private boolean m_bSkipZipMacOsFolder = DEFAULT_SKIP_ZIP_MACOS_FOLDER;
  private boolean m_bCompileXsd = DEFAULT_COMPILE_XSD;

  /**
   * Default constructor with all default settings.
   */
  public ScubaUploaderSettings ()
  {}

  /**
   * Check if artifacts with unknown file extensions are allowed.
   *
   * @return {@code true} if artifacts with unknown file extensions (no SPI validator registered)
   *         are allowed to be uploaded without content validation, {@code false} if they should be
   *         rejected. Default is {@value #DEFAULT_ALLOW_UPLOAD_WITH_UNKNOWN_EXTENSION}.
   */
  public final boolean isAllowUploadWithUnknownExtension ()
  {
    return m_bAllowUploadWithUnknownExtension;
  }

  /**
   * Set whether artifacts with unknown file extensions should be allowed to be uploaded without
   * content validation.
   *
   * @param bAllow
   *        {@code true} to allow, {@code false} to reject.
   * @return this for chaining
   */
  @NonNull
  public final ScubaUploaderSettings setAllowUploadWithUnknownExtension (final boolean bAllow)
  {
    m_bAllowUploadWithUnknownExtension = bAllow;
    return this;
  }

  /**
   * Check if existing artifacts may be overwritten.
   *
   * @return {@code true} if existing artifacts may be overwritten, {@code false} if uploading to an
   *         existing key should be rejected. Default is {@value #DEFAULT_ALLOW_OVERWRITE_EXISTING}.
   */
  public final boolean isAllowOverwriteExisting ()
  {
    return m_bAllowOverwriteExisting;
  }

  /**
   * Set whether existing artifacts may be overwritten.
   *
   * @param bAllow
   *        {@code true} to allow, {@code false} to reject.
   * @return this for chaining
   */
  @NonNull
  public final ScubaUploaderSettings setAllowOverwriteExisting (final boolean bAllow)
  {
    m_bAllowOverwriteExisting = bAllow;
    return this;
  }

  /**
   * Get the limits applied when checking ZIP archives.
   *
   * @return A copy of the limits of this uploader or <code>null</code> if the global limits of
   *         {@link ZipContentValidator#getSettings()} apply. Default is <code>null</code>.
   * @since 1.2.1
   */
  @Nullable
  @ReturnsMutableCopy
  public final ZipWalkerSettings getZipWalkerSettings ()
  {
    return m_aZipWalkerSettings == null ? null : m_aZipWalkerSettings.getClone ();
  }

  /**
   * Set the limits applied when checking ZIP archives (nesting depth, number of entries, total
   * uncompressed size). They only apply to the uploader created with these settings.
   *
   * @param aZipWalkerSettings
   *        The limits to use. They are copied. May be <code>null</code> to use the global limits of
   *        {@link ZipContentValidator#getSettings()}.
   * @return this for chaining
   * @since 1.2.1
   */
  @NonNull
  public final ScubaUploaderSettings setZipWalkerSettings (@Nullable final ZipWalkerSettings aZipWalkerSettings)
  {
    m_aZipWalkerSettings = aZipWalkerSettings == null ? null : aZipWalkerSettings.getClone ();
    return this;
  }

  /**
   * Check if the folder <code>__MACOSX/</code> in the root of ZIP archives is skipped.
   *
   * @return {@code true} if the entries of the folder <code>__MACOSX/</code> (metadata files that
   *         macOS adds when creating a ZIP archive) are not checked, {@code false} if they are
   *         checked like all other entries. Default is {@value #DEFAULT_SKIP_ZIP_MACOS_FOLDER}.
   * @since 1.2.1
   */
  public final boolean isSkipZipMacOsFolder ()
  {
    return m_bSkipZipMacOsFolder;
  }

  /**
   * Set whether the folder <code>__MACOSX/</code> in the root of ZIP archives is skipped.
   *
   * @param bSkip
   *        {@code true} to skip it, {@code false} to check its entries like all other entries.
   * @return this for chaining
   * @since 1.2.1
   */
  @NonNull
  public final ScubaUploaderSettings setSkipZipMacOsFolder (final boolean bSkip)
  {
    m_bSkipZipMacOsFolder = bSkip;
    return this;
  }

  /**
   * Check if XSDs are compiled.
   *
   * @return {@code true} if XSDs are compiled, so that e.g. unresolvable type references and
   *         includes or imports are detected, {@code false} if they are only checked for
   *         well-formedness and the root element. Default is {@value #DEFAULT_COMPILE_XSD}.
   * @since 1.2.1
   */
  public final boolean isCompileXsd ()
  {
    return m_bCompileXsd;
  }

  /**
   * Set whether XSDs are compiled. Includes and imports are only resolved against the other entries
   * of the same ZIP archive; any other reference is an error.
   *
   * @param bCompile
   *        {@code true} to compile, {@code false} to only check well-formedness and the root
   *        element.
   * @return this for chaining
   * @since 1.2.1
   */
  @NonNull
  public final ScubaUploaderSettings setCompileXsd (final boolean bCompile)
  {
    m_bCompileXsd = bCompile;
    return this;
  }

  /**
   * Copy all settings from the provided source.
   *
   * @param aOther
   *        The source settings. May not be <code>null</code>.
   */
  public final void assignFrom (@NonNull final ScubaUploaderSettings aOther)
  {
    ValueEnforcer.notNull (aOther, "Other");
    setAllowUploadWithUnknownExtension (aOther.isAllowUploadWithUnknownExtension ());
    setAllowOverwriteExisting (aOther.isAllowOverwriteExisting ());
    setZipWalkerSettings (aOther.m_aZipWalkerSettings);
    setSkipZipMacOsFolder (aOther.isSkipZipMacOsFolder ());
    setCompileXsd (aOther.isCompileXsd ());
  }

  /**
   * Create a deep copy of these settings.
   *
   * @return A new mutable copy. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ScubaUploaderSettings getClone ()
  {
    final ScubaUploaderSettings ret = new ScubaUploaderSettings ();
    ret.assignFrom (this);
    return ret;
  }

  @Override
  public boolean equals (final Object o)
  {
    if (o == this)
      return true;
    if (o == null || !getClass ().equals (o.getClass ()))
      return false;
    final ScubaUploaderSettings rhs = (ScubaUploaderSettings) o;
    return m_bAllowUploadWithUnknownExtension == rhs.m_bAllowUploadWithUnknownExtension &&
           m_bAllowOverwriteExisting == rhs.m_bAllowOverwriteExisting &&
           EqualsHelper.equals (m_aZipWalkerSettings, rhs.m_aZipWalkerSettings) &&
           m_bSkipZipMacOsFolder == rhs.m_bSkipZipMacOsFolder &&
           m_bCompileXsd == rhs.m_bCompileXsd;
  }

  @Override
  public int hashCode ()
  {
    return new HashCodeGenerator (this).append (m_bAllowUploadWithUnknownExtension)
                                       .append (m_bAllowOverwriteExisting)
                                       .append (m_aZipWalkerSettings)
                                       .append (m_bSkipZipMacOsFolder)
                                       .append (m_bCompileXsd)
                                       .getHashCode ();
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("AllowUploadWithUnknownExtension", m_bAllowUploadWithUnknownExtension)
                                       .append ("AllowOverwriteExisting", m_bAllowOverwriteExisting)
                                       .append ("ZipWalkerSettings", m_aZipWalkerSettings)
                                       .append ("SkipZipMacOsFolder", m_bSkipZipMacOsFolder)
                                       .append ("CompileXsd", m_bCompileXsd)
                                       .getToString ();
  }
}
