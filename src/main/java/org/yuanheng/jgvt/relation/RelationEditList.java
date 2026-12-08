/*
 * Copyright (c) 2019-2026 Heng Yuan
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
package org.yuanheng.jgvt.relation;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.*;

import org.eclipse.jgit.lib.ObjectId;
import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.GitRepo;

/**
 * @author	Heng Yuan
 */
public class RelationEditList implements Cloneable
{
	public static RelationEditList read (GitRepo gitRepo)
	{
		File gitRoot = gitRepo.getRoot ();
		File gitDir = gitRepo.getGitDir ();
		File file = null;

		if (gitRoot != null && gitRoot.isDirectory ())
		{
			File gitRootFile = new File (gitRoot, Defaults.JGVT_EDITLIST);
			if (gitRootFile.isFile ())
			{
				file = gitRootFile;
			}
		}

		if (gitDir != null && gitDir.isDirectory ())
		{
			File jgvtDir = new File (gitDir, Defaults.GIT_DIR_JGVT_DIR);
			File gitDirFile = new File (jgvtDir, Defaults.JGVT_EDITLIST);
			if (gitDirFile.isFile ())
			{
				file = gitDirFile;
			}
		}

		if (file == null)
		{
			return new RelationEditList ();
		}
		else
		{
			return read (file);
		}
	}

	public static RelationEditList read (File file)
	{
		Properties properties = new Properties ();
		try (FileReader reader = new FileReader (file))
		{
			properties.load (reader);
		}
		catch (Exception ex)
		{
		}
		RelationEditList list = new RelationEditList ();
		for (Map.Entry<Object,Object> entry: properties.entrySet ())
		{
			String key = entry.getKey ().toString ();
			int value = Integer.parseInt (entry.getValue ().toString ());
			if (key.startsWith (MAIN_PREFIX))
			{
				list.setMainParent (ObjectId.fromString (key.substring (MAIN_PREFIX.length ())), value);
			}
			else
			{
				list.add (ObjectId.fromString (key), value);
			}
		}
		return list;
	}

	public static boolean write (File file, RelationEditList list)
	{
		Properties properties = new Properties ();
		for (RelationEditEntry entry : list.getList ())
		{
			String key = entry.mainLine ? MAIN_PREFIX + entry.id.getName () : entry.id.getName ();
			properties.setProperty (key, Integer.toString (entry.mergeParent));
		}
		try
		{
			FileWriter writer = new FileWriter (file);
			properties.store (writer, "jgvt");
			writer.close ();
			return true;
		}
		catch (Exception ex)
		{
			return false;
		}
	}

	/**
	 * Maps a commit id to its entry.  The map points to the entry objects
	 * rather than to positions in m_list, so that removing an entry does not
	 * leave stale positions for the entries after it.
	 */
	private final HashMap<ObjectId, RelationEditEntry> m_search;
	private final ArrayList<RelationEditEntry> m_list;
	private RelationEditListener m_listener;

	/** the key prefix of a main line entry in the file, before the commit id. */
	private final static String MAIN_PREFIX = "main.";
	/**
	 * Maps a commit id to its main line entry, which is also in m_list.  A
	 * commit may have a join entry and a main line entry.
	 */
	private final HashMap<ObjectId, RelationEditEntry> m_mainSearch = new HashMap<ObjectId, RelationEditEntry> ();

	public RelationEditList ()
	{
		m_search = new HashMap<ObjectId, RelationEditEntry> ();
		m_list = new ArrayList<RelationEditEntry> ();
	}

	/**
	 * Creates an independent copy of the list.  The entries are copied so
	 * that changing one list never affects the other.  The listener is not
	 * copied.
	 */
	@Override
	public Object clone ()
	{
		RelationEditList newList = new RelationEditList ();
		for (RelationEditEntry entry : m_list)
		{
			RelationEditEntry newEntry = new RelationEditEntry ();
			newEntry.id = entry.id;
			newEntry.mergeParent = entry.mergeParent;
			newEntry.mainLine = entry.mainLine;
			newList.m_list.add (newEntry);
			if (entry.mainLine)
				newList.m_mainSearch.put (newEntry.id, newEntry);
			else
				newList.m_search.put (newEntry.id, newEntry);
		}
		return newList;
	}

