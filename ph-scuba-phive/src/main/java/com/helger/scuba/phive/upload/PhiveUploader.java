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
package com.helger.scuba.phive.upload;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.equals.EqualsHelper;
import com.helger.base.string.StringHelper;
import com.helger.base.system.ENewLineMode;
import com.helger.base.wrapper.Wrapper;
import com.helger.datetime.helper.PDTFactory;
import com.helger.datetime.xml.XMLOffsetDateTime;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.diver.api.version.DVRVersion;
import com.helger.diver.repo.ERepoHashState;
import com.helger.diver.repo.IRepoStorageReadItem;
import com.helger.diver.repo.RepoStorageContentByteArray;
import com.helger.diver.repo.RepoStorageKey;
import com.helger.diver.repo.RepoStorageKeyOfArtefact;
import com.helger.jaxb.GenericJAXBMarshaller;
import com.helger.phive.ves.engine.load.IVESRequirementResolver;
import com.helger.phive.ves.engine.load.VESLoader;
import com.helger.phive.ves.model.v1.VES1Marshaller;
import com.helger.phive.ves.model.v1.VESStatus1Marshaller;
import com.helger.phive.ves.v10.VesStatusHistoryItemType;
import com.helger.phive.ves.v10.VesStatusHistoryType;
import com.helger.phive.ves.v10.VesStatusReplacementType;
import com.helger.phive.ves.v10.VesStatusType;
import com.helger.phive.ves.v10.VesType;
import com.helger.scuba.api.repo.RepoKeyAlreadyInUseException;
import com.helger.scuba.api.repo.ScubaException;
import com.helger.scuba.phive.validator.VesContentValidatorSPI;
import com.helger.scuba.upload.ScubaUploader;

/**
 * Phive-specific upload convenience methods for VES and VESStatus artifacts. Wraps a
 * {@link ScubaUploader} and adds domain-specific upload logic ported from {@code CentralUploader}.
 *
 * @author Philip Helger
 */
public class PhiveUploader
{
  /** The default author name used in VES status history items. */
  public static final String AUTHOR_SYSTEM = "ph-scuba-phive";
  /**
   * Default: refuse to modify an existing VES status whose hash value does not match or cannot be
   * verified. Was <code>false</code> before 2.0.0.
   *
   * @since 1.2.0
   */
  public static final boolean DEFAULT_FAIL_ON_STATUS_HASH_MISMATCH = true;

  private static final Logger LOGGER = LoggerFactory.getLogger (PhiveUploader.class);
  private final ScubaUploader m_aUploader;
  private String m_sAuthor = AUTHOR_SYSTEM;
  private boolean m_bFailOnStatusHashMismatch = DEFAULT_FAIL_ON_STATUS_HASH_MISMATCH;

  /**
   * Constructor wrapping a {@link ScubaUploader} for phive-specific upload operations.
   *
   * @param aUploader
   *        The scuba uploader to delegate to. May not be <code>null</code>.
   */
  public PhiveUploader (@NonNull final ScubaUploader aUploader)
  {
    ValueEnforcer.notNull (aUploader, "Uploader");
    m_aUploader = aUploader;
  }

  /**
   * Get the underlying scuba uploader.
   *
   * @return The scuba uploader. Never <code>null</code>.
   */
  @NonNull
  public ScubaUploader getUploader ()
  {
    return m_aUploader;
  }

  /**
   * @return The author name used in the VES status history items created by this uploader. Never
   *         <code>null</code>. Defaults to {@link #AUTHOR_SYSTEM}.
   * @since 1.2.0
   */
  @NonNull
  @Nonempty
  public final String getAuthor ()
  {
    return m_sAuthor;
  }

  /**
   * Set the author name used in the VES status history items created by this uploader, so that the
   * history shows who made a change.
   *
   * @param sAuthor
   *        The author name. May neither be <code>null</code> nor empty.
   * @return this for chaining
   * @since 1.2.0
   */
  @NonNull
  public final PhiveUploader setAuthor (@NonNull @Nonempty final String sAuthor)
  {
    ValueEnforcer.notEmpty (sAuthor, "Author");
    m_sAuthor = sAuthor;
    return this;
  }

  /**
   * @return {@code true} if modifying an existing VES status is refused when its hash value does
   *         not match its content, {@code false} if only a warning is logged. Default is
   *         {@value #DEFAULT_FAIL_ON_STATUS_HASH_MISMATCH}.
   * @since 1.2.0
   */
  public final boolean isFailOnStatusHashMismatch ()
  {
    return m_bFailOnStatusHashMismatch;
  }

