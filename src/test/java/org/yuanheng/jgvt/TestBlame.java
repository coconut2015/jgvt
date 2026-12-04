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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;

/**
 * Tests the blame of a file made with JGit.
 *
 * @author	Heng Yuan
 */
public class TestBlame
{
	private static void write (File file, byte[] data) throws Exception
	{
		Files.write (file.toPath (), data);
	}

	private static RevCommit commit (Git git, String message, String author) throws Exception
	{
		return git.commit ().setMessage (message)
			.setAuthor (author, author.toLowerCase () + "@example.com")
			.setCommitter (author, author.toLowerCase () + "@example.com").call ();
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

	@Test
	public void testLinesAndSources () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-blame-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			Repository repo = git.getRepository ();
			File f = new File (repo.getWorkTree (), "f.txt");

			write (f, "a\nb\nc\n".getBytes (StandardCharsets.UTF_8));
			git.add ().addFilepattern ("f.txt").call ();
			RevCommit c1 = commit (git, "one", "Alice");

			// b is changed, and x and y are added after c
			write (f, "a\nB\nc\nx\ny\n".getBytes (StandardCharsets.UTF_8));
			git.add ().addFilepattern ("f.txt").call ();
			RevCommit c2 = commit (git, "two", "Bob");

			Blame blame = Blame.load (repo, c2, "f.txt");
			Assert.assertNull (blame.getMessage ());
			List<Blame.Line> lines = blame.getLines ();
			Assert.assertEquals (5, lines.size ());

			Assert.assertEquals ("a", lines.get (0).getText ());
			Assert.assertEquals (c1.getId (), lines.get (0).getCommit ().getId ());
			Assert.assertEquals (0, lines.get (0).getSourceLine ());

			Assert.assertEquals ("B", lines.get (1).getText ());
			Assert.assertEquals (c2.getId (), lines.get (1).getCommit ().getId ());
			Assert.assertEquals (1, lines.get (1).getSourceLine ());

			Assert.assertEquals ("c", lines.get (2).getText ());
			Assert.assertEquals (c1.getId (), lines.get (2).getCommit ().getId ());
			Assert.assertEquals (2, lines.get (2).getSourceLine ());

			// x and y come from the same commit: only x starts the run
			Assert.assertEquals ("x", lines.get (3).getText ());
			Assert.assertEquals (3, lines.get (3).getSourceLine ());
			Assert.assertEquals ("f.txt", lines.get (3).getSourcePath ());
			Assert.assertTrue (lines.get (3).isFirstOfRun ());
			Assert.assertEquals ("y", lines.get (4).getText ());
			Assert.assertEquals (4, lines.get (4).getSourceLine ());
			Assert.assertFalse (lines.get (4).isFirstOfRun ());

			Assert.assertTrue (lines.get (0).isFirstOfRun ());
			Assert.assertTrue (lines.get (1).isFirstOfRun ());
			Assert.assertTrue (lines.get (2).isFirstOfRun ());
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testMissingAndBinaryFiles () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-blame-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			Repository repo = git.getRepository ();
			write (new File (repo.getWorkTree (), "text.txt"), "a\n".getBytes (StandardCharsets.UTF_8));
			write (new File (repo.getWorkTree (), "bin.dat"), new byte[] { 0, 1, 2 });
			git.add ().addFilepattern (".").call ();
			RevCommit c1 = commit (git, "one", "Alice");

			Blame missing = Blame.load (repo, c1, "none.txt");
			Assert.assertNotNull (missing.getMessage ());
			Assert.assertTrue (missing.getLines ().isEmpty ());

			Blame binary = Blame.load (repo, c1, "bin.dat");
			Assert.assertEquals ("The file is binary.", binary.getMessage ());
			Assert.assertTrue (binary.getLines ().isEmpty ());
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
