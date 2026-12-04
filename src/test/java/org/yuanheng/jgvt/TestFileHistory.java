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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.merge.MergeStrategy;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.relation.ProgressListener;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * The commits that changed a file, as shown when a file is selected.
 *
 * @author	Heng Yuan
 */
public class TestFileHistory
{
	private static final String WANTED = "sub/dir/wanted.txt";

	private static void deleteTree (File file)
	{
		File[] children = file.listFiles ();
		if (children != null)
		{
			for (File child : children)
				deleteTree (child);
		}
		file.delete ();
	}

	private static void write (File file, String text) throws IOException
	{
		file.getParentFile ().mkdirs ();
		Files.write (file.toPath (), text.getBytes (StandardCharsets.UTF_8));
	}

	private static RevCommit commitAll (Git git, String message) throws Exception
	{
		git.add ().addFilepattern (".").call ();
		return git.commit ().setMessage (message)
			.setAuthor ("Alice", "alice@example.com").setCommitter ("Alice", "alice@example.com").call ();
	}

	/** @return	the commits of the repository, newest first. */
	private static List<RevCommit> allCommits (Git git, ObjectId head) throws Exception
	{
		List<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RevCommit c : git.log ().add (head).call ())
			commits.add (c);
		return commits;
	}

	private static Set<ObjectId> set (ObjectId... ids)
	{
		Set<ObjectId> set = new HashSet<ObjectId> ();
		Collections.addAll (set, ids);
		return set;
	}

	/**
	 * c0 changes the file, y changes another file, a and b change the file on
	 * two branches from y, and the merge is made with the given strategy.
	 *
	 * @return	c0, y, a, b, and the merge.
	 */
	private static ObjectId[] buildFork (Git git, MergeStrategy strategy) throws Exception
	{
		File wanted = new File (git.getRepository ().getWorkTree (), WANTED);
		File other = new File (git.getRepository ().getWorkTree (), "other.txt");

		write (wanted, "a\nb\nc\n");
		write (other, "x\n");
		RevCommit c0 = commitAll (git, "c0");

		write (other, "y\n");
		RevCommit y = commitAll (git, "y");

		write (wanted, "A\nb\nc\n");
		RevCommit a = commitAll (git, "a");

		git.checkout ().setCreateBranch (true).setName ("feature").setStartPoint (y.getName ()).call ();
		write (wanted, "a\nb\nC\n");
		RevCommit b = commitAll (git, "b");

		git.checkout ().setName ("master").call ();
		if (strategy == null)
		{
			git.merge ().include (git.getRepository ().resolve ("feature")).call ();
		}
		else
		{
			git.merge ().include (git.getRepository ().resolve ("feature")).setStrategy (strategy).call ();
		}
		ObjectId merge = git.getRepository ().resolve ("HEAD");
		return new ObjectId[] { c0, y, a, b, merge };
	}

	@Test
	public void testFirstChangeInEachPart () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filehistory-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File readme = new File (git.getRepository ().getWorkTree (), "README.md");
			write (readme, "one\n");
			RevCommit first = commitAll (git, "master 1");
			write (readme, "two\n");
			commitAll (git, "master 2");

			// gh-pages has no parent in common with master
			git.checkout ().setOrphan (true).setName ("gh-pages").call ();
			write (readme, "page\n");
			RevCommit page = commitAll (git, "pages 1");

			List<RevCommit> commits = new ArrayList<RevCommit> ();
			for (RevCommit c : git.log ().all ().call ())
				commits.add (c);
			GitRepo repo = new GitRepo (dir);
			Set<ObjectId> changed = repo.getFileChanges (readme, commits);
			RelationTree tree = new RelationTree ();
			tree.addNodes (commits, repo, ProgressListener.NONE);

			// one first change in each part: the oldest change of master and of gh-pages
			Assert.assertEquals (set (first.getId (), page.getId ()), Controller.findFirstChanges (tree, changed));
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testChangesOfChain () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filehistory-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File wanted = new File (git.getRepository ().getWorkTree (), WANTED);
			File other = new File (git.getRepository ().getWorkTree (), "other.txt");
			write (wanted, "one\n");
			write (other, "x\n");
			RevCommit first = commitAll (git, "first");
			write (other, "y\n");
			RevCommit middle1 = commitAll (git, "other 1");
			write (other, "z\n");
			RevCommit middle2 = commitAll (git, "other 2");
			write (wanted, "two\n");
			RevCommit second = commitAll (git, "second");

			Set<ObjectId> changed = new GitRepo (dir).getFileChanges (wanted, allCommits (git, second.getId ()));
			Assert.assertEquals (set (first.getId (), second.getId ()), changed);
			Assert.assertFalse (changed.contains (middle1.getId ()));
			Assert.assertFalse (changed.contains (middle2.getId ()));
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testForkChanges () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filehistory-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			ObjectId[] c = buildFork (git, null);
			ObjectId c0 = c[0], y = c[1], a = c[2], b = c[3], merge = c[4];
			GitRepo repo = new GitRepo (dir);
			File wanted = new File (dir, WANTED);
			Set<ObjectId> changed = repo.getFileChanges (wanted, allCommits (git, merge));

			// the fork y does not change the file; the merge changes it
			Assert.assertEquals (set (c0, a, b, merge), changed);
			Assert.assertFalse (changed.contains (y));
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testMergeThatKeepsOneSideIsNotAChange () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filehistory-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			// the merge takes the file of a, so it is the same as a's version
			ObjectId[] c = buildFork (git, MergeStrategy.OURS);
			ObjectId c0 = c[0], y = c[1], a = c[2], b = c[3], merge = c[4];
			GitRepo repo = new GitRepo (dir);
			File wanted = new File (dir, WANTED);
			Set<ObjectId> changed = repo.getFileChanges (wanted, allCommits (git, merge));

			Assert.assertEquals (set (c0, a, b), changed);
			Assert.assertFalse (changed.contains (merge));
			Assert.assertFalse (changed.contains (y));
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