  /**
   * Set whether modifying an existing VES status is refused when its hash value does not match its
   * content. Without this, a tampered status would be modified and stored with a new, matching hash
   * value.
   *
   * @param bFail
   *        {@code true} to refuse, {@code false} to only log a warning.
   * @return this for chaining
   * @since 1.2.0
   */
  @NonNull
  public final PhiveUploader setFailOnStatusHashMismatch (final boolean bFail)
  {
    m_bFailOnStatusHashMismatch = bFail;
    return this;
  }

  /**
   * Set the resolver for requirements of an uploaded VES that are not contained in the repository.
   * It is set on the {@link VesContentValidatorSPI} of the content validator of the underlying
   * {@link ScubaUploader}, so it applies to all uploads of that uploader.
   *
   * @param aRequirementResolver
   *        The resolver to use. May be <code>null</code> to only resolve requirements from the
   *        repository, which is the default.
   * @return this for chaining
   * @throws IllegalStateException
   *         If no {@link VesContentValidatorSPI} was loaded.
   * @see VesContentValidatorSPI#setRequirementResolver(IVESRequirementResolver)
   * @since 1.2.0
   */
  @NonNull
  public final PhiveUploader setRequirementResolver (@Nullable final IVESRequirementResolver aRequirementResolver)
  {
    final VesContentValidatorSPI aValidator = m_aUploader.getContentValidator ()
                                                         .getValidatorOfClass (VesContentValidatorSPI.class);
    if (aValidator == null)
      throw new IllegalStateException ("No VES content validator was loaded");
    aValidator.setRequirementResolver (aRequirementResolver);
    return this;
  }

  @NonNull
  private static <T extends GenericJAXBMarshaller <JAXBTYPE>, JAXBTYPE> T _getUnifiedMarshaller (@NonNull final T aMarshaller)
  {
    // Using the UNIX new line mode is crucial - it impacts the SHA-256 creation
    aMarshaller.withXMLWriterSettings (x -> x.setNewLineMode (ENewLineMode.UNIX)).setFormattedOutput (true);
    // Avoid logging all details
    aMarshaller.writeExceptionCallbacks ().removeAll ();
    return aMarshaller;
  }

  /**
   * Upload the serialised content with the {@link ScubaUploader}.
   *
   * @param aCoordinate
   *        The coordinate to upload to. May not be <code>null</code>.
   * @param aBytes
   *        The serialised content. May not be <code>null</code>.
   * @param sFileExt
   *        The file extension. May neither be <code>null</code> nor empty.
   * @return {@link EPhiveUploadResult#CHANGED}, {@link EPhiveUploadResult#INVALID_CONTENT} or
   *         {@link EPhiveUploadResult#ALREADY_EXISTS}. Never <code>null</code>.
   * @throws IOException
   *         On IO error, including a failed write
   */
  @NonNull
  private EPhiveUploadResult _upload (@NonNull final DVRCoordinate aCoordinate,
                                      final byte @NonNull [] aBytes,
                                      @NonNull @Nonempty final String sFileExt) throws IOException
  {
    try
    {
      m_aUploader.uploadResource (aCoordinate, RepoStorageContentByteArray.of (aBytes), sFileExt);
      return EPhiveUploadResult.CHANGED;
    }
    catch (final RepoKeyAlreadyInUseException ex)
    {
      // Already logged by the ScubaUploader
      return EPhiveUploadResult.ALREADY_EXISTS;
    }
    catch (final ScubaException ex)
    {
      // Already logged by the ScubaUploader
      return EPhiveUploadResult.INVALID_CONTENT;
    }
  }

