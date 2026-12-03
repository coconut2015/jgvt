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
package org.yuanheng.jgvt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffEntry.ChangeType;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.lib.Repository;

/**
 * The content of a file, as shown by the tree view.  For a changed file the
 * content is the new side of the change, or the old side for a deleted file.
 * Binary files have no text: only their sizes and ids are of interest.
 *
 * @author	Heng Yuan
 */
public class FileContent
{
	/** text files larger than this are not loaded. */
	public static final long MAX_TEXT_SIZE = 1024 * 1024;
	/** git looks for a NUL byte in the first 8000 bytes to detect binary files. */
	private static final int BINARY_CHECK_SIZE = 8000;
	/** the mode of a side that does not exist. */
	private static final int NO_MODE = -1;

	private final String m_path;
	/** null for a file of a commit tree, which is not a change. */
	private final ChangeType m_changeType;
	private final ObjectId m_oldId;
	private final ObjectId m_newId;
	private final int m_oldMode;
	private final int m_newMode;
	private final long m_oldSize;
	private final long m_newSize;
	private final boolean m_binary;
	private final String m_text;
	private final String m_message;

	private FileContent (String path, ChangeType changeType, ObjectId oldId, ObjectId newId, int oldMode, int newMode,
			long oldSize, long newSize, boolean binary, String text, String message)
	{
		m_path = path;
		m_changeType = changeType;
		m_oldId = oldId;
		m_newId = newId;
		m_oldMode = oldMode;
		m_newMode = newMode;
		m_oldSize = oldSize;
		m_newSize = newSize;
		m_binary = binary;
		m_text = text;
		m_message = message;
	}

	/**
	 * Reads the content of a changed file.
	 *
	 * @param	repo
	 * 			the repository that holds the blobs of the change.
	 * @param	entry
	 * 			the change.
	 * @return	the content.  It never fails: a file that cannot be read gives
	 * 			a message instead of the text.
	 */
	public static FileContent load (Repository repo, DiffEntry entry)
	{
		ChangeType type = entry.getChangeType ();
		boolean hasOld = type != ChangeType.ADD;
		boolean hasNew = type != ChangeType.DELETE;
		ObjectId oldId = hasOld ? entry.getOldId ().toObjectId () : null;
		ObjectId newId = hasNew ? entry.getNewId ().toObjectId () : null;
		int oldMode = hasOld ? entry.getOldMode ().getBits () : NO_MODE;
		int newMode = hasNew ? entry.getNewMode ().getBits () : NO_MODE;
		return create (repo, getPathText (entry), type, oldId, newId, oldMode, newMode);
	}

	/**
	 * Reads the content of a file of a commit tree.
	 *
	 * @param	repo
	 * 			the repository that holds the blob.
	 * @param	path
	 * 			the path of the file.
	 * @param	id
	 * 			the id of the blob.
	 * @param	mode
	 * 			the file mode bits.
	 * @return	the content.
	 */
	public static FileContent loadBlob (Repository repo, String path, ObjectId id, int mode)
	{
		return create (repo, path, null, null, id, NO_MODE, mode);
	}

	/**
	 * @return	the path of a changed file: the new path, the old path for a
	 * 			deleted file, or both paths for a rename.
	 */
	private static String getPathText (DiffEntry entry)
	{
		switch (entry.getChangeType ())
		{
			case RENAME:
				return entry.getOldPath () + " -> " + entry.getNewPath ();
			case DELETE:
				return entry.getOldPath ();
			default:
				return entry.getNewPath ();
		}
	}

	private static FileContent create (Repository repo, String path, ChangeType changeType,
			ObjectId oldId, ObjectId newId, int oldMode, int newMode)
	{
		long oldSize = sizeOf (repo, oldId);
		long newSize = sizeOf (repo, newId);
		ObjectId id = newId != null ? newId : oldId;
		if (id == null)
		{
			return new FileContent (path, changeType, oldId, newId, oldMode, newMode, oldSize, newSize,
					false, null, "No content.");
		}
		try
		{
			ObjectLoader loader = repo.open (id);
			long size = loader.getSize ();
			if (isBinary (readHead (loader, (int) Math.min (size, BINARY_CHECK_SIZE))))
			{
				return new FileContent (path, changeType, oldId, newId, oldMode, newMode, oldSize, newSize,
						true, null, null);
			}
			if (size > MAX_TEXT_SIZE)
			{
				return new FileContent (path, changeType, oldId, newId, oldMode, newMode, oldSize, newSize,
						false, null, "File is too large to show (" + size + " bytes).");
			}
			String text = new String (loader.getBytes (), StandardCharsets.UTF_8).replace ("\r\n", "\n");
			return new FileContent (path, changeType, oldId, newId, oldMode, newMode, oldSize, newSize,
					false, text, null);
		}
		catch (IOException | RuntimeException ex)
		{
			// for example a submodule, whose id is a commit
			return new FileContent (path, changeType, oldId, newId, oldMode, newMode, oldSize, newSize,
					false, null, "The content of this file cannot be read.");
		}
	}

	private static long sizeOf (Repository repo, ObjectId id)
	{
		if (id == null)
			return -1;
		try
		{
			return repo.open (id).getSize ();
		}
		catch (IOException | RuntimeException ex)
		{
			return -1;
		}
	}

	private static byte[] readHead (ObjectLoader loader, int length) throws IOException
	{
		byte[] buf = new byte[length];
		int offset = 0;
		try (InputStream in = loader.openStream ())
		{
			while (offset < length)
			{
				int n = in.read (buf, offset, length - offset);
				if (n < 0)
					break;
				offset += n;
			}
		}
		return Arrays.copyOf (buf, offset);
	}

	private static boolean isBinary (byte[] head)
	{
		for (byte b : head)
		{
			if (b == 0)
				return true;
		}
		return false;
	}

	/**
	 * @return	the path of the file, see {@link #load}.
	 */
	public String getPath ()
	{
		return m_path;
	}

	/**
	 * @return	the change type, or null for a file of a commit tree.
	 */
	public ChangeType getChangeType ()
	{
		return m_changeType;
	}

	public boolean isDeleted ()
	{
		return m_changeType == ChangeType.DELETE;
	}

	/**
	 * @return	the blob id of the old side, or null if the file did not exist.
	 */
	public ObjectId getOldId ()
	{
		return m_oldId;
	}

	/**
	 * @return	the blob id of the new side, or null if the file was deleted.
	 */
	public ObjectId getNewId ()
	{
		return m_newId;
	}

	/**
	 * @return	the mode bits of the old side, or -1 if the file did not exist.
	 */
	public int getOldMode ()
	{
		return m_oldMode;
	}

	/**
	 * @return	the mode bits of the new side, or -1 if the file was deleted.
	 */
	public int getNewMode ()
	{
		return m_newMode;
	}

	/**
	 * @return	the size of the old side in bytes, or -1 if the file did not exist.
	 */
	public long getOldSize ()
	{
		return m_oldSize;
	}

	/**
	 * @return	the size of the new side in bytes, or -1 if the file was deleted.
	 */
	public long getNewSize ()
	{
		return m_newSize;
	}

	public boolean isBinary ()
	{
		return m_binary;
	}

	/**
	 * @return	the text, or null if the file is binary or cannot be shown.
	 */
	public String getText ()
	{
		return m_text;
	}

	/**
	 * @return	why the text is not shown, or null if it is binary or shown.
	 */
	public String getMessage ()
	{
		return m_message;
	}
}
