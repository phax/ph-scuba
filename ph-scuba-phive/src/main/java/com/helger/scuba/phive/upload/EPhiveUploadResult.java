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

import com.helger.base.state.IChangeIndicator;
import com.helger.base.state.ISuccessIndicator;

/**
 * The result of the modifying operations of {@link PhiveUploader}. Only {@link #CHANGED} and
 * {@link #UNCHANGED} are successful; all other values are failures, for which the details were
 * logged. Nothing was written to the repository in case of a failure.
 *
 * @author Philip Helger
 * @since 2.0.0
 */
public enum EPhiveUploadResult implements ISuccessIndicator, IChangeIndicator
{
  /** The artefact was written. */
  CHANGED,
  /** The status already had the requested values - nothing was written. */
  UNCHANGED,
  /** The VES the status belongs to does not exist in the repository. */
  VES_NOT_FOUND,
  /**
   * The hash value of the existing status does not match its content or cannot be verified (e.g.
   * the <code>.sha256</code> file is missing), and {@link PhiveUploader#isFailOnStatusHashMismatch()}
   * is enabled. The status may have been tampered with.
   */
  STATUS_HASH_MISMATCH,
  /** The existing status cannot be read. */
  STATUS_UNREADABLE,
  /**
   * The history of an uploaded status does not start with the unchanged history of the existing
   * status. History items may only be added.
   */
  HISTORY_MODIFIED,
  /** The resulting validity start would be after the resulting validity end. */
  INVALID_VALIDITY_DATES,
  /** The object could not be serialised as XML. */
  SERIALIZATION_FAILED,
  /** The content was not accepted by the content check. */
  INVALID_CONTENT,
  /** The artefact already exists in the repository and overwriting is disabled. */
  ALREADY_EXISTS,
  /** Writing to the repository failed. */
  WRITE_FAILED;

  public boolean isSuccess ()
  {
    return this == CHANGED || this == UNCHANGED;
  }

  public boolean isChanged ()
  {
    return this == CHANGED;
  }
}
