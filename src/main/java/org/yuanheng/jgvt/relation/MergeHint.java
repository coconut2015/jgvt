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
package org.yuanheng.jgvt.relation;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.jgit.revwalk.RevCommit;

/**
 * Reads a merge commit's message to tell which parent is on the main line.
 * <p>
 * The message names the merged branch (parent 1) and, unless it is the
 * default branch, the branch merged into (parent 0).  Comparing the two
 * names tells which side is the main line, e.g. "Merge branch 'master' into
 * feature" merges the main line into a feature branch.  Recognized
 * messages:
 * <ul>
 * <li>Git: "Merge branch 'X'", "Merge branch 'X' into Y",
 * "Merge branch 'X' of URL [into Y]" (git pull),
 * "Merge remote-tracking branch 'origin/X' [into Y]".
 * <li>GitHub: "Merge pull request #N from owner/X" (merged into the base
 * branch), and "Merge branch 'X' into Y" from "Update branch".
 * <li>GitLab: "Merge branch 'X' into 'Y'", usually with "See merge request
 * group/project!N" in the body.
 * </ul>
 * Anything else, including edited messages, gives no hint.
 *
 * @author	Heng Yuan
 */
public final class MergeHint
{
	/** The message gives no hint. */
	public final static int UNKNOWN = -1;

	/**
	 * Branch names of the main line when nothing else is known.  "develop"
	 * is the integration branch of git-flow; "trunk" comes from Subversion.
	 */
	public final static String[] DEFAULT_MAIN_NAMES = { "master", "main", "develop", "trunk" };

	private final static Pattern GITHUB_PULL_REQUEST = Pattern.compile ("^Merge pull request #\\d+ from (\\S+)");
	private final static Pattern BRANCH = Pattern.compile ("^Merge (remote-tracking )?branch '([^']+)'(?: of (\\S+))?(?: into (?:'([^']+)'|(\\S+)))?\\s*$");
	private final static Pattern GITLAB_MERGE_REQUEST = Pattern.compile ("(?m)^See merge request \\S+!\\d+\\s*$");
	private final static Pattern RELEASE = Pattern.compile ("^(?:(?:release|releases|maint|maintenance|stable|hotfix)(?:[/_-].*)?|.*[-_]stable|v?\\d+(?:\\.\\d+)+(?:\\.x)?|\\d+\\.x)$");

	/** Rank of a main line branch name. */
	private final static int RANK_MAIN = 2;
	/** Rank of a release branch name. */
	private final static int RANK_RELEASE = 1;
	/** Rank of any other branch name. */
	private final static int RANK_OTHER = 0;

	/**
	 * What a merge message says.
	 */
	static class Parsed
	{
		/** The merged branch (parent 1), without remote or owner. */
		final String source;
		/** The branch merged into (parent 0), or null for the default branch. */
		final String target;
		/** The source is a branch of another repository or a remote. */
		final boolean remote;
		/** A GitHub pull request or a GitLab merge request. */
		final boolean request;

		Parsed (String source, String target, boolean remote, boolean request)
		{
			this.source = source;
			this.target = target;
			this.remote = remote;
			this.request = request;
		}
	}

	private final Set<String> m_mainNames;

	/**
	 * @param	mainNames
	 *			branch names of the main line, e.g. "master", "main" and the
	 *			remote's default branch.
	 */
	public MergeHint (Collection<String> mainNames)
	{
		m_mainNames = new HashSet<String> (mainNames);
	}

	/**
	 * Parses the first line of a merge message, and the body for GitLab.
	 *
	 * @return	what the message says, or null if it is not recognized.
	 */
	static Parsed parse (String message)
	{
		if (message == null)
			return null;
		int eol = message.indexOf ('\n');
		String subject = (eol < 0 ? message : message.substring (0, eol)).trim ();

		Matcher m = GITHUB_PULL_REQUEST.matcher (subject);
		if (m.find ())
		{
			// owner/branch: the branch may contain '/' too
			String source = m.group (1);
			int slash = source.indexOf ('/');
			if (slash >= 0)
				source = source.substring (slash + 1);
			return new Parsed (source, null, true, true);
		}

		m = BRANCH.matcher (subject);
		if (m.matches ())
		{
			boolean remoteTracking = m.group (1) != null;
			String source = m.group (2);
			if (remoteTracking)
			{
				// origin/branch
				int slash = source.indexOf ('/');
				if (slash >= 0)
					source = source.substring (slash + 1);
			}
			boolean fromUrl = m.group (3) != null;
			String quotedTarget = m.group (4);
			String target = quotedTarget != null ? quotedTarget : m.group (5);
			boolean gitLab = quotedTarget != null || GITLAB_MERGE_REQUEST.matcher (message).find ();
			return new Parsed (source, target, remoteTracking || fromUrl, gitLab);
		}
		return null;
	}

	int rank (String name)
	{
		if (m_mainNames.contains (name))
			return RANK_MAIN;
		if (RELEASE.matcher (name).matches ())
			return RANK_RELEASE;
		return RANK_OTHER;
	}

	/**
	 * @param	message
	 *			the full message of a merge commit with two parents.
	 * @return	the index of the parent on the main line (0 or 1), or
	 *			{@link #UNKNOWN}.
	 */
	public int getMainParent (String message)
	{
		Parsed p = parse (message);
		if (p == null)
			return UNKNOWN;

		int sourceRank = rank (p.source);
		int targetRank;
		if (p.target == null)
		{
			// Git omits "into" when merging into the default branch.  Pulling
			// the default branch from another repository merges the shared
			// line (parent 1) into local commits (parent 0).
			if (p.remote && !p.request && sourceRank == RANK_MAIN)
				return 1;
			targetRank = RANK_MAIN;
		}
		else
		{
			// the same branch from another repository or a remote
			if (p.target.equals (p.source))
				return 1;
			targetRank = rank (p.target);
		}

		if (sourceRank > targetRank)
			return 1;
		if (targetRank > sourceRank)
			return 0;
		// a pull / merge request is merged into its base branch
		if (p.request)
			return 0;
		return UNKNOWN;
	}

	/**
	 * Records the main parent of each merge commit with two parents.
	 *
	 * @param	tree
	 *			the tree whose nodes have their parents.
	 */
	public void annotate (RelationTree tree)
	{
		annotate (tree, null);
	}

	/**
	 * Records the main parent of each merge.  A choice of the user in the edit
	 * list comes first, then the message.
	 *
	 * @param	tree
	 *			the tree whose nodes have their parents.
	 * @param	editList
	 *			the edit list with the choices of the user, or null.
	 */
	public void annotate (RelationTree tree, RelationEditList editList)
	{
		for (RelationNode node : tree.getNodes ())
		{
			RevCommit commit = node.getCommit ();
			int index = editList == null ? -1 : editList.getMainParent (commit);
			if (index < 0)
			{
				if (commit.getParentCount () != 2)
					continue;
				index = getMainParent (commit.getFullMessage ());
			}
			if (index == UNKNOWN || index >= commit.getParentCount ())
				continue;
			// The tree may not contain the parent, e.g. for the history of a
			// single file.
			RelationNode parent = tree.getNode (commit.getParent (index));
			for (RelationNode p : node.getParents ())
			{
				if (p == parent)
				{
					node.setMainParent (parent);
					break;
				}
			}
		}
	}
}