  /**
   * Upload a VES definition to the repository. The DVR coordinate is extracted from the VES object.
   *
   * @param aVes
   *        The VES to upload. May not be <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} if it was uploaded, otherwise the reason why not
   *         ({@link EPhiveUploadResult#SERIALIZATION_FAILED},
   *         {@link EPhiveUploadResult#INVALID_CONTENT} or
   *         {@link EPhiveUploadResult#ALREADY_EXISTS}). Never <code>null</code>.
   * @throws IOException
   *         On IO error, including a failed write
   */
  @NonNull
  public EPhiveUploadResult addVES (@NonNull final VesType aVes) throws IOException
  {
    ValueEnforcer.notNull (aVes, "VES");

    // Serialize VES
    final ErrorList aXMLErrorList = new ErrorList ();
    final byte [] aVesBytes = _getUnifiedMarshaller (new VES1Marshaller ()).setCollectErrors (aXMLErrorList)
                                                                           .getAsBytes (aVes);
    if (aVesBytes == null)
    {
      LOGGER.error ("Failed to serialize VES as XML:");
      aXMLErrorList.forEach (x -> LOGGER.error ("  " + x.getAsStringLocaleIndepdent ()));
      return EPhiveUploadResult.SERIALIZATION_FAILED;
    }

    // Take VESID from the inside
    return _upload (new DVRCoordinate (aVes.getGroupId (),
                                       aVes.getArtifactId (),
                                       DVRVersion.parseOrNull (aVes.getVersion ())),
                    aVesBytes,
                    VESLoader.FILE_EXT_VES);
  }

  /**
   * Read the existing VES status from the repository.
   *
   * @param aStatusKey
   *        The repository key of the status. May not be <code>null</code>.
   * @param aStatusHolder
   *        Receives the existing status, or <code>null</code> if no status exists. May not be
   *        <code>null</code>.
   * @return <code>null</code> on success (including the case that no status exists),
   *         {@link EPhiveUploadResult#STATUS_HASH_MISMATCH} if its hash value was not verified as
   *         matching and {@link #isFailOnStatusHashMismatch()} is enabled, or
   *         {@link EPhiveUploadResult#STATUS_UNREADABLE} if the existing status cannot be read.
   */
  @Nullable
  private EPhiveUploadResult _readExistingStatus (@NonNull final RepoStorageKey aStatusKey,
                                                  @NonNull final Wrapper <VesStatusType> aStatusHolder)
  {
    aStatusHolder.set (null);
    final IRepoStorageReadItem aOldReadStatus = m_aUploader.getRepoStorage ().read (aStatusKey);
    if (aOldReadStatus == null)
      return null;

    final ERepoHashState eHashState = aOldReadStatus.getHashState ();
    if (eHashState == ERepoHashState.VERIFIED_NON_MATCHING)
    {
      final String sMsg = "The hash value of the existing status '" +
                          aStatusKey.getPath () +
                          "' does not match its content - it may have been tampered with";
      if (m_bFailOnStatusHashMismatch)
      {
        LOGGER.error (sMsg);
        return EPhiveUploadResult.STATUS_HASH_MISMATCH;
      }
      LOGGER.warn (sMsg);
    }
    else
      if (eHashState != ERepoHashState.VERIFIED_MATCHING && m_bFailOnStatusHashMismatch)
      {
        // E.g. the hash file is missing
        final String sMsg = "The hash value of the existing status '" +
                            aStatusKey.getPath () +
                            "' could not be verified (" +
                            eHashState.getDisplayName () +
                            ") - it may have been tampered with";
        LOGGER.error (sMsg);
        return EPhiveUploadResult.STATUS_HASH_MISMATCH;
      }

    final VesStatusType aStatus = new VESStatus1Marshaller ().read (aOldReadStatus.getContent ()
                                                                                  .getBufferedInputStream ());
    if (aStatus == null)
    {
      LOGGER.error ("The existing status '" + aStatusKey.getPath () + "' could not be read");
      return EPhiveUploadResult.STATUS_UNREADABLE;
    }
    aStatusHolder.set (aStatus);
    return null;
  }

  /**
   * Make sure the VES of the provided VESID exists, so that no status is written for a VES that is
   * not in the repository. Writing the status would otherwise add the version to the table of
   * contents.
   *
   * @param aVESID
   *        The VESID to check. May not be <code>null</code>.
   * @return <code>true</code> if the VES exists, <code>false</code> if not (already logged).
   */
  private boolean _isVESExisting (@NonNull final DVRCoordinate aVESID)
  {
    if (!m_aUploader.getRepoStorage ().exists (RepoStorageKeyOfArtefact.of (aVESID, VESLoader.FILE_EXT_VES)))
    {
      LOGGER.error ("The VESID '" + aVESID.getAsSingleID () + "' does not exist in the repository");
      return false;
    }
    return true;
  }

