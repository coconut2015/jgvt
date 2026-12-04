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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.jgit.api.BlameCommand;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.blame.BlameResult;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;

/**
 * The commit that last changed each line of a file, as of a commit.  Renames
 * are followed, so a line may come from an earlier path of the file.
 *
 * @author	Heng Yuan
 */
public final class Blame
{
	/** a line of the file, with the commit that last changed it. */
	public static final class Line
	{
		private final String m_text;
		private final RevCommit m_commit;
		private final int m_sourceLine;
		private final String m_sourcePath;
		private final boolean m_firstOfRun;

		Line (String text, RevCommit commit, int sourceLine, String sourcePath, boolean firstOfRun)
		{
			m_text = text;
			m_commit = commit;
			m_sourceLine = sourceLine;
			m_sourcePath = sourcePath;
			m_firstOfRun = firstOfRun;
		}

		public String getText ()
		{
			return m_text;
		}

		/** @return	the commit that last changed the line. */
		public RevCommit getCommit ()
		{
			return m_commit;
		}

		/** @return	the line number (0-based) in the file of that commit. */
		public int getSourceLine ()
		{
			return m_sourceLine;
		}

		/** @return	the path of the file in that commit. */
		public String getSourcePath ()
		{
			return m_sourcePath;
		}

		/**
		 * @return	true if the line is the first of a run of consecutive lines
		 * 			changed by the same commit.
		 */
		public boolean isFirstOfRun ()
		{
			return m_firstOfRun;
		}
	}

	private final ObjectId m_commit;
	private final String m_path;
	private final String m_message;
	private final List<Line> m_lines;

	private Blame (ObjectId commit, String path, String message, List<Line> lines)
	{
		m_commit = commit;
		m_path = path;
		m_message = message;
		m_lines = lines;
	}

	/**
	 * Computes the blame of a file.
	 *
	 * @param	repo
	 * 			the repository.
	 * @param	commit
	 * 			the commit whose version of the file is blamed.
	 * @param	path
	 * 			the path of the file in that commit.
	 * @return	the blame.  If the file cannot be blamed, its lines are empty
	 * 			and {@link #getMessage} tells why.
	 */
	public static Blame load (Repository repo, ObjectId commit, String path) throws IOException, GitAPIException
	{
		try (RevWalk walk = new RevWalk (repo))
		{
			RevCommit revCommit = walk.parseCommit (commit);
			try (TreeWalk tw = TreeWalk.forPath (repo, path, revCommit.getTree ()))
			{
				if (tw == null)
					return message (commit, path, "The file does not exist in this commit.");
				FileContent content = FileContent.loadBlob (repo, path, tw.getObjectId (0), tw.getRawMode (0));
				if (content.isBinary ())
					return message (commit, path, "The file is binary.");
				if (content.getMessage () != null)
					return message (commit, path, content.getMessage ());
			}
		}

		BlameCommand cmd = new BlameCommand (repo);
		cmd.setStartCommit (commit);
		cmd.setFilePath (path);
		cmd.setFollowFileRenames (true);
		BlameResult result = cmd.call ();
		if (result == null)
			return message (commit, path, "The file cannot be blamed.");
		result.computeAll ();

		RawText text = result.getResultContents ();
		int n = text.size ();
		List<Line> lines = new ArrayList<Line> (n);
		ObjectId previous = null;
		for (int i = 0; i < n; ++i)
		{
			RevCommit source = result.getSourceCommit (i);
			boolean first = previous == null || !previous.equals (source.getId ());
			previous = source.getId ();
			lines.add (new Line (text.getString (i), source, result.getSourceLine (i), result.getSourcePath (i), first));
		}
		return new Blame (commit, path, null, lines);
	}

	private static Blame message (ObjectId commit, String path, String message)
	{
		return new Blame (commit, path, message, Collections.<Line>emptyList ());
	}

	/** @return	the commit that was blamed. */
	public ObjectId getCommit ()
	{
		return m_commit;
	}

	/** @return	the path of the file in the commit. */
	public String getPath ()
	{
		return m_path;
	}

	/** @return	why the file cannot be blamed, or null if it can. */
	public String getMessage ()
	{
		return m_message;
	}

	/** @return	the lines of the file, in order. */
	public List<Line> getLines ()
	{
		return m_lines;
	}
}
