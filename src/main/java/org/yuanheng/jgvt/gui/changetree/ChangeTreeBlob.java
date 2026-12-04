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

import org.eclipse.jgit.lib.ObjectId;
import org.yuanheng.jgvt.Controller;

/**
 * A file of a commit tree, as listed by the tree view.  It is not necessarily
 * changed by the commit.
 *
 * @author	Heng Yuan
 */
public class ChangeTreeBlob extends ChangeTreeNode
{
	private final String m_name;
	private final String m_path;
	private final ObjectId m_id;
	private final int m_mode;
	/** the lines added and deleted by the commit, or null if the file is not changed. */
	private final Integer m_added;
	private final Integer m_deleted;

	ChangeTreeBlob (ChangeTreeNode parent, String name, String path, ObjectId id, int mode, Integer added, Integer deleted)
	{
		super (parent);
		m_name = name;
		m_path = path;
		m_id = id;
		m_mode = mode;
		m_added = added;
		m_deleted = deleted;
	}

	@Override
	public Integer getAdded ()
	{
		return m_added;
	}

	/** @return	the deleted lines as negative numbers, like the changed files. */
	@Override
	public Integer getDeleted ()
	{
		return m_deleted;
	}

	/** @return	the path of the file from the root of the repository. */
	public String getPath ()
	{
		return m_path;
	}

	public ObjectId getObjectId ()
	{
		return m_id;
	}

	public int getMode ()
	{
		return m_mode;
	}

	@Override
	public String getBlamePath ()
	{
		return m_path;
	}

	@Override
	public boolean getAllowsChildren ()
	{
		return false;
	}

	@Override
	public String toString ()
	{
		return m_name;
	}

	@Override
	String computeHtml (Controller controller)
	{
		return null;
	}
}