  /**
   * Serialize the modified VES status, check it with the content validator registered for
   * {@link VESLoader#FILE_EXT_STATUS} and write it to the repository.
   *
   * @param aVESID
   *        The VESID the status belongs to. May not be <code>null</code>.
   * @param aStatusKey
   *        The repository key of the status. May not be <code>null</code>.
   * @param aStatus
   *        The status to write. May not be <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} on success, otherwise
   *         {@link EPhiveUploadResult#SERIALIZATION_FAILED},
   *         {@link EPhiveUploadResult#INVALID_CONTENT} or {@link EPhiveUploadResult#WRITE_FAILED}.
   *         Never <code>null</code>.
   * @throws IOException
   *         On IO error when checking the content
   */
  @NonNull
  private EPhiveUploadResult _writeStatus (@NonNull final DVRCoordinate aVESID,
                                           @NonNull final RepoStorageKey aStatusKey,
                                           @NonNull final VesStatusType aStatus) throws IOException
  {
    // Serialize VES Status
    final ErrorList aXMLErrorList = new ErrorList ();
    final byte [] aStatusBytes = _getUnifiedMarshaller (new VESStatus1Marshaller ()).setCollectErrors (aXMLErrorList)
                                                                                    .getAsBytes (aStatus);
    if (aStatusBytes == null)
    {
      LOGGER.error ("Failed to serialize the status of VESID '" + aVESID.getAsSingleID () + "' as XML:");
      aXMLErrorList.forEach (x -> LOGGER.error ("  " + x.getAsStringLocaleIndepdent ()));
      return EPhiveUploadResult.SERIALIZATION_FAILED;
    }

    // Check the content like an upload does
    final RepoStorageContentByteArray aContent = RepoStorageContentByteArray.of (aStatusBytes);
    final ErrorList aErrorList = new ErrorList ();
    final boolean bValid;
    try (final InputStream aIS = aContent.getBufferedInputStream ())
    {
      bValid = m_aUploader.getContentValidator ()
                          .validateContent (aVESID.getAsSingleID (), VESLoader.FILE_EXT_STATUS, aIS, null, aErrorList);
    }
    if (!bValid)
    {
      for (final var aError : aErrorList.getAllErrors ())
        LOGGER.error (aError.getAsStringLocaleIndepdent ());
      LOGGER.error ("The updated status of VESID '" + aVESID.getAsSingleID () + "' is not valid");
      return EPhiveUploadResult.INVALID_CONTENT;
    }

    // Upload updated version. Written directly to the repository and not via the ScubaUploader, as
    // replacing the existing status is intended here, independent of the overwrite setting.
    if (m_aUploader.getRepoStorage ().write (aStatusKey, aContent).isFailure ())
    {
      LOGGER.error ("Failed to upload updated status of VESID '" + aVESID.getAsSingleID () + "' to the repository");
      return EPhiveUploadResult.WRITE_FAILED;
    }
    return EPhiveUploadResult.CHANGED;
  }

