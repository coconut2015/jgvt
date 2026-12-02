/*
 * Copyright (c) 2019 Heng Yuan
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
import java.nio.file.Files;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.LogCommand;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

/**
 * @author Heng Yuan
 */
public class TestGitRepo
{
	@Test
	public void testGetRoot () throws Exception
	{
		// No exceptions should be thrown
		GitRepo gitRepo = new GitRepo ();
		Assert.assertEquals ("jgvt", gitRepo.getRoot ().getName ());
		gitRepo.close ();
	}

	@Test
	public void testGetRepo () throws Exception
	{
		// No exceptions should be thrown
		GitRepo gitRepo = new GitRepo ();
		Repository repo = gitRepo.getRepo ();
		Assert.assertEquals ("master", repo.getBranch ());
		gitRepo.close ();
	}

	@Test
	public void testNonRepoDirectory () throws Exception
	{
		// the working directory is a repo, but it must not be used instead
		File dir = Files.createTempDirectory ("jgvt-norepo-").toFile ();
		try
		{
			try
			{
				new GitRepo (dir);
				Assert.fail ("a directory outside any repo was opened");
			}
			catch (java.io.IOException ex)
			{
				// expected
			}
		}
		finally
		{
			deleteTree (dir);
		}
	}

	private static void deleteTree (File file)
	{
		File[] children = file.listFiles ();
		if (children != null)
		{
			for (File child : children)
			{
				deleteTree (child);
			}
		}
		file.delete ();
	}

	@Test
	public void testCloneUrl () throws Exception
	{
		File src = Files.createTempDirectory ("jgvt-src-").toFile ();
		try
		{
			try (Git git = Git.init ().setDirectory (src).call ())
			{
				Files.write (new File (src, "a.txt").toPath (), "hello".getBytes ("UTF-8"));
				git.add ().addFilepattern ("a.txt").call ();
				git.commit ().setMessage ("first").setAuthor ("jgvt test", "test@example.com").call ();
				git.branchCreate ().setName ("topic").call ();
			}

			GitRepo clone = GitRepo.cloneUrl (src.getAbsolutePath (), new GitRepo.CloneMonitor ());
			Assert.assertTrue (clone.isTemporary ());
			Assert.assertEquals (src.getAbsolutePath (), clone.getDisplayName ());
			Assert.assertNotNull (clone.getHead ());

			// remote branches are kept as metadata
			boolean foundTopic = false;
			for (org.eclipse.jgit.lib.Ref ref : clone.getAllBranches ())
			{
				if (ref.getName ().equals ("refs/remotes/origin/topic"))
					foundTopic = true;
			}
			Assert.assertTrue (foundTopic);

			File tempRoot = clone.getRoot ();
			Assert.assertTrue (tempRoot.isDirectory ());
			clone.close ();
			Assert.assertFalse (tempRoot.exists ());
		}
		finally
		{
			deleteTree (src);
		}
	}

	private void printRevCommit (RevCommit c)
	{
//		PersonIdent authorIdent = c.getAuthorIdent();
		java.util.Date d = new java.util.Date (c.getCommitTime () * 1000L);

		System.out.print ("name: " + c.getName ());
    	System.out.println (", time: " + d);
	}

	@Test
	public void testLog () throws Exception
	{
		// needs the sibling repository (see SENSITIVE.md)
		File sibling = new File ("../jaqy");
		Assume.assumeTrue (sibling.isDirectory ());
		GitRepo gitRepo = new GitRepo (sibling);
		LogCommand log = gitRepo.getGit ().log ();

	    for (RevCommit c : log.call ())
		{
	    	printRevCommit (c);
	    	System.out.println ("name: " + c.getName ());
	    	int parentCount = c.getParentCount ();
	    	for (int i = 0; i < parentCount; ++i)
	    	{
	    		RevCommit p = c.getParent (i);
		    	System.out.print ("parent: ");
		    	printRevCommit (p);
	    	}
		}
		gitRepo.close ();
	}
}
