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
package org.yuanheng.jgvt;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.ListBranchCommand.ListMode;
import org.eclipse.jgit.api.LogCommand;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.errors.IncorrectObjectTypeException;
import org.eclipse.jgit.errors.MissingObjectException;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.transport.FetchResult;
import org.eclipse.jgit.util.io.NullOutputStream;

/**
 * A wrapper around Git and GitRepo.
 *
 * @author	Heng Yuan
 */
public class GitRepo implements AutoCloseable
{
	private final Repository m_repo;
	private final Git m_git;
	private final File m_root;
	private WeakReference<Map<ObjectId, Ref>> m_tagMap = new WeakReference<Map<ObjectId, Ref>> (null);
	private WeakReference<Map<ObjectId, Ref>> m_branchMap = new WeakReference<Map<ObjectId, Ref>> (null);

	public GitRepo () throws IOException
	{
		this (new File ("."));
	}

	public GitRepo (File dir) throws IOException
	{
		FileRepositoryBuilder builder = new FileRepositoryBuilder ();
		m_repo = builder.findGitDir(dir)
						.readEnvironment()
						.findGitDir()
						.setMustExist(true)
						.build();
		m_git = Git.wrap (m_repo);
		m_root = builder.getGitDir ().getParentFile ().getCanonicalFile ();
	}

	public ObjectId getHead ()
	{
		try
		{
			return m_repo.resolve (Constants.HEAD);
		}
		catch (IOException ex)
		{
		}
		return null;
	}

	public File getRoot ()
	{
		return m_root;
	}

	public Repository getRepo ()
	{
		return m_repo;
	}

	public Git getGit ()
	{
		return m_git;
	}

	/**
	 * The outcome of {@link GitRepo#fetchAll(int)}.
	 */
	public static class FetchSummary
	{
		/** true if any local ref (remote branch or tag) was updated. */
		public final boolean changed;
		/** error messages, one per remote that could not be fetched. */
		public final List<String> errors;

		public FetchSummary (boolean changed, List<String> errors)
		{
			this.changed = changed;
			this.errors = Collections.unmodifiableList (errors);
		}
	}

	/**
	 * Fetches from every configured remote.  This is the only method that
	 * accesses the network; all other methods only read the local
	 * repository.  It may be slow, so call it from a background thread.
	 *
	 * @param	timeout
	 *			network timeout in seconds for each remote.
	 * @return	whether any ref changed, and the errors.
	 */
	public FetchSummary fetchAll (int timeout)
	{
		boolean changed = false;
		ArrayList<String> errors = new ArrayList<String> ();
		for (String remote : new TreeSet<String> (m_repo.getRemoteNames ()))
		{
			try
			{
				FetchResult result = m_git.fetch ().setRemote (remote).setTimeout (timeout).call ();
				if (!result.getTrackingRefUpdates ().isEmpty ())
				{
					changed = true;
				}
			}
			catch (GitAPIException | RuntimeException ex)
			{
				errors.add (remote + ": " + ex.getMessage ());
			}
		}
		return new FetchSummary (changed, errors);
	}

	/**
	 * Discards the cached branch and tag lookups, e.g. after the refs were
	 * updated by a fetch.
	 */
	public void clearRefCaches ()
	{
		m_tagMap = new WeakReference<Map<ObjectId, Ref>> (null);
		m_branchMap = new WeakReference<Map<ObjectId, Ref>> (null);
	}

	public String getBranch ()
	{
		try
		{
			return m_repo.getBranch ();
		}
		catch (IOException ex)
		{
			return "";
		}
	}

	/**
	 * Caller should close the RevWalk object.
	 *
	 * @return	RevWalk object.
	 */
	public RevWalk createRevWalk ()
	{
		return new RevWalk (m_repo);
	}

	/**
	 * Checks if a ref is part of the history to show: HEAD, local and
	 * remote branches, and tags.  Other refs such as refs/stash (whose
	 * commits are internal to git stash and can have three parents) and
	 * refs/notes are not part of the project history.
	 *
	 * @param	name
	 *			the full ref name
	 * @return	true if the ref should be shown.
	 */
	public static boolean isHistoryRef (String name)
	{
		return Constants.HEAD.equals (name) ||
			   name.startsWith (Constants.R_HEADS) ||
			   name.startsWith (Constants.R_REMOTES) ||
			   name.startsWith (Constants.R_TAGS);
	}