  /**
   * Check if the provided VES status may be uploaded with {@link #addVESStatus(VesStatusType)},
   * without writing anything. The VES of the status must exist in the repository. If a status
   * exists already, it is only replaced if overwriting is enabled in the settings of the
   * {@link ScubaUploader}. Then the existing status must pass the hash check (see
   * {@link #isFailOnStatusHashMismatch()}), and its history must be contained unchanged at the
   * start of the history of the new status, so that the history can only grow.
   *
   * @param aVESStatus
   *        The VES status to check. May not be <code>null</code>.
   * @return <code>null</code> if the status may be uploaded, otherwise the reason why not (e.g.
   *         {@link EPhiveUploadResult#VES_NOT_FOUND}, {@link EPhiveUploadResult#ALREADY_EXISTS},
   *         {@link EPhiveUploadResult#STATUS_HASH_MISMATCH} or
   *         {@link EPhiveUploadResult#HISTORY_MODIFIED}).
   * @since 2.0.0
   */
  @Nullable
  public EPhiveUploadResult checkVESStatusUpload (@NonNull final VesStatusType aVESStatus)
  {
    ValueEnforcer.notNull (aVESStatus, "VESStatus");

    final DVRVersion aVersion = DVRVersion.parseOrNull (aVESStatus.getVersion ());
    if (StringHelper.isEmpty (aVESStatus.getGroupId ()) ||
        StringHelper.isEmpty (aVESStatus.getArtifactId ()) ||
        aVersion == null ||
        !aVersion.isStaticVersion ())
    {
      LOGGER.error ("The status has no valid coordinate with a static version");
      return EPhiveUploadResult.INVALID_CONTENT;
    }
    final DVRCoordinate aVESID = new DVRCoordinate (aVESStatus.getGroupId (), aVESStatus.getArtifactId (), aVersion);
    if (!_isVESExisting (aVESID))
      return EPhiveUploadResult.VES_NOT_FOUND;

    final RepoStorageKey aStatusKey = RepoStorageKeyOfArtefact.of (aVESID, VESLoader.FILE_EXT_STATUS);
    if (!m_aUploader.getRepoStorage ().exists (aStatusKey))
      return null;

    if (!m_aUploader.getSettings ().isAllowOverwriteExisting ())
    {
      LOGGER.error ("The status of VESID '" + aVESID.getAsSingleID () + "' already exists and overwrite is disabled");
      return EPhiveUploadResult.ALREADY_EXISTS;
    }

    final Wrapper <VesStatusType> aStatusHolder = new Wrapper <> ();
    final EPhiveUploadResult eReadError = _readExistingStatus (aStatusKey, aStatusHolder);
    if (eReadError != null)
      return eReadError;
    final VesStatusType aExisting = aStatusHolder.get ();
    if (aExisting == null)
    {
      // Deleted in the meantime
      return null;
    }

    // The history may only grow
    final List <VesStatusHistoryItemType> aOldItems = aExisting.getHistory () == null ? List.of ()
                                                                                       : aExisting.getHistory ()
                                                                                                  .getHistoryItem ();
    final List <VesStatusHistoryItemType> aNewItems = aVESStatus.getHistory () == null ? List.of ()
                                                                                       : aVESStatus.getHistory ()
                                                                                                   .getHistoryItem ();
    if (aNewItems.size () < aOldItems.size () || !aNewItems.subList (0, aOldItems.size ()).equals (aOldItems))
    {
      LOGGER.error ("The history of the new status of VESID '" +
                    aVESID.getAsSingleID () +
                    "' does not start with the " +
                    aOldItems.size () +
                    " unchanged item(s) of the history of the existing status - history items may only be added");
      return EPhiveUploadResult.HISTORY_MODIFIED;
    }
    return null;
  }

  /**
   * Upload a VES status definition to the repository. The DVR coordinate is extracted from the
   * status object. The status is checked with {@link #checkVESStatusUpload(VesStatusType)} before:
   * the VES must exist, and an existing status is only replaced if overwriting is enabled and the
   * history only grows.
   *
   * @param aVESStatus
   *        The VES status to upload. May not be <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} if it was uploaded, otherwise the reason why not
   *         (e.g. {@link EPhiveUploadResult#SERIALIZATION_FAILED},
   *         {@link EPhiveUploadResult#VES_NOT_FOUND}, {@link EPhiveUploadResult#HISTORY_MODIFIED},
   *         {@link EPhiveUploadResult#INVALID_CONTENT} or
   *         {@link EPhiveUploadResult#ALREADY_EXISTS}). Never <code>null</code>.
   * @throws IOException
   *         On IO error, including a failed write
   */
  @NonNull
  public EPhiveUploadResult addVESStatus (@NonNull final VesStatusType aVESStatus) throws IOException
  {
    ValueEnforcer.notNull (aVESStatus, "VESStatus");

    // Serialize VES Status
    final VESStatus1Marshaller aMarshaller = _getUnifiedMarshaller (new VESStatus1Marshaller ());
    final ErrorList aXMLErrorList = new ErrorList ();
    final byte [] aStatusBytes = aMarshaller.setCollectErrors (aXMLErrorList).getAsBytes (aVESStatus);
    if (aStatusBytes == null)
    {
      LOGGER.error ("Failed to serialize uploaded status as XML:");
      aXMLErrorList.forEach (x -> LOGGER.error ("  " + x.getAsStringLocaleIndepdent ()));
      return EPhiveUploadResult.SERIALIZATION_FAILED;
    }

    final EPhiveUploadResult eCheckResult = checkVESStatusUpload (aVESStatus);
    if (eCheckResult != null)
      return eCheckResult;

    return _upload (new DVRCoordinate (aVESStatus.getGroupId (),
                                       aVESStatus.getArtifactId (),
                                       DVRVersion.parseOrNull (aVESStatus.getVersion ())),
                    aStatusBytes,
                    VESLoader.FILE_EXT_STATUS);
  }

