/*
 * Copyright (c) 2026 Heng Yuan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.yuanheng.jgvt.gui.graph;

import java.util.Arrays;

/**
 * A simple growable list of primitive ints to avoid boxing.
 *
 * @author Heng Yuan
 */
public class IntList
{
	private int[] m_data;
	private int m_size;

	public IntList ()
	{
		m_data = new int[8];
	}

	public void add (int value)
	{
		if (m_size == m_data.length)
			m_data = Arrays.copyOf (m_data, m_size * 2);
		m_data[m_size++] = value;
	}

	/**
	 * Removes the first occurrence of the value.  The order of the
	 * remaining elements is not preserved.
	 */
	public void remove (int value)
	{
		for (int i = 0; i < m_size; ++i)
		{
			if (m_data[i] == value)
			{
				m_data[i] = m_data[--m_size];
				return;
			}
		}
	}

	public int get (int index)
	{
		return m_data[index];
	}

	public int size ()
	{
		return m_size;
	}

	public void clear ()
	{
		m_size = 0;
	}

	/**
	 * @return	the underlying array.  Only the first size () elements are
	 *			valid.
	 */
	public int[] data ()
	{
		return m_data;
	}
}