	public Iterable<RevCommit> getCommitLogs (File file) throws GitAPIException, IOException
	{
		LogCommand log = m_git.log ().setMaxCount (Integer.MAX_VALUE);
		boolean hasStart = false;
		try (RevWalk walk = new RevWalk (m_repo))
		{
			for (Ref ref : m_repo.getRefDatabase ().getRefs ())
			{
				if (!isHistoryRef (ref.getName ()))
					continue;
				if (!ref.isPeeled ())
					ref = m_repo.getRefDatabase ().peel (ref);
				ObjectId id = ref.getPeeledObjectId ();
				if (id == null)
					id = ref.getObjectId ();
				if (id == null)
					continue;
				try
				{
					// only refs that point to commits (a tag may point to a
					// tree or a blob).
					log.add (walk.parseCommit (id));
					hasStart = true;
				}
				catch (MissingObjectException | IncorrectObjectTypeException ex)
				{
				}
			}
		}
		if (!hasStart)
		{
			// e.g. an empty repository
			return new ArrayList<RevCommit> ();
		}
		if (file != null)
		{
			log.addPath (Utils.getRelativePath (file, m_root).toString ());
		}

		return log.call ();
	}

	public List<Ref> getAllBranches () throws GitAPIException
	{
		return m_git.branchList ().setListMode (ListMode.ALL).call ();
	}

	public List<Ref> getTags () throws GitAPIException
	{
		return m_git.tagList ().call ();
	}

	public Map<ObjectId, Ref> getTagMap () throws GitAPIException
	{
		Map<ObjectId, Ref> map = m_tagMap.get ();
		if (map == null)
		{
			List<Ref> refs = getTags ();
			map = new HashMap<ObjectId, Ref> ();
			for (Ref ref : refs)
				map.put (ref.getObjectId (), ref);

			m_tagMap = new WeakReference<Map<ObjectId, Ref>> (map);
		}
		return map;
	}

	public Map<ObjectId, Ref> getBranchMap () throws GitAPIException
	{
		Map<ObjectId, Ref> map = m_branchMap.get ();
		if (map == null)
		{
			List<Ref> refs = getAllBranches ();
			map = new HashMap<ObjectId, Ref> ();
			for (Ref ref : refs)
				map.put (ref.getObjectId (), ref);

			m_branchMap = new WeakReference<Map<ObjectId, Ref>> (map);
		}
		return map;
	}

	private List<ChangeInfo> getChanges (RevTree t1, RevTree t2)
	{
		ArrayList<ChangeInfo> changes = new ArrayList<ChangeInfo> ();
	    DiffFormatter diffFmt = new DiffFormatter(NullOutputStream.INSTANCE);
	    diffFmt.setRepository(m_repo);
	    diffFmt.setDetectRenames (true);

	    try
        {
	    	List<DiffEntry> entries = diffFmt.scan (t1, t2);
	        for (DiffEntry diff: entries)
	        {
	        	ChangeInfo info = new ChangeInfo (diff);
	        	int added = 0;
	        	int deleted = 0;
	        	for (Edit edit : diffFmt.toFileHeader(diff).toEditList())
	        	{
	        		deleted += edit.getEndA() - edit.getBeginA();
	        		added += edit.getEndB() - edit.getBeginB();
	            }
	        	info.setAdded (added);
	        	info.setDeleted (deleted);
	            changes.add (info);
	        }
        }
        catch (Exception ex)
        {
        }
        diffFmt.close ();
		return changes;
	}

	public List<ChangeInfo> getChanges (RevCommit commit)
	{
        RevTree before = commit.getParentCount() > 0 ? commit.getParent(0).getTree() : null;
        RevTree current = commit.getTree();

        return getChanges (before, current);
	}

	public List<ChangeInfo> getChanges (RevCommit c1, RevCommit c2)
	{
        RevTree t1 = c1.getTree ();
        RevTree t2 = c2.getTree();

        return getChanges (t1, t2);
	}

	public File getGitDir ()
	{
		return m_repo.getDirectory ();
	}

	@Override
	public void close () throws Exception
	{
		m_repo.close ();
	}
}