	public void addListener (RelationEditListener listener)
	{
		m_listener = listener;
	}

	public int size ()
	{
		return m_list.size ();
	}

	/**
	 * @param	id
	 *			the commit id
	 * @return	the index of the parent (in the commit's original parent order)
	 *			that the commit should join, or -1 if there is no entry.
	 */
	public int getJoinParent (ObjectId id)
	{
		RelationEditEntry entry = m_search.get (id);
		if (entry == null)
		{
			return -1;
		}
		return entry.mergeParent;
	}

	/**
	 * @param	id
	 *			the commit id
	 * @return	the index of the parent (in the commit's original parent order)
	 *			that the user chose as the main line of the merge, or -1 if
	 *			there is no choice.
	 */
	public int getMainParent (ObjectId id)
	{
		RelationEditEntry entry = m_mainSearch.get (id);
		return entry == null ? -1 : entry.mergeParent;
	}

	/**
	 * Chooses the parent of a merge that is the main line.
	 *
	 * @param	id
	 *			the commit id
	 * @param	index
	 *			the index of the parent in the commit's original parent order.
	 */
	public void setMainParent (ObjectId id, int index)
	{
		RelationEditEntry entry = m_mainSearch.get (id);
		if (entry == null)
		{
			entry = new RelationEditEntry ();
			entry.id = id.copy ();
			entry.mergeParent = index;
			entry.mainLine = true;

			m_list.add (entry);
			m_mainSearch.put (entry.id, entry);
			int last = m_list.size () - 1;
			fireDataChangedEvent (RelationEditEvent.Type.Added, this, last, last);
		}
		else
		{
			entry.mergeParent = index;
			int at = m_list.indexOf (entry);
			fireDataChangedEvent (RelationEditEvent.Type.Changed, this, at, at);
		}
	}

	/**
	 * Removes the choice of the main line of a merge, if any.
	 *
	 * @param	id
	 *			the commit id
	 */
	public void removeMainParent (ObjectId id)
	{
		RelationEditEntry entry = m_mainSearch.get (id);
		if (entry != null)
		{
			remove (m_list.indexOf (entry));
		}
	}

	public void add (ObjectId id, int mergeParent)
	{
		RelationEditEntry entry = m_search.get (id);
		if (entry == null)
		{
			entry = new RelationEditEntry ();
			// we use the copy to avoid dealing with RevCommit
			entry.id = id.copy ();
			entry.mergeParent = mergeParent;

			m_list.add (entry);
			m_search.put (entry.id, entry);
			int index = m_list.size () - 1;

			fireDataChangedEvent (RelationEditEvent.Type.Added, this, index, index);
		}
		else
		{
			entry.mergeParent = mergeParent;
			int index = m_list.indexOf (entry);

			fireDataChangedEvent (RelationEditEvent.Type.Changed, this, index, index);
		}
	}

	public void remove (ObjectId id)
	{
		RelationEditEntry entry = m_search.get (id);
		if (entry != null)
		{
			remove (m_list.indexOf (entry));
		}
	}

	public void remove (int index)
	{
		RelationEditEntry entry = m_list.remove (index);
		unmap (entry);

		fireDataChangedEvent (RelationEditEvent.Type.Removed, this, index, index);
	}

	public void remove (int start, int end)
	{
		for (int index = start; index <= end; ++index)
		{
			unmap (m_list.get (index));
		}
		m_list.subList (start, end + 1).clear ();

		fireDataChangedEvent (RelationEditEvent.Type.Removed, this, start, end);
	}

	/** removes an entry from its lookup map, which depends on its kind. */
	private void unmap (RelationEditEntry entry)
	{
		if (entry.mainLine)
			m_mainSearch.remove (entry.id);
		else
			m_search.remove (entry.id);
	}

	public void removeAll ()
	{
		int size = m_list.size ();
		if (size > 0)
		{
			remove (0, size - 1);
		}
	}

	public List<RelationEditEntry> getList ()
	{
		return m_list;
	}

	public RelationEditEntry get (int index)
	{
		return m_list.get (index);
	}

	public void fireDataChangedEvent (RelationEditEvent.Type type, Object src, int start, int end)
	{
		if (m_listener != null)
		{
			m_listener.dataChanged (new RelationEditEvent (type, src, start, end));
		}
	}
}