  /**
   * Mark a VES as deprecated. Reads the existing status (or creates a new one), sets the deprecated
   * flag and optionally a deprecation reason and replacement VESID, then writes it back. The
   * modified status is checked like an uploaded status before it is written, so a replacement VESID
   * must exist in the repository. The VES itself must exist in the repository as well.
   *
   * @param aVESID
   *        The VESID to deprecate. Must be a static version. May not be <code>null</code>.
   * @param sDeprecationReason
   *        Optional deprecation reason. May be <code>null</code>.
   * @param aReplacementVESID
   *        Optional replacement VESID. May be <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} if the deprecation was applied,
   *         {@link EPhiveUploadResult#UNCHANGED} if already deprecated, otherwise the reason of the
   *         failure (e.g. {@link EPhiveUploadResult#VES_NOT_FOUND} or
   *         {@link EPhiveUploadResult#STATUS_HASH_MISMATCH}). Never <code>null</code>.
   * @throws IOException
   *         On IO error
   */
  @NonNull
  public EPhiveUploadResult setVESDeprecated (@NonNull final DVRCoordinate aVESID,
                                              @Nullable final String sDeprecationReason,
                                              @Nullable final DVRCoordinate aReplacementVESID) throws IOException
  {
    ValueEnforcer.notNull (aVESID, "VESID");
    ValueEnforcer.isTrue (aVESID.getVersionObj ().isStaticVersion (), "Cannot set a pseudo version as deprecated");
    if (!_isVESExisting (aVESID))
      return EPhiveUploadResult.VES_NOT_FOUND;

    final RepoStorageKey aStatusKey = RepoStorageKeyOfArtefact.of (aVESID, VESLoader.FILE_EXT_STATUS);
    final Wrapper <VesStatusType> aStatusHolder = new Wrapper <> ();
    final EPhiveUploadResult eReadError = _readExistingStatus (aStatusKey, aStatusHolder);
    if (eReadError != null)
      return eReadError;
    VesStatusType aStatus = aStatusHolder.get ();
    if (aStatus != null)
    {
      if (aStatus.isDeprecated () != null && aStatus.isDeprecated ().booleanValue ())
      {
        LOGGER.warn ("VESID '" + aVESID.getAsSingleID () + "' is already deprecated");
        return EPhiveUploadResult.UNCHANGED;
      }
    }
    else
    {
      // No status yet - create a new one
      aStatus = new VesStatusType ();
      aStatus.setGroupId (aVESID.getGroupID ());
      aStatus.setArtifactId (aVESID.getArtifactID ());
      aStatus.setVersion (aVESID.getVersionString ());
      aStatus.setHistory (new VesStatusHistoryType ());
    }

    // Same timestamp for the status and the history item
    final XMLOffsetDateTime aNow = PDTFactory.getCurrentXMLOffsetDateTimeUTC ();
    aStatus.setStatusLastModified (aNow);

    aStatus.setDeprecated (Boolean.TRUE);
    if (StringHelper.isNotEmpty (sDeprecationReason))
      aStatus.setDeprecationReason (sDeprecationReason);

    if (aReplacementVESID != null)
    {
      final VesStatusReplacementType aReplacement = new VesStatusReplacementType ();
      aReplacement.setGroupId (aReplacementVESID.getGroupID ());
      aReplacement.setArtifactId (aReplacementVESID.getArtifactID ());
      aReplacement.setVersion (aReplacementVESID.getVersionString ());
      aStatus.setReplacement (aReplacement);
    }

    // Add history item
    final VesStatusHistoryItemType aHistoryItem = new VesStatusHistoryItemType ();
    aHistoryItem.setChangeDateTime (aNow);
    aHistoryItem.setAuthor (m_sAuthor);
    aHistoryItem.setValue ("Marked as deprecated");
    aStatus.getHistory ().addHistoryItem (aHistoryItem);

    return _writeStatus (aVESID, aStatusKey, aStatus);
  }

  /**
   * Mark a VES as deprecated without specifying a replacement.
   *
   * @param aVESID
   *        The VESID to deprecate. Must be a static version. May not be <code>null</code>.
   * @param sDeprecationReason
   *        Optional deprecation reason. May be <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} if the deprecation was applied,
   *         {@link EPhiveUploadResult#UNCHANGED} if already deprecated, otherwise the reason of the
   *         failure. Never <code>null</code>.
   * @throws IOException
   *         On IO error
   */
  @NonNull
  public EPhiveUploadResult setVESDeprecated (@NonNull final DVRCoordinate aVESID,
                                              @Nullable final String sDeprecationReason) throws IOException
  {
    return setVESDeprecated (aVESID, sDeprecationReason, (DVRCoordinate) null);
  }

