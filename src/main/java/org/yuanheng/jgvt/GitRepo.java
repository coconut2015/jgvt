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
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.eclipse.jgit.lib.ProgressMonitor;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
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
	/** the temporary clone directory, or null. */
	private final File m_tempDir;
	/** the URL this repository was cloned from, or null. */
	private final String m_sourceUrl;
	/** commit id to tags, cached until {@link #clearRefCaches()}. */
	private Map<ObjectId, List<Ref>> m_tagMap;
	/** commit id to branches, cached until {@link #clearRefCaches()}. */
	private Map<ObjectId, List<Ref>> m_branchMap;

	public GitRepo () throws IOException
	{
		this (new File ("."));
	}

	public GitRepo (File dir) throws IOException
	{
		this (dir, null, null);
	}

	/**
	 * @param	dir
	 *			a directory in the repository.
	 * @param	tempDir
	 *			the temporary directory to delete on close, or null.
	 * @param	sourceUrl
	 *			the URL the repository was cloned from, or null.
	 */
	private GitRepo (File dir, File tempDir, String sourceUrl) throws IOException
	{
		FileRepositoryBuilder builder = new FileRepositoryBuilder ();
		// Only search from dir and its parents.  A second findGitDir() without
		// an argument would search from the working directory when dir is not
		// in a repo, and open the wrong repository.
		builder.findGitDir(dir).readEnvironment();
		if (builder.getGitDir () == null)
		{
			throw new IOException ("Not a git repository: " + dir);
		}
		m_repo = builder.setMustExist(true).build();
		m_git = Git.wrap (m_repo);
		m_root = builder.getGitDir ().getParentFile ().getCanonicalFile ();
		m_tempDir = tempDir;
		m_sourceUrl = sourceUrl;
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
	public synchronized void clearRefCaches ()
	{
		m_tagMap = null;
		m_branchMap = null;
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

	/**
	 * Finds the commits that changed a file.  A commit changed the file when
	 * the file differs from its version in all of the commit's parents, as in
	 * git.  A commit where the file was deleted counts as a change.
	 *
	 * @param	file
	 *			the file, in the working tree.
	 * @param	commits
	 *			the commits to check.
	 * @return	the ids of the commits that changed the file.
	 */
	public Set<ObjectId> getFileChanges (File file, Iterable<RevCommit> commits) throws IOException
	{
		String path = Utils.getRelativePath (file, m_root).toString ().replace (File.separatorChar, '/');
		Set<ObjectId> changed = new HashSet<ObjectId> ();
		Map<ObjectId, ObjectId> blobs = new HashMap<ObjectId, ObjectId> ();
		try (RevWalk walk = new RevWalk (m_repo))
		{
			for (RevCommit commit : commits)
			{
				ObjectId blob = getBlob (walk, path, blobs, commit.getId ());
				int count = commit.getParentCount ();
				boolean same = false;
				for (int i = 0; i < count && !same; ++i)
				{
					ObjectId parentBlob = getBlob (walk, path, blobs, commit.getParent (i).getId ());
					same = blob == null ? parentBlob == null : blob.equals (parentBlob);
				}
				if (count == 0 ? blob != null : !same)
					changed.add (commit.getId ());
			}
		}
		return changed;
	}

	/**
	 * @return	the blob of the file in a commit, or null if the file is not there.
	 */
	private static ObjectId getBlob (RevWalk walk, String path, Map<ObjectId, ObjectId> blobs, ObjectId id) throws IOException
	{
		if (blobs.containsKey (id))
			return blobs.get (id);
		RevCommit commit = walk.parseCommit (id);
		ObjectId blob;
		try (TreeWalk tw = TreeWalk.forPath (walk.getObjectReader (), path, commit.getTree ()))
		{
			blob = tw == null ? null : tw.getObjectId (0);
		}
		blobs.put (id, blob);
		return blob;
	}

	public Iterable<RevCommit> getCommitLogs (File file) throws GitAPIException, IOException
	{
		return getCommitLogs (file, null);
	}

	/**
	 * Gets the commits whose ids are in the set and that pass the filter.  A
	 * parent that is not in the set is not part of the result, so a tree built
	 * from it is a sub-graph.
	 *
	 * @param	ids
	 *			the ids of the commits to select.
	 * @param	filter
	 *			select the commits, or null for all.
	 */
	public List<RevCommit> getCommitLogsIn (Set<ObjectId> ids, CommitFilter filter) throws GitAPIException, IOException
	{
		List<RevCommit> selected = new ArrayList<RevCommit> ();
		for (RevCommit commit : getCommitLogs (null, null))
		{
			if (ids.contains (commit.getId ()) && (filter == null || filter.isEmpty () || filter.test (commit)))
			{
				selected.add (commit);
			}
		}
		return selected;
	}

	/**
	 * Gets the commits of all the history refs that touch the file and pass
	 * the filter.
	 *
	 * @param	file
	 *			limit the commits to this file or directory, or null.
	 * @param	filter
	 *			select the commits, or null for all.
	 */
	public Iterable<RevCommit> getCommitLogs (File file, CommitFilter filter) throws GitAPIException, IOException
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
			// git paths use "/", also on Windows
			log.addPath (Utils.getRelativePath (file, m_root).toString ().replace (File.separatorChar, '/'));
		}

		Iterable<RevCommit> commits = log.call ();
		if (filter == null || filter.isEmpty ())
		{
			return commits;
		}
		ArrayList<RevCommit> selected = new ArrayList<RevCommit> ();
		for (RevCommit commit : commits)
		{
			if (filter.test (commit))
			{
				selected.add (commit);
			}
		}
		return selected;
	}

	public List<Ref> getAllBranches () throws GitAPIException
	{
		return m_git.branchList ().setListMode (ListMode.ALL).call ();
	}

	public List<Ref> getTags () throws GitAPIException
	{
		return m_git.tagList ().call ();
	}

	/**
	 * @return	the commit a ref points to.  An annotated tag is resolved to the
	 *			commit it tags.
	 */
	private ObjectId getTargetId (Ref ref)
	{
		try
		{
			Ref peeled = ref.isPeeled () ? ref : m_repo.getRefDatabase ().peel (ref);
			ObjectId id = peeled.getPeeledObjectId ();
			return id != null ? id : peeled.getObjectId ();
		}
		catch (IOException ex)
		{
			return ref.getObjectId ();
		}
	}

	private static void add (Map<ObjectId, List<Ref>> map, ObjectId id, Ref ref)
	{
		if (id == null)
			return;
		List<Ref> list = map.get (id);
		if (list == null)
		{
			list = new ArrayList<Ref> (1);
			map.put (id, list);
		}
		list.add (ref);
	}

	/**
	 * @return	the tags of each commit.  Annotated tags are listed under the
	 *			commit they tag.
	 */
	public synchronized Map<ObjectId, List<Ref>> getTagMap () throws GitAPIException
	{
		if (m_tagMap == null)
		{
			HashMap<ObjectId, List<Ref>> map = new HashMap<ObjectId, List<Ref>> ();
			for (Ref ref : getTags ())
				add (map, getTargetId (ref), ref);
			m_tagMap = map;
		}
		return m_tagMap;
	}

	/**
	 * @return	the local and remote branches of each commit.  Symbolic refs
	 *			such as origin/HEAD are not included.
	 */
	public synchronized Map<ObjectId, List<Ref>> getBranchMap () throws GitAPIException
	{
		if (m_branchMap == null)
		{
			HashMap<ObjectId, List<Ref>> map = new HashMap<ObjectId, List<Ref>> ();
			for (Ref ref : getAllBranches ())
			{
				if (ref.isSymbolic ())
					continue;
				add (map, ref.getObjectId (), ref);
			}
			m_branchMap = map;
		}
		return m_branchMap;
	}

	/**
	 * @return	the full name of the checked-out branch (e.g.
	 *			"refs/heads/master"), or null if HEAD is detached.
	 */
	public String getCurrentBranch ()
	{
		try
		{
			String name = m_repo.getFullBranch ();
			return name != null && name.startsWith (Constants.R_HEADS) ? name : null;
		}
		catch (IOException ex)
		{
			return null;
		}
	}

	/**
	 * Finds the default branch of the remote repository, which a clone
	 * records as the symbolic ref refs/remotes/&lt;remote&gt;/HEAD.  "origin" is
	 * checked first, then the other remotes in name order.
	 *
	 * @return	the branch name without the remote (e.g. "main"), or null if
	 *			no remote records its default branch.
	 */
	public String getRemoteDefaultBranch ()
	{
		ArrayList<String> remotes = new ArrayList<String> (new TreeSet<String> (m_repo.getRemoteNames ()));
		if (remotes.remove (Constants.DEFAULT_REMOTE_NAME))
		{
			remotes.add (0, Constants.DEFAULT_REMOTE_NAME);
		}
		for (String remote : remotes)
		{
			String prefix = Constants.R_REMOTES + remote + "/";
			try
			{
				Ref ref = m_repo.exactRef (prefix + Constants.HEAD);
				if (ref != null && ref.isSymbolic ())
				{
					String target = ref.getTarget ().getName ();
					if (target.startsWith (prefix) && target.length () > prefix.length ())
					{
						return target.substring (prefix.length ());
					}
				}
			}
			catch (IOException ex)
			{
			}
		}
		return null;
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

	/**
	 * Closes the repository.  A repository made by {@link #cloneUrl} also
	 * deletes its temporary copy.
	 */
	@Override
	public void close () throws Exception
	{
		m_repo.close ();
		if (m_tempDir != null)
		{
			deleteRecursively (m_tempDir);
		}
	}

	private static void deleteRecursively (File file)
	{
		File[] children = file.listFiles ();
		if (children != null)
		{
			for (File child : children)
			{
				deleteRecursively (child);
			}
		}
		if (!file.delete () && file.exists ())
		{
			Debug.println ("Unable to delete " + file.getPath ());
		}
	}

	/**
	 * Receives the progress of {@link #cloneUrl}.  The clone can be cancelled
	 * from another thread.
	 */
	public static class CloneMonitor implements ProgressMonitor
	{
		private volatile boolean m_cancelled;
		private volatile String m_task = Messages.get ("task.cloning");

		/** Asks the clone to stop at its next check. */
		public void cancel ()
		{
			m_cancelled = true;
		}

		@Override
		public void start (int totalTasks)
		{
		}

		@Override
		public void beginTask (String title, int totalWork)
		{
			m_task = title;
		}

		@Override
		public void update (int completed)
		{
		}

		@Override
		public void endTask ()
		{
		}

		@Override
		public boolean isCancelled ()
		{
			return m_cancelled;
		}


		/** @return the name of the step being done. */
		public String getTask ()
		{
			return m_task;
		}
	}

	/**
	 * Clones a repository, with all its branches and tags but no working
	 * tree, into a new temporary directory.  The copy is deleted when the
	 * returned repository is closed.  This is the only method, besides
	 * {@link #fetchAll(int)}, that accesses the network.  It may be slow, so
	 * call it from a background thread.
	 *
	 * @param	url
	 *			the URL or local path of the repository to clone.
	 * @param	monitor
	 *			receives the progress and can cancel the clone.
	 * @return	the cloned repository.
	 * @throws	IOException
	 *			if the temporary directory cannot be created.
	 * @throws	GitAPIException
	 *			if the clone fails or is cancelled.  The temporary directory
	 *			is deleted.
	 */
	public static GitRepo cloneUrl (String url, CloneMonitor monitor) throws IOException, GitAPIException
	{
		File tempDir = Files.createTempDirectory ("jgvt-clone-").toFile ();
		try
		{
			Git git = Git.cloneRepository ()
						.setURI (url)
						.setDirectory (tempDir)
						.setCloneAllBranches (true)
						.setNoCheckout (true)
						.setProgressMonitor (monitor)
						.call ();
			// without a checkout, the local branch of HEAD is not created
			Repository repo = git.getRepository ();
			Ref head = repo.exactRef (Constants.HEAD);
			if (head != null && head.isSymbolic ())
			{
				String headRef = head.getTarget ().getName ();
				String remoteRef = Constants.R_REMOTES + Constants.DEFAULT_REMOTE_NAME + "/" + Repository.shortenRefName (headRef);
				if (repo.exactRef (headRef) == null && repo.exactRef (remoteRef) != null)
				{
					git.branchCreate ().setName (Repository.shortenRefName (headRef)).setStartPoint (remoteRef).call ();
				}
			}
			git.close ();
			return new GitRepo (tempDir, tempDir, url);
		}
		catch (IOException | GitAPIException | RuntimeException ex)
		{
			deleteRecursively (tempDir);
			throw ex;
		}
	}

	/**
	 * @return	true if this repository is a temporary copy made by
	 *			{@link #cloneUrl}.
	 */
	public boolean isTemporary ()
	{
		return m_tempDir != null;
	}

	/**
	 * @return	the URL the repository was cloned from, or null for a repository
	 *			opened from disk.
	 */
	public String getSourceUrl ()
	{
		return m_sourceUrl;
	}

	/**
	 * @return	the URL the repository was cloned from, or its root
	 *			directory for a repository opened from disk.
	 */
	public String getDisplayName ()
	{
		return m_sourceUrl != null ? m_sourceUrl : m_root.getAbsolutePath ();
	}
}
