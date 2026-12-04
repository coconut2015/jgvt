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

import java.util.ArrayList;
import java.util.List;

/**
 * The repositories opened recently, most recent first: local directories and
 * the URLs of clones.  A clone is only remembered by its URL, since its
 * temporary copy is deleted when the repository is closed.  The list is kept
 * in jgvt-ui.properties.
 *
 * @author	Heng Yuan
 */
public final class RecentRepos
{
	public final static int MAX_COUNT = 10;

	private final static String KEY = "recent.repositories";
	private final static String DIR_PREFIX = "dir:";
	private final static String URL_PREFIX = "url:";

	private RecentRepos ()
	{
	}

	/**
	 * @return	the entries, most recent first.  Each entry is a directory or a URL,
	 *			see {@link #isUrl (String)} and {@link #valueOf (String)}.
	 */
	public static synchronized List<String> getEntries ()
	{
		List<String> entries = new ArrayList<String> ();
		String text = UiState.getString (KEY, "");
		for (String line : text.split ("\n"))
		{
			if (line.startsWith (DIR_PREFIX) || line.startsWith (URL_PREFIX))
				entries.add (line);
		}
		return entries;
	}

	/**
	 * @return	the URLs of the clones, most recent first.
	 */
	public static List<String> getUrls ()
	{
		List<String> urls = new ArrayList<String> ();
		for (String entry : getEntries ())
		{
			if (isUrl (entry))
				urls.add (valueOf (entry));
		}
		return urls;
	}

	/**
	 * Puts a repository at the top of the list.
	 *
	 * @param	dir
	 *			the root directory of a repository opened from disk.
	 * @param	url
	 *			the URL of a clone, or null for a repository opened from disk.
	 */
	public static synchronized void add (String dir, String url)
	{
		String entry = url != null ? URL_PREFIX + url : DIR_PREFIX + dir;
		List<String> entries = getEntries ();
		entries.remove (entry);
		entries.add (0, entry);
		while (entries.size () > MAX_COUNT)
		{
			entries.remove (entries.size () - 1);
		}
		save (entries);
	}

	/**
	 * Removes an entry, such as a directory that no longer exists.
	 */
	public static synchronized void remove (String entry)
	{
		List<String> entries = getEntries ();
		if (entries.remove (entry))
			save (entries);
	}

	public static synchronized void clear ()
	{
		UiState.setString (KEY, null);
	}

	/** @return	true if the entry is the URL of a clone. */
	public static boolean isUrl (String entry)
	{
		return entry.startsWith (URL_PREFIX);
	}

	/** @return	the directory or the URL of an entry. */
	public static String valueOf (String entry)
	{
		return entry.substring (entry.indexOf (':') + 1);
	}

	private static void save (List<String> entries)
	{
		UiState.setString (KEY, entries.isEmpty () ? null : String.join ("\n", entries));
	}
}