  /**
   * Revert the deprecation of a VES. Reads the existing status, clears the deprecated flag, the
   * deprecation reason and the replacement VESID, then writes it back. The modified status is
   * checked like an uploaded status before it is written. The VES must exist in the repository.
   *
   * @param aVESID
   *        The VESID whose deprecation is reverted. Must be a static version. May not be
   *        <code>null</code>.
   * @return {@link EPhiveUploadResult#CHANGED} if the deprecation was reverted,
   *         {@link EPhiveUploadResult#UNCHANGED} if the VES is not deprecated (including the case
   *         that no status exists), otherwise the reason of the failure (e.g.
   *         {@link EPhiveUploadResult#VES_NOT_FOUND} or
   *         {@link EPhiveUploadResult#STATUS_HASH_MISMATCH}). Never <code>null</code>.
   * @throws IOException
   *         On IO error
   * @since 1.2.0
   */
  @NonNull
  public EPhiveUploadResult setVESNotDeprecated (@NonNull final DVRCoordinate aVESID) throws IOException
  {
    ValueEnforcer.notNull (aVESID, "VESID");
    ValueEnforcer.isTrue (aVESID.getVersionObj ().isStaticVersion (),
                          "Cannot revert the deprecation of a pseudo version");
    if (!_isVESExisting (aVESID))
      return EPhiveUploadResult.VES_NOT_FOUND;

    final RepoStorageKey aStatusKey = RepoStorageKeyOfArtefact.of (aVESID, VESLoader.FILE_EXT_STATUS);
    final Wrapper <VesStatusType> aStatusHolder = new Wrapper <> ();
    final EPhiveUploadResult eReadError = _readExistingStatus (aStatusKey, aStatusHolder);
    if (eReadError != null)
      return eReadError;
    final VesStatusType aStatus = aStatusHolder.get ();
    if (aStatus == null || aStatus.isDeprecated () == null || !aStatus.isDeprecated ().booleanValue ())
    {
      LOGGER.warn ("VESID '" + aVESID.getAsSingleID () + "' is not deprecated");
      return EPhiveUploadResult.UNCHANGED;
    }

    // Same timestamp for the status and the history item
    final XMLOffsetDateTime aNow = PDTFactory.getCurrentXMLOffsetDateTimeUTC ();
    aStatus.setStatusLastModified (aNow);

    // A deprecation reason is only allowed for a deprecated VES, and a replacement makes no sense
    // without a deprecation
    aStatus.setDeprecated (Boolean.FALSE);
    aStatus.setDeprecationReason (null);
    aStatus.setReplacement (null);

    // Add history item
    final VesStatusHistoryItemType aHistoryItem = new VesStatusHistoryItemType ();
    aHistoryItem.setChangeDateTime (aNow);
    aHistoryItem.setAuthor (m_sAuthor);
    aHistoryItem.setValue ("Deprecation reverted");
    aStatus.getHistory ().addHistoryItem (aHistoryItem);

    return _writeStatus (aVESID, aStatusKey, aStatus);
  }

  @Nullable
  private static OffsetDateTime _toODT (@Nullable final XMLOffsetDateTime aODT)
  {
    return aODT == null ? null : aODT.toOffsetDateTime ();
  }

