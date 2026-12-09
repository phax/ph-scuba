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
package com.helger.scuba.phive.validator;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.stream.StringInputStream;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.repo.ERepoDeletable;
import com.helger.diver.repo.ERepoWritable;
import com.helger.diver.repo.impl.RepoStorageInMemory;
import com.helger.diver.repo.toc.IRepoStorageWithToc;
import com.helger.phive.ves.engine.load.VESLoader;
import com.helger.scuba.api.ScubaUploaderSettings;
import com.helger.scuba.api.spi.UploadContentValidatorInitContext;
import com.helger.scuba.validator.UploadContentValidator;

/**
 * Test class for {@link VesStatusContentValidatorSPI}.
 *
 * @author Philip Helger
 */
public final class VesStatusContentValidatorSPITest
{
  @NonNull
  private static VesStatusContentValidatorSPI _createValidator (@NonNull final IRepoStorageWithToc aRepo)
  {
    final VesStatusContentValidatorSPI ret = new VesStatusContentValidatorSPI ();
    ret.init (new UploadContentValidatorInitContext (aRepo, new UploadContentValidator (aRepo), new ScubaUploaderSettings ()));
    return ret;
  }

  @NonNull
  private static VesStatusContentValidatorSPI _createValidator ()
  {
    return _createValidator (RepoStorageInMemory.createDefault ("test", ERepoWritable.WITH_WRITE, ERepoDeletable.WITH_DELETE));
  }

  @Test
  public void testSupportedExtensions () throws Exception
  {
    final VesStatusContentValidatorSPI aValidator = _createValidator ();
    assertNotNull (aValidator.getSupportedFileExtensions ());
    assertTrue (aValidator.getSupportedFileExtensions ().contains (VESLoader.FILE_EXT_STATUS));
  }

  @Test
  public void testInvalidContent () throws Exception
  {
    final VesStatusContentValidatorSPI aValidator = _createValidator ();
    final ErrorList aErrors = new ErrorList ();
    assertFalse (aValidator.isValidContent (VESLoader.FILE_EXT_STATUS,
                                            StringInputStream.utf8 ("not valid xml"), null,
                                            aErrors));
    assertFalse (aErrors.isEmpty ());
  }

  @Test
  public void testInvalidReplacementVersion () throws Exception
  {
    final VesStatusContentValidatorSPI aValidator = _createValidator ();
    for (final String sVersion : new String [] { "latest", "latest-release", "" })
    {
      final String sStatus = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                             "<VesStatus xmlns='urn:com:helger:phive:ves:v1.0'\n" +
                             "           groupId='com.test' artifactId='test' version='1.0' deprecated='true'>\n" +
                             "  <replacement groupId='com.test' artifactId='test' version='" +
                             sVersion +
                             "' />\n" +
                             "</VesStatus>";
      final ErrorList aErrors = new ErrorList ();
      // Must not throw an exception
      assertFalse (sVersion,
                   aValidator.isValidContent (VESLoader.FILE_EXT_STATUS, StringInputStream.utf8 (sStatus), null, aErrors));
      assertFalse (sVersion, aErrors.isEmpty ());
    }
  }

  @Test
  public void testDeprecationReasonWithoutFlag () throws Exception
  {
    // VES Status with deprecation reason but without deprecated=true
    final String sStatus = "<?xml version='1.0' encoding='UTF-8'?>\n" +
                           "<VesStatus xmlns='urn:com:helger:phive:ves:v1.0'\n" +
                           "           groupId='com.test' artifactId='test' version='1.0'\n" +
                           "           deprecationReason='old version'>\n" +
                           "</VesStatus>";
    final VesStatusContentValidatorSPI aValidator = _createValidator ();
    final ErrorList aErrors = new ErrorList ();
    assertFalse (aValidator.isValidContent (VESLoader.FILE_EXT_STATUS, StringInputStream.utf8 (sStatus), null, aErrors));
    assertFalse (aErrors.isEmpty ());
  }
}
