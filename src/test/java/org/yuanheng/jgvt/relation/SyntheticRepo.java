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

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.TimeZone;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.MergeCommand;
import org.eclipse.jgit.lib.CommitBuilder;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectInserter;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.RefUpdate;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.yuanheng.jgvt.GitRepo;

/**
 * Builds small git repositories for tests.  Each commit gets a distinct,
 * increasing timestamp so that date ordering is deterministic.
 *
 * @author Heng Yuan
 */
public class SyntheticRepo implements AutoCloseable
{
	private final File m_dir;
	private final Git m_git;
	private final HashMap<String, RevCommit> m_commits = new HashMap<String, RevCommit> ();
	private long m_time = 1500000000000L;

	public SyntheticRepo (File dir) throws Exception
	{
		m_dir = dir;
		m_git = Git.init ().setDirectory (dir).call ();
	}

	private PersonIdent nextIdent ()
	{
		m_time += 60000;
		return new PersonIdent ("test", "test@example.com", new Date (m_time), TimeZone.getTimeZone ("UTC"));
	}

	/**
	 * Creates a commit on the current branch that adds a file named after
	 * the commit.
	 */
	public RevCommit commit (String name) throws Exception
	{
		return commit (name, "f_" + name);
	}

	/**
	 * Creates a commit on the current branch that writes the commit name to
	 * the specified file.
	 */
	public RevCommit commit (String name, String fileName) throws Exception
	{
		File file = new File (m_dir, fileName);
		try (FileWriter writer = new FileWriter (file))
		{
			writer.write (name);
		}
		m_git.add ().addFilepattern (file.getName ()).call ();
		PersonIdent ident = nextIdent ();
		RevCommit commit = m_git.commit ().setMessage (name).setAuthor (ident).setCommitter (ident).call ();
		m_commits.put (name, commit);
		return commit;
	}

	/** Creates a branch at the current HEAD. */
	public void branch (String branch) throws Exception
	{
		m_git.branchCreate ().setName (branch).call ();
	}

	public void checkout (String branch) throws Exception
	{
		m_git.checkout ().setName (branch).call ();
	}

	/**
	 * Merges a branch into the current branch with a merge commit.  The
	 * current branch becomes parent 0 and the merged branch parent 1.
	 */
	public RevCommit merge (String branch, String name) throws Exception
	{
		m_git.merge ()
			 .include (m_git.getRepository ().resolve (branch))
			 .setFastForward (MergeCommand.FastForwardMode.NO_FF)
			 .setCommit (false)
			 .call ();
		PersonIdent ident = nextIdent ();
		RevCommit commit = m_git.commit ().setMessage (name).setAuthor (ident).setCommitter (ident).call ();
		m_commits.put (name, commit);
		return commit;
	}

	/**
	 * Creates an octopus merge on the current branch: parent 0 is the
	 * current HEAD, followed by the tips of the specified branches in order.
	 * The commit keeps HEAD's tree since only the history matters here.
	 */
	public RevCommit octopus (String name, String... branches) throws Exception
	{
		Repository repo = m_git.getRepository ();
		ObjectId head = repo.resolve (Constants.HEAD);
		ObjectId[] parents = new ObjectId[branches.length + 1];
		parents[0] = head;
		for (int i = 0; i < branches.length; ++i)
			parents[i + 1] = repo.resolve (branches[i]);

		RevCommit commit;
		try (RevWalk walk = new RevWalk (repo);
			 ObjectInserter inserter = repo.newObjectInserter ())
		{
			CommitBuilder builder = new CommitBuilder ();
			builder.setTreeId (walk.parseCommit (head).getTree ());
			builder.setParentIds (parents);
			PersonIdent ident = nextIdent ();
			builder.setAuthor (ident);
			builder.setCommitter (ident);
			builder.setMessage (name);
			ObjectId id = inserter.insert (builder);
			inserter.flush ();
			commit = walk.parseCommit (id);
		}
		RefUpdate update = repo.updateRef (repo.getFullBranch ());
		update.setNewObjectId (commit);
		update.forceUpdate ();
		m_commits.put (name, commit);
		return commit;
	}

	/**
	 * Modifies a tracked file, adds an untracked file, and stashes both
	 * with git stash -u.  The stash commit has three parents.
	 */
	public RevCommit stashWithUntracked () throws Exception
	{
		File tracked = null;
		for (File f : m_dir.listFiles ())
		{
			if (f.isFile ())
			{
				tracked = f;
				break;
			}
		}
		try (FileWriter writer = new FileWriter (tracked, true))
		{
			writer.write ("changed");
		}
		try (FileWriter writer = new FileWriter (new File (m_dir, "untracked.txt")))
		{
			writer.write ("untracked");
		}
		return m_git.stashCreate ().setIncludeUntracked (true).call ();
	}

	/**
	 * @return	true if the tip of branch a is an ancestor of (or the same as)
	 *			the tip of branch b.
	 */
	public boolean isAncestor (String a, String b) throws Exception
	{
		Repository repo = m_git.getRepository ();
		try (RevWalk walk = new RevWalk (repo))
		{
			return walk.isMergedInto (walk.parseCommit (repo.resolve (a)), walk.parseCommit (repo.resolve (b)));
		}
	}

	public void renameBranch (String oldName, String newName) throws Exception
	{
		m_git.branchRename ().setOldName (oldName).setNewName (newName).call ();
	}

	public RevCommit get (String name)
	{
		return m_commits.get (name);
	}

	public File getDir ()
	{
		return m_dir;
	}

	public GitRepo openGitRepo () throws IOException
	{
		return new GitRepo (m_dir);
	}

	/**
	 * Builds a relation tree with the full discovery and layout, like the
	 * application does.
	 */
	public RelationTree generateTree (RelationEditList editList, List<String> importantBranches, String path) throws Exception
	{
		GitRepo gitRepo = openGitRepo ();
		try
		{
			// use the same commit logs as the application
			Iterable<RevCommit> logs = gitRepo.getCommitLogs (path == null ? null : new File (m_dir, path));
			return new RelationTreeFactory (gitRepo, importantBranches).generateTree (logs, editList, new BranchLog ());
		}
		finally
		{
			gitRepo.close ();
		}
	}

	/**
	 * Builds a relation tree with only the nodes and their parent / child
	 * links, without branch discovery.
	 */
	public RelationTree buildNodesOnly () throws Exception
	{
		GitRepo gitRepo = openGitRepo ();
		try
		{
			RelationTree tree = new RelationTree ();
			tree.addNodes (gitRepo.getGit ().log ().all ().call (), gitRepo);
			return tree;
		}
		finally
		{
			gitRepo.close ();
		}
	}

	public RelationNode node (RelationTree tree, String name)
	{
		return tree.getNode (get (name));
	}

	@Override
	public void close ()
	{
		m_git.close ();
	}
}
