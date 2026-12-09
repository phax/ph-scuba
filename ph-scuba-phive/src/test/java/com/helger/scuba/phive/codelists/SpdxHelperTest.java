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
package com.helger.scuba.phive.codelists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.ICommonsList;

/**
 * Test class for {@link SpdxHelper}.
 *
 * @author Philip Helger
 */
public final class SpdxHelperTest
{
  private static void _testOnlyOneInSet (@NonNull final String s, @NonNull final Set <String> aSet)
  {
    assertNotNull (aSet);
    assertEquals (1, aSet.size ());
    assertTrue (aSet.contains (s));
  }

  @Test
  public void testBasic ()
  {
    assertTrue (SpdxHelper.isSpdxIDValid ("Apache-2.0"));
    assertTrue (SpdxHelper.isSpdxIDValid ("apache-2.0"));
    assertTrue (SpdxHelper.isSpdxIDValid ("APACHE-2.0"));
    assertEquals ("Apache License 2.0", SpdxHelper.getSpdxNameOfID ("Apache-2.0"));
    assertEquals ("Apache License 2.0", SpdxHelper.getSpdxNameOfID ("apache-2.0"));
    assertEquals ("Apache License 2.0", SpdxHelper.getSpdxNameOfID ("APACHE-2.0"));

    assertTrue (SpdxHelper.isSpdxNameValid ("Apache License 2.0"));
    assertTrue (SpdxHelper.isSpdxNameValid ("apache license 2.0"));
    assertTrue (SpdxHelper.isSpdxNameValid ("APACHE LICENSE 2.0"));
    _testOnlyOneInSet ("Apache-2.0", SpdxHelper.getAllSpdxIDsOfName ("Apache License 2.0"));
    _testOnlyOneInSet ("Apache-2.0", SpdxHelper.getAllSpdxIDsOfName ("apache license 2.0"));
    _testOnlyOneInSet ("Apache-2.0", SpdxHelper.getAllSpdxIDsOfName ("APACHE LICENSE 2.0"));

    // A copy is returned
    SpdxHelper.getAllSpdxIDsOfName ("Apache License 2.0").add ("MIT");
    _testOnlyOneInSet ("Apache-2.0", SpdxHelper.getAllSpdxIDsOfName ("Apache License 2.0"));
  }

  @Test
  public void testGetAllSpdxEntries ()
  {
    final ICommonsList <SpdxEntry> aAll = SpdxHelper.getAllSpdxEntries ();
    assertFalse (aAll.isEmpty ());
    assertTrue (aAll.contains (new SpdxEntry ("Apache-2.0", "Apache License 2.0")));
    for (final SpdxEntry aEntry : aAll)
    {
      assertTrue (SpdxHelper.isSpdxIDValid (aEntry.getID ()));
      assertEquals (aEntry.getName (), SpdxHelper.getSpdxNameOfID (aEntry.getID ()));
    }

    // Sorted by ID
    for (int i = 1; i < aAll.size (); ++i)
      assertTrue (aAll.get (i - 1).getID ().compareToIgnoreCase (aAll.get (i).getID ()) < 0);

    // A copy is returned
    final int nSize = aAll.size ();
    aAll.clear ();
    assertEquals (nSize, SpdxHelper.getAllSpdxEntries ().size ());
  }
}
