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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.GitRepo;

/**
 * Tests that the tree view lists every file of a commit, nested directories
 * included.
 *
 * @author	Heng Yuan
 */
public class TestChangeTreeFiles
{
	private static void write (File file, String text) throws Exception
	{
		file.getParentFile ().mkdirs ();
		Files.write (file.toPath (), text.getBytes (StandardCharsets.UTF_8));
	}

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

	/** adds the names of the nodes below node, directories and files alike. */
	private static void collect (ChangeTreeNode node, List<String> names)
	{
		for (int i = 0; i < node.getChildCount (); ++i)
		{
			ChangeTreeNode child = (ChangeTreeNode) node.getChildAt (i);
			names.add (child.toString ());
			collect (child, names);
		}
	}

	private static void commit (Git git, String message) throws Exception
	{
		git.commit ().setMessage (message)
			.setAuthor ("Test", "test@example.com").setCommitter ("Test", "test@example.com").call ();
	}

	/** @return	the first node below node with the name, or null. */
	private static ChangeTreeNode find (ChangeTreeNode node, String name)
	{
		for (int i = 0; i < node.getChildCount (); ++i)
		{
			ChangeTreeNode child = (ChangeTreeNode) node.getChildAt (i);
			if (name.equals (child.toString ()))
				return child;
			ChangeTreeNode found = find (child, name);
			if (found != null)
				return found;
		}
		return null;
	}

	@Test
	public void testChangedFileCounts () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-tree-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File work = git.getRepository ().getWorkTree ();
			write (new File (work, "a.txt"), "a\n");
			write (new File (work, "b.txt"), "b\n");
			git.add ().addFilepattern (".").call ();
			commit (git, "one");

			// a.txt: one line deleted, two lines added
			write (new File (work, "a.txt"), "x\ny\n");
			git.add ().addFilepattern ("a.txt").call ();
			commit (git, "two");
		}
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			RevCommit two = null;
			for (RevCommit c : gitRepo.getCommitLogs (null))
			{
				if ("two".equals (c.getShortMessage ()))
					two = c;
			}
			Assert.assertNotNull (two);

			ChangeTree tree = new ChangeTree (new ChangeTreeFiles ());
			tree.setTree (gitRepo.getRepo (), two, gitRepo.getChanges (two));
			ChangeTreeNode root = (ChangeTreeNode) tree.getTreeTableModel ().getRoot ();

			ChangeTreeNode a = find (root, "a.txt");
			Assert.assertEquals (Integer.valueOf (2), a.getAdded ());
			Assert.assertEquals (Integer.valueOf (-1), a.getDeleted ());

			// an unchanged file has no counts
			ChangeTreeNode b = find (root, "b.txt");
			Assert.assertNull (b.getAdded ());
			Assert.assertNull (b.getDeleted ());
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testListsEveryFile () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-tree-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File work = git.getRepository ().getWorkTree ();
			write (new File (work, "a.txt"), "a\n");
			write (new File (work, "dir/b.txt"), "b\n");
			write (new File (work, "dir/sub/c.txt"), "c\n");
			git.add ().addFilepattern (".").call ();
			git.commit ().setMessage ("one")
				.setAuthor ("Test", "test@example.com").setCommitter ("Test", "test@example.com").call ();

			RevCommit commit;
			try (RevWalk walk = new RevWalk (git.getRepository ()))
			{
				commit = walk.parseCommit (git.getRepository ().resolve ("HEAD"));
			}

			ChangeTree tree = new ChangeTree (new ChangeTreeFiles ());
			tree.setTree (git.getRepository (), commit, Collections.emptyList ());

			ChangeTreeNode root = (ChangeTreeNode) tree.getTreeTableModel ().getRoot ();
			// the root is labeled with the commit
			Assert.assertFalse (root.toString ().isEmpty ());
			Assert.assertTrue (commit.getId ().getName ().startsWith (root.toString ()));
			List<String> names = new ArrayList<String> ();
			collect (root, names);
			Assert.assertEquals (Arrays.asList ("a.txt", "dir", "b.txt", "sub", "c.txt"), names);

			// the first file is selected, and the top level directories are expanded
			Assert.assertEquals ("a.txt", tree.getSelectedNode ().toString ());
			Assert.assertTrue (tree.getTree ().getRowCount () >= 4);
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
