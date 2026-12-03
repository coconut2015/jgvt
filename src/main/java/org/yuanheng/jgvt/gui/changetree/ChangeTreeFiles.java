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
package org.yuanheng.jgvt.gui.changetree;

import org.yuanheng.jgvt.Controller;

/**
 * The root of the tree view, which lists every file of a commit.  Its label is
 * the commit.
 *
 * @author	Heng Yuan
 */
public class ChangeTreeFiles extends ChangeTreeNode
{
	private String m_label = "";

	public ChangeTreeFiles ()
	{
		super (null);
	}

	void setLabel (String label)
	{
		m_label = label;
	}

	@Override
	public String toString ()
	{
		return m_label;
	}

	@Override
	String computeHtml (Controller controller)
	{
		return null;
	}
}
