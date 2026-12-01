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

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.hashcode.HashCodeGenerator;
import com.helger.base.id.IHasID;
import com.helger.base.name.IHasName;
import com.helger.base.tostring.ToStringGenerator;

/**
 * A single license of the SPDX license list, as provided by {@link SPDXHelper#getAllSpdxEntries()}.
 *
 * @author Philip Helger
 * @since 1.2.1
 */
@Immutable
public final class SpdxEntry implements IHasID <String>, IHasName
{
  private final String m_sID;
  private final String m_sName;

  /**
   * Constructor.
   *
   * @param sID
   *        The SPDX ID in its original spelling. May neither be <code>null</code> nor empty.
   * @param sName
   *        The license name. May neither be <code>null</code> nor empty.
   */
  public SpdxEntry (@NonNull @Nonempty final String sID, @NonNull @Nonempty final String sName)
  {
    ValueEnforcer.notEmpty (sID, "ID");
    ValueEnforcer.notEmpty (sName, "Name");
    m_sID = sID;
    m_sName = sName;
  }

  /**
   * @return The SPDX ID in its original spelling, e.g. <code>Apache-2.0</code>. Never
   *         <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * @return The license name, e.g. <code>Apache License 2.0</code>. Never <code>null</code> nor
   *         empty.
   */
  @NonNull
  @Nonempty
  public String getName ()
  {
    return m_sName;
  }

  @Override
  public boolean equals (final Object o)
  {
    if (o == this)
      return true;
    if (o == null || !getClass ().equals (o.getClass ()))
      return false;
    final SpdxEntry rhs = (SpdxEntry) o;
    return m_sID.equals (rhs.m_sID) && m_sName.equals (rhs.m_sName);
  }

  @Override
  public int hashCode ()
  {
    return new HashCodeGenerator (this).append (m_sID).append (m_sName).getHashCode ();
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("ID", m_sID).append ("Name", m_sName).getToString ();
  }
}