  /**
   * Set the validity dates of a VES. Reads the existing status (or creates a new one), updates the
   * validFrom/validTo dates, then writes it back. The modified status is checked like an uploaded
   * status before it is written. The VES must exist in the repository. If only one date is
   * provided, the other one is taken from the existing status and the resulting validFrom must not
   * be after the resulting validTo.
   *
   * @param aVESID
   *        The VESID to update. Must be a static version. May not be <code>null</code>.
   * @param aValidFrom
   *        The validity start date. May be <code>null</code> but at least one of validFrom/validTo
   *        must be set.
   * @param aValidTo
   *        The validity end date. May be <code>null</code> but at least one of validFrom/validTo
   *        must be set.
   * @return {@link EPhiveUploadResult#CHANGED} if the dates were updated,
   *         {@link EPhiveUploadResult#UNCHANGED} if unchanged,
   *         {@link EPhiveUploadResult#INVALID_VALIDITY_DATES} if the resulting validFrom would be
   *         after the resulting validTo, otherwise the reason of the failure (e.g.
   *         {@link EPhiveUploadResult#VES_NOT_FOUND} or
   *         {@link EPhiveUploadResult#STATUS_HASH_MISMATCH}). Never <code>null</code>.
   * @throws IOException
   *         On IO error
   */
  @NonNull
  public EPhiveUploadResult setVESValidityDate (@NonNull final DVRCoordinate aVESID,
                                                @Nullable final OffsetDateTime aValidFrom,
                                                @Nullable final OffsetDateTime aValidTo) throws IOException
  {
    ValueEnforcer.notNull (aVESID, "VESID");
    ValueEnforcer.isTrue (aVESID.getVersionObj ().isStaticVersion (),
                          "Cannot set the validity dates of a pseudo version");
    ValueEnforcer.isTrue (aValidFrom != null || aValidTo != null, "ValidFrom or ValidTo must be set");
    if (aValidFrom != null && aValidTo != null)
      ValueEnforcer.isTrue (aValidFrom.compareTo (aValidTo) <= 0, "ValidFrom must not be after ValidTo");
    if (!_isVESExisting (aVESID))
      return EPhiveUploadResult.VES_NOT_FOUND;

    final RepoStorageKey aStatusKey = RepoStorageKeyOfArtefact.of (aVESID, VESLoader.FILE_EXT_STATUS);
    final Wrapper <VesStatusType> aStatusHolder = new Wrapper <> ();
    final EPhiveUploadResult eReadError = _readExistingStatus (aStatusKey, aStatusHolder);
    if (eReadError != null)
      return eReadError;
    VesStatusType aStatus = aStatusHolder.get ();
    if (aStatus != null)
    {
      final boolean bSameValidFrom = EqualsHelper.equals (aValidFrom, _toODT (aStatus.getValidFrom ()));
      final boolean bSameValidTo = EqualsHelper.equals (aValidTo, _toODT (aStatus.getValidTo ()));
      if (bSameValidFrom && bSameValidTo)
      {
        LOGGER.warn ("VESID '" + aVESID.getAsSingleID () + "' already has the provided validity dates");
        return EPhiveUploadResult.UNCHANGED;
      }

      // Check the combination with the existing date
      final OffsetDateTime aRealValidFrom = aValidFrom != null ? aValidFrom : _toODT (aStatus.getValidFrom ());
      final OffsetDateTime aRealValidTo = aValidTo != null ? aValidTo : _toODT (aStatus.getValidTo ());
      if (aRealValidFrom != null && aRealValidTo != null && aRealValidFrom.compareTo (aRealValidTo) > 0)
      {
        LOGGER.error ("The resulting ValidFrom " +
                      aRealValidFrom +
                      " of VESID '" +
                      aVESID.getAsSingleID () +
                      "' must not be after the resulting ValidTo " +
                      aRealValidTo);
        return EPhiveUploadResult.INVALID_VALIDITY_DATES;
      }
    }
    else
    {
      // No status yet - create a new one
      aStatus = new VesStatusType ();
      aStatus.setGroupId (aVESID.getGroupID ());
      aStatus.setArtifactId (aVESID.getArtifactID ());
      aStatus.setVersion (aVESID.getVersionString ());
      aStatus.setHistory (new VesStatusHistoryType ());
    }

    // Same timestamp for the status and the history item
    final XMLOffsetDateTime aNow = PDTFactory.getCurrentXMLOffsetDateTimeUTC ();
    aStatus.setStatusLastModified (aNow);

    // Only the provided dates are changed, the other one is kept
    if (aValidFrom != null)
      aStatus.setValidFrom (XMLOffsetDateTime.from (aValidFrom));
    if (aValidTo != null)
      aStatus.setValidTo (XMLOffsetDateTime.from (aValidTo));

    // Add history item
    final VesStatusHistoryItemType aHistoryItem = new VesStatusHistoryItemType ();
    aHistoryItem.setChangeDateTime (aNow);
    aHistoryItem.setAuthor (m_sAuthor);
    aHistoryItem.setValue ("Updated validity dates");
    aStatus.getHistory ().addHistoryItem (aHistoryItem);

    return _writeStatus (aVESID, aStatusKey, aStatus);
  }
}
