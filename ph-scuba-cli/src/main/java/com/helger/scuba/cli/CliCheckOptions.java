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
package com.helger.scuba.cli;

import org.jspecify.annotations.NonNull;

import com.helger.io.zip.ZipWalkerSettings;
import com.helger.scuba.api.ScubaUploaderSettings;
import com.helger.scuba.validator.ZipContentValidator;

import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;

/**
 * The options of the content checks, shared by the commands that check arbitrary files.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
final class CliCheckOptions
{
  /** The maximum number of entries of a ZIP archive. */
  @Option (names = "--zip-max-entries",
           paramLabel = "COUNT",
           description = "The maximum number of entries of a ZIP archive, including the entries of nested archives. Default: " +
                         ZipWalkerSettings.DEFAULT_MAX_ENTRY_COUNT)
  Integer m_aZipMaxEntries;

  /** The maximum total uncompressed size of a ZIP archive in bytes. */
  @Option (names = "--zip-max-size",
           paramLabel = "BYTES",
           description = "The maximum total uncompressed size of a ZIP archive in bytes, including nested archives. Default: " +
                         ZipContentValidator.DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES)
  Long m_aZipMaxSize;

  /** The maximum nesting depth of ZIP archives. */
  @Option (names = "--zip-max-depth",
           paramLabel = "DEPTH",
           description = "The maximum nesting depth of ZIP archives in a ZIP archive (0 = no nested archives). Default: " +
                         ZipWalkerSettings.DEFAULT_MAX_NESTING_DEPTH)
  Integer m_aZipMaxDepth;

  /** <code>true</code> to compile XSDs. */
  @Option (names = "--compile-xsd",
           description = "Also compile XSD files. Includes and imports are only resolved against the other files of the same ZIP archive; any other reference is an error.")
  boolean m_bCompileXsd;

  /** The maximum size of a single checked file or ZIP entry in bytes. */
  @Option (names = "--max-content-size",
           paramLabel = "BYTES",
           description = "The maximum size in bytes of a single file or ZIP archive entry that is checked (e.g. an XSD). ZIP archives as a whole are limited by --zip-max-size. Default: " +
                         ScubaUploaderSettings.DEFAULT_MAX_CONTENT_BYTES)
  Long m_aMaxContentSize;

  /** Constructor. Called by picocli. */
  CliCheckOptions ()
  {}

  /**
   * Apply these options to the provided settings.
   *
   * @param aSpec
   *        The command for usage errors. May not be <code>null</code>.
   * @param aSettings
   *        The settings to modify. May not be <code>null</code>.
   * @return The provided settings. Never <code>null</code>.
   * @throws ParameterException
   *         If a limit is out of range
   */
  @NonNull
  ScubaUploaderSettings applyTo (@NonNull final CommandSpec aSpec, @NonNull final ScubaUploaderSettings aSettings)
  {
    if (m_aZipMaxEntries != null || m_aZipMaxSize != null || m_aZipMaxDepth != null)
    {
      // Start from the defaults of ph-scuba, which differ from the defaults of ZipWalkerSettings
      final ZipWalkerSettings aZWS = ZipContentValidator.getSettings ();
      if (m_aZipMaxEntries != null)
      {
        if (m_aZipMaxEntries.intValue () <= 0)
          throw new ParameterException (aSpec.commandLine (), "The value of --zip-max-entries must be greater than 0");
        aZWS.setMaxEntryCount (m_aZipMaxEntries.intValue ());
      }
      if (m_aZipMaxSize != null)
      {
        if (m_aZipMaxSize.longValue () <= 0)
          throw new ParameterException (aSpec.commandLine (), "The value of --zip-max-size must be greater than 0");
        aZWS.setMaxTotalUncompressedBytes (m_aZipMaxSize.longValue ());
      }
      if (m_aZipMaxDepth != null)
      {
        if (m_aZipMaxDepth.intValue () < 0)
          throw new ParameterException (aSpec.commandLine (), "The value of --zip-max-depth must not be negative");
        aZWS.setMaxNestingDepth (m_aZipMaxDepth.intValue ());
      }
      aSettings.setZipWalkerSettings (aZWS);
    }
    if (m_aMaxContentSize != null)
    {
      if (m_aMaxContentSize.longValue () <= 0)
        throw new ParameterException (aSpec.commandLine (), "The value of --max-content-size must be greater than 0");
      aSettings.setMaxContentBytes (m_aMaxContentSize.longValue ());
    }
    return aSettings.setCompileXsd (m_bCompileXsd);
  }
}
