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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.scuba.cli.CliRunner.CliResult;

/**
 * Test class for class {@link ValidateCommand}.
 *
 * @author Philip Helger
 */
public final class ValidateCommandTest
{
  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @Test
  public void testValidate ()
  {
    CliResult aResult = CliRunner.run ("validate", "src/test/resources/external/valid.xsd");
    assertEquals (aResult.err (), ScubaCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("is valid"));

    aResult = CliRunner.run ("validate",
                             "src/test/resources/external/valid.xsd",
                             "src/test/resources/external/invalid.xsd");
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err ().contains ("is not valid"));

    aResult = CliRunner.run ("validate", "src/test/resources/external/unknown.txt");
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err ().contains ("no check"));

    assertEquals (ScubaCli.EXIT_USAGE, CliRunner.run ("validate", "does-not-exist.xsd").exitCode ());

    // Repository options without a repository
    assertEquals (ScubaCli.EXIT_USAGE,
                  CliRunner.run ("validate", "--toptoc", "diver-xml", "src/test/resources/external/valid.xsd")
                           .exitCode ());
  }

  @Test
  public void testValidateNoFileExtension () throws Exception
  {
    final File aFile = m_aTempFolder.newFile ("noext");
    Files.writeString (aFile.toPath (), "data", StandardCharsets.UTF_8);

    final CliResult aResult = CliRunner.run ("validate", aFile.getAbsolutePath ());
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("has no file extension"));
  }

  @Test
  public void testValidateZipOptions () throws Exception
  {
    final File aZip = m_aTempFolder.newFile ("test.zip");
    try (final ZipOutputStream aZOS = new ZipOutputStream (Files.newOutputStream (aZip.toPath ())))
    {
      aZOS.putNextEntry (new ZipEntry ("main.xsd"));
      aZOS.write (("<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                   "<xs:include schemaLocation='types.xsd'/>" +
                   "<xs:element name='test' type='AType'/>" +
                   "</xs:schema>").getBytes (StandardCharsets.UTF_8));
      aZOS.closeEntry ();
      aZOS.putNextEntry (new ZipEntry ("types.xsd"));
      aZOS.write (("<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                   "<xs:simpleType name='AType'><xs:restriction base='xs:string'/></xs:simpleType>" +
                   "</xs:schema>").getBytes (StandardCharsets.UTF_8));
      aZOS.closeEntry ();
      aZOS.putNextEntry (new ZipEntry ("__MACOSX/._main.xsd"));
      aZOS.write (new byte [] { 0, 5, 22, 7 });
      aZOS.closeEntry ();
    }

    CliResult aResult = CliRunner.run ("validate", "--compile-xsd", aZip.getAbsolutePath ());
    assertEquals (aResult.err (), ScubaCli.EXIT_OK, aResult.exitCode ());

    aResult = CliRunner.run ("validate", "--zip-max-entries", "2", aZip.getAbsolutePath ());
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("more than 2 entries"));

    aResult = CliRunner.run ("validate", "--zip-max-size", "10", aZip.getAbsolutePath ());
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("exceeds 10 bytes"));

    assertEquals (ScubaCli.EXIT_USAGE,
                  CliRunner.run ("validate", "--zip-max-entries", "0", aZip.getAbsolutePath ()).exitCode ());
    assertEquals (ScubaCli.EXIT_USAGE,
                  CliRunner.run ("validate", "--zip-max-depth", "-1", aZip.getAbsolutePath ()).exitCode ());
  }

  @Test
  public void testValidateCompileXsd ()
  {
    // A single XSD without references compiles
    final CliResult aResult = CliRunner.run ("validate", "--compile-xsd", "src/test/resources/external/valid.xsd");
    assertEquals (aResult.err (), ScubaCli.EXIT_OK, aResult.exitCode ());
  }

  @Test
  public void testValidateMaxContentSize ()
  {
    CliResult aResult = CliRunner.run ("validate", "--max-content-size", "10", "src/test/resources/external/valid.xsd");
    assertEquals (ScubaCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("exceeds the maximum size of 10 bytes"));

    aResult = CliRunner.run ("validate", "--max-content-size", "0", "src/test/resources/external/valid.xsd");
    assertEquals (ScubaCli.EXIT_USAGE, aResult.exitCode ());
  }
}
