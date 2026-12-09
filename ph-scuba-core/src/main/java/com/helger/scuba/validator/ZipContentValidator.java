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
import java.util.zip.ZipEntry;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.GuardedBy;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.CGlobal;
import com.helger.base.concurrent.SimpleReadWriteLock;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.stream.StreamHelper;
import com.helger.base.state.EContinue;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.io.file.FilenameHelper;
import com.helger.io.zip.IZipWalkerCallback;
import com.helger.io.zip.ZipWalkResult;
import com.helger.io.zip.ZipWalker;
import com.helger.io.zip.ZipWalkerSettings;
import com.helger.scuba.api.ScubaUploaderSettings;
import com.helger.scuba.api.spi.IUploadContainerContext;
import com.helger.scuba.api.spi.IUploadContentValidatorInitContext;
import com.helger.scuba.api.spi.IUploadContentValidatorRegistry;
import com.helger.scuba.api.spi.IUploadContentValidatorSPI;

/**
 * Content validator for ZIP files (.zip). Verifies that the content is a ZIP archive, that all ZIP
 * entries are readable and recursively validates entry content based on file extension using the
 * content validator registry. The archive is walked with the {@link ZipWalker}, which handles
 * nested ZIP archives itself, so that the limits of the {@link ZipWalkerSettings} (nesting depth,
 * number of entries, total uncompressed size) apply to the archive as a whole. The limits can be
 * changed globally with {@link #setSettings(ZipWalkerSettings)} or per instance with
 * {@link #setZipWalkerSettings(ZipWalkerSettings)}.
 * <p>
 * The entries of the folder {@value #MACOS_FOLDER} in the root of an archive (metadata files that
 * macOS adds when creating a ZIP archive) are skipped by default. Each entry is validated with an
 * {@link IUploadContainerContext} that gives access to the other entries of the same (nested)
 * archive, e.g. to resolve the includes and imports of an XSD.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ZipContentValidator implements IUploadContentValidatorSPI
{
  /** The file extension handled by this validator. */
  public static final String FILE_EXT_ZIP = ".zip";
  /**
   * The folder with the metadata files that macOS adds when creating a ZIP archive.
   *
   * @since 2.0.0
   */
  public static final String MACOS_FOLDER = "__MACOSX/";
  /**
   * Default: skip the folder {@value #MACOS_FOLDER}
   *
   * @since 2.0.0
   */
  public static final boolean DEFAULT_SKIP_MACOS_FOLDER = ScubaUploaderSettings.DEFAULT_SKIP_ZIP_MACOS_FOLDER;
  /**
   * The default maximum total uncompressed size of a ZIP archive in bytes, including nested
   * archives: 100 MiB. This is lower than the default of {@link ZipWalkerSettings}, because the
   * content of an archive is kept in memory while it is checked.
   *
   * @since 2.0.0
   */
  public static final long DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES = 100L * CGlobal.BYTES_PER_MEGABYTE;

  private static final Logger LOGGER = LoggerFactory.getLogger (ZipContentValidator.class);
  private static final SimpleReadWriteLock RW_LOCK = new SimpleReadWriteLock ();
  @GuardedBy ("RW_LOCK")
  private static ZipWalkerSettings s_aSettings = new ZipWalkerSettings ().setMaxTotalUncompressedBytes (DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES);

  private IUploadContentValidatorRegistry m_aRegistry;
  private ZipWalkerSettings m_aZipWalkerSettings;
  private boolean m_bSkipMacOsFolder = DEFAULT_SKIP_MACOS_FOLDER;

  @NonNull
  private static String _getFileExt (@NonNull final String sPath)
  {
    return "." + FilenameHelper.getExtension (sPath).toLowerCase (Locale.ROOT);
  }

  /**
   * Keeps track of the nested archives of one walk, so that the path of an entry can be split into
   * the path of its archive and the path inside that archive. The {@link ZipWalker} walks depth
   * first, so only the nested archives that are currently open need to be known. It also detects
   * paths that are not unique: duplicate entries and entries whose path collides with the path of
   * an entry of a nested archive (e.g. the entry <code>a.zip/b.xsd</code> next to the nested
   * archive <code>a.zip</code> that contains <code>b.xsd</code>).
   */
  private static final class ArchiveTracker
  {
    private final boolean m_bSkipMacOsFolder;
    // The paths of the currently open nested archives, each with a trailing slash, outermost first
    private final ICommonsList <String> m_aOpenArchivePrefixes = new CommonsArrayList <> ();
    // The paths of all file entries so far
    private final ICommonsSet <String> m_aAllPaths = new CommonsHashSet <> ();
    private String m_sConflictPath;

    ArchiveTracker (final boolean bSkipMacOsFolder)
    {
      m_bSkipMacOsFolder = bSkipMacOsFolder;
    }

    /**
     * @param sPath
     *        The full path of an entry, as provided by the walker. May not be <code>null</code>.
     * @return The path of the innermost archive of the entry including the trailing slash, or the
     *         empty string for an entry of the outermost archive. Never <code>null</code>.
     */
    @NonNull
    String getArchivePrefix (@NonNull final String sPath)
    {
      // Close the nested archives the entry is not part of. Each archive is closed only once, so
      // the effort is limited by the nesting depth.
      while (m_aOpenArchivePrefixes.isNotEmpty () && !sPath.startsWith (m_aOpenArchivePrefixes.getLastOrNull ()))
        m_aOpenArchivePrefixes.removeLastOrNull ();
      return m_aOpenArchivePrefixes.isEmpty () ? "" : m_aOpenArchivePrefixes.getLastOrNull ();
    }

    /**
     * Check an entry passed to
     * {@link IZipWalkerCallback#onEntry(String, ZipEntry, int, InputStream)}.
     *
     * @param sPath
     *        The full path of the entry. May not be <code>null</code>.
     * @param nDepth
     *        The nesting depth of the entry as provided by the walker.
     * @return <code>true</code> if no path conflict was found so far, <code>false</code> otherwise
     *         (see {@link #getConflictPath()}).
     */
    boolean checkEntry (@NonNull final String sPath, final int nDepth)
    {
      getArchivePrefix (sPath);
      // If the path matches more open archives than its real depth, it collides with the path of a
      // nested archive entry
      if (m_aOpenArchivePrefixes.size () != nDepth && m_sConflictPath == null)
        m_sConflictPath = sPath;
      return m_sConflictPath == null;
    }

    /**
     * @return The first path that is not unique or <code>null</code> if there is none.
     */
    @Nullable
    String getConflictPath ()
    {
      return m_sConflictPath;
    }

    /**
     * @param sPath
     *        The full path of an entry, as provided by the walker. May not be <code>null</code>.
     * @return <code>true</code> if the entry is part of the skipped folder {@value #MACOS_FOLDER}
     *         of its archive.
     */
    boolean isSkipped (@NonNull final String sPath)
    {
      return m_bSkipMacOsFolder && sPath.startsWith (getArchivePrefix (sPath) + MACOS_FOLDER);
    }

    boolean isNestedArchive (@NonNull final String sPath)
    {
      // Called by the walker for every file entry, before onEntry
      if (!m_aAllPaths.add (sPath) && m_sConflictPath == null)
        m_sConflictPath = sPath;

      // A skipped entry is never descended into, because it is no real archive
      if (isSkipped (sPath) || !FILE_EXT_ZIP.equals (_getFileExt (sPath)))
        return false;
      m_aOpenArchivePrefixes.add (sPath + "/");
      return true;
    }
  }

  /**
   * The entries of the ZIP archive of one validation. They are only read on the first request, with
   * a separate walk over the archive, so that the walk of the validation does not need to buffer
   * any entry.
   */
  private static final class ZipEntryCache
  {
    private final byte [] m_aZipBytes;
    private final ZipWalkerSettings m_aSettings;
    private final boolean m_bSkipMacOsFolder;
    private ICommonsMap <String, byte []> m_aEntries;

    ZipEntryCache (final byte @NonNull [] aZipBytes,
                   @NonNull final ZipWalkerSettings aSettings,
                   final boolean bSkipMacOsFolder)
    {
      m_aZipBytes = aZipBytes;
      m_aSettings = aSettings;
      m_bSkipMacOsFolder = bSkipMacOsFolder;
    }

    /**
     * @param sFullPath
     *        The full path of the entry, as provided by the walker. May not be <code>null</code>.
     * @return The content of the file entry or <code>null</code> if there is no such entry.
     */
    byte @Nullable [] getEntryContent (@NonNull final String sFullPath)
    {
      if (m_aEntries == null)
      {
        final ICommonsMap <String, byte []> aEntries = new CommonsHashMap <> ();
        final ArchiveTracker aTracker = new ArchiveTracker (m_bSkipMacOsFolder);
        final IZipWalkerCallback aCallback = new IZipWalkerCallback ()
        {
          @Override
          public boolean isNestedArchive (@NonNull final String sPath, @NonNull final ZipEntry aEntry)
          {
            return aTracker.isNestedArchive (sPath);
          }

          @NonNull
          public EContinue onEntry (@NonNull final String sPath,
                                    @NonNull final ZipEntry aEntry,
                                    final int nDepth,
                                    @NonNull final InputStream aEntryIS) throws IOException
          {
            // A conflict is reported by the validation walk
            if (!aTracker.checkEntry (sPath, nDepth))
              return EContinue.BREAK;
            if (!aTracker.isSkipped (sPath))
            {
              final byte [] aBytes = StreamHelper.getAllBytes (aEntryIS);
              if (aBytes != null)
                aEntries.put (sPath, aBytes);
            }
            return EContinue.CONTINUE;
          }
        };
        // The limits are the same as for the validation walk, so the size is bounded. A failure is
        // reported by the validation walk.
        final ZipWalkResult aResult = ZipWalker.walk (new NonBlockingByteArrayInputStream (m_aZipBytes),
                                                      m_aSettings,
                                                      aCallback);
        if (!aResult.isSuccess ())
          LOGGER.warn ("Failed to read all entries of the ZIP archive: " + aResult.getResult ());
        m_aEntries = aEntries;
      }
      return m_aEntries.get (sFullPath);
    }
  }

  /**
   * The {@link IUploadContainerContext} of a single ZIP entry.
   */
  private static final class ZipContainerContext implements IUploadContainerContext
  {
    private final ZipEntryCache m_aCache;
    private final String m_sArchivePrefix;
    private final String m_sEntryPath;

    ZipContainerContext (@NonNull final ZipEntryCache aCache,
                         @NonNull final String sArchivePrefix,
                         @NonNull @Nonempty final String sEntryPath)
    {
      m_aCache = aCache;
      m_sArchivePrefix = sArchivePrefix;
      m_sEntryPath = sEntryPath;
    }

    @NonNull
    @Nonempty
    public String getEntryPath ()
    {
      return m_sEntryPath;
    }

    public byte @Nullable [] getEntryContent (@NonNull final String sPath)
    {
      ValueEnforcer.notNull (sPath, "Path");
      // Only entries of the same (nested) archive
      return m_aCache.getEntryContent (m_sArchivePrefix + sPath);
    }
  }

  /** Default constructor. */
  public ZipContentValidator ()
  {}

  /**
   * @return A copy of the global limits applied when checking ZIP archives, for all instances
   *         without own limits. Never <code>null</code>. Defaults to the defaults of
   *         {@link ZipWalkerSettings}, except for the maximum total uncompressed size, which is
   *         {@value #DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES} bytes.
   * @since 1.2.0
   */
  @NonNull
  @ReturnsMutableCopy
  public static ZipWalkerSettings getSettings ()
  {
    return RW_LOCK.readLockedGet (s_aSettings::getClone);
  }

  /**
   * Set the global limits applied when checking ZIP archives. This applies to all instances without
   * own limits (see {@link #setZipWalkerSettings(ZipWalkerSettings)}).
   *
   * @param aSettings
   *        The settings to use. They are copied. May not be <code>null</code>.
   * @since 1.2.0
   */
  public static void setSettings (@NonNull final ZipWalkerSettings aSettings)
  {
    ValueEnforcer.notNull (aSettings, "Settings");
    final ZipWalkerSettings aCopy = aSettings.getClone ();
    RW_LOCK.writeLocked (() -> s_aSettings = aCopy);
  }

  /**
   * @return A copy of the limits of this instance or <code>null</code> if the global limits of
   *         {@link #getSettings()} apply.
   * @since 2.0.0
   */
  @Nullable
  @ReturnsMutableCopy
  public ZipWalkerSettings getZipWalkerSettings ()
  {
    return m_aZipWalkerSettings == null ? null : m_aZipWalkerSettings.getClone ();
  }

  /**
   * Set the limits of this instance. The instances are created by the
   * {@link UploadContentValidator} and are not shared, so they only apply to the uploader that owns
   * it.
   *
   * @param aZipWalkerSettings
   *        The settings to use. They are copied. May be <code>null</code> to use the global limits
   *        of {@link #getSettings()}.
   * @since 2.0.0
   */
  public void setZipWalkerSettings (@Nullable final ZipWalkerSettings aZipWalkerSettings)
  {
    m_aZipWalkerSettings = aZipWalkerSettings == null ? null : aZipWalkerSettings.getClone ();
  }

  /**
   * @return {@code true} if the entries of the folder {@value #MACOS_FOLDER} in the root of an
   *         archive are skipped. Default is {@value #DEFAULT_SKIP_MACOS_FOLDER}.
   * @since 2.0.0
   */
  public boolean isSkipMacOsFolder ()
  {
    return m_bSkipMacOsFolder;
  }

  /**
   * Set whether the entries of the folder {@value #MACOS_FOLDER} in the root of an archive are
   * skipped. This applies to the outermost archive and to nested archives.
   *
   * @param bSkip
   *        {@code true} to skip them, {@code false} to validate them like all other entries.
   * @since 2.0.0
   */
  public void setSkipMacOsFolder (final boolean bSkip)
  {
    m_bSkipMacOsFolder = bSkip;
  }

  @NonNull
  public ICommonsSet <String> getSupportedFileExtensions ()
  {
    return new CommonsHashSet <> (FILE_EXT_ZIP);
  }

  @Override
  public void init (@NonNull final IUploadContentValidatorInitContext aContext)
  {
    m_aRegistry = aContext.getRegistry ();
    final ScubaUploaderSettings aSettings = aContext.getSettings ();
    final ZipWalkerSettings aZipWalkerSettings = aSettings.getZipWalkerSettings ();
    if (aZipWalkerSettings != null)
      setZipWalkerSettings (aZipWalkerSettings);
    setSkipMacOsFolder (aSettings.isSkipZipMacOsFolder ());
  }

  @Nullable
  private static String _getErrorText (@NonNull final ZipWalkResult aResult, @NonNull final ZipWalkerSettings aSettings)
  {
    return switch (aResult.getResult ())
    {
      case NOT_A_ZIP -> "The content is not a ZIP archive";
      case BROKEN -> "Failed to read the ZIP archive";
      case MAX_ENTRY_COUNT_EXCEEDED -> "The ZIP archive contains more than " +
                                       aSettings.getMaxEntryCount () +
                                       " entries";
      case MAX_TOTAL_UNCOMPRESSED_BYTES_EXCEEDED -> "The total uncompressed size of the ZIP archive exceeds " +
                                                    aSettings.getMaxTotalUncompressedBytes () +
                                                    " bytes";
      case MAX_NESTING_DEPTH_EXCEEDED -> "The nested ZIP archive exceeds the maximum nesting depth of " +
                                         aSettings.getMaxNestingDepth ();
      // The errors were added by the content validator of the entry
      case SUCCESS, STOPPED_BY_CALLBACK -> null;
    };
  }

  public boolean isValidContent (@NonNull final String sFileExt,
                                 @NonNull final InputStream aIS,
                                 @Nullable final IUploadContainerContext aContainer,
                                 @NonNull final ErrorList aErrorList) throws IOException
  {
    // Snapshot of the settings, so that the walk and the error texts use the same limits
    final ZipWalkerSettings aSettings = m_aZipWalkerSettings != null ? m_aZipWalkerSettings.getClone ()
                                                                     : getSettings ();
    final boolean bSkipMacOsFolder = m_bSkipMacOsFolder;

    // Buffered, so that the entries can be read again for the container context
    final byte [] aZipBytes = StreamHelper.getAllBytes (aIS);
    if (aZipBytes == null)
      throw new IOException ("Failed to read the ZIP archive");

    final ArchiveTracker aTracker = new ArchiveTracker (bSkipMacOsFolder);
    final ZipEntryCache aCache = new ZipEntryCache (aZipBytes, aSettings, bSkipMacOsFolder);
    final IZipWalkerCallback aCallback = new IZipWalkerCallback ()
    {
      @Override
      public boolean isNestedArchive (@NonNull final String sPath, @NonNull final ZipEntry aEntry)
      {
        // The walker descends into nested ZIPs itself instead of dispatching them to this validator
        // again, so that its limits apply to the archive as a whole
        return aTracker.isNestedArchive (sPath);
      }

      @NonNull
      public EContinue onEntry (@NonNull final String sPath,
                                @NonNull final ZipEntry aEntry,
                                final int nDepth,
                                @NonNull final InputStream aEntryIS) throws IOException
      {
        // A path conflict stops the walk - it is reported afterwards
        if (!aTracker.checkEntry (sPath, nDepth))
          return EContinue.BREAK;

        if (aTracker.isSkipped (sPath))
        {
          // The walker still reads the entry, so the limits apply to it
          LOGGER.debug ("Skipping macOS metadata ZIP entry '" + sPath + "'");
          return EContinue.CONTINUE;
        }

        final String sEntryExt = _getFileExt (sPath);
        if (m_aRegistry != null && m_aRegistry.hasValidatorForExtension (sEntryExt))
        {
          // Validate the entry recursively with the validator for its extension. An invalid entry
          // stops the walk.
          LOGGER.debug ("Recursively validating ZIP entry '" + sPath + "'");
          final String sArchivePrefix = aTracker.getArchivePrefix (sPath);
          final IUploadContainerContext aZipContainer = new ZipContainerContext (aCache,
                                                                                 sArchivePrefix,
                                                                                 sPath.substring (sArchivePrefix.length ()));
          return EContinue.valueOf (m_aRegistry.validateContent ("zip:" + sPath,
                                                                 sEntryExt,
                                                                 aEntryIS,
                                                                 aZipContainer,
                                                                 aErrorList));
        }

        // No specific validator - the walker reads the entry, so that a broken entry is detected
        return EContinue.CONTINUE;
      }
    };

    final ZipWalkResult aResult = ZipWalker.walk (new NonBlockingByteArrayInputStream (aZipBytes),
                                                  aSettings,
                                                  aCallback);
    final String sErrorText = _getErrorText (aResult, aSettings);
    if (sErrorText != null)
      // Prefix with the path of the failing entry, if the walker knows it
      aErrorList.add (SingleError.builderError ()
                                 .errorText (aResult.getEntryPath () == null ? sErrorText
                                                                             : "zip:" +
                                                                               aResult.getEntryPath () +
                                                                               ": " +
                                                                               sErrorText)
                                 .linkedException (aResult.getException ())
                                 .build ());

    // Like phive, paths must be unique, so that every reference to an entry is unambiguous
    final String sConflictPath = aTracker.getConflictPath ();
    if (sConflictPath != null)
    {
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("zip:" +
                                             sConflictPath +
                                             ": The path of the ZIP entry is not unique - it is contained more than once, or it collides with an entry of a nested ZIP archive")
                                 .build ());
      return false;
    }
    return aResult.isSuccess ();
  }
}
