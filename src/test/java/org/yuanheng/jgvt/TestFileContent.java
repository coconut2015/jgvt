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
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffEntry.ChangeType;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;

/**
 * Tests the content of changed files, which the tree view shows.
 *
 * @author	Heng Yuan
 */
public class TestFileContent
{
	private static final byte[] BINARY = { 0, 1, 2, 3 };

	/**
	 * Creates two commits, oldest first:
	 * <pre>
	 * one: text.txt (CRLF), bin.dat (binary), gone.txt
	 * two: text.txt changed, bin.dat deleted, gone.txt deleted, img.bin added
	 * </pre>
	 */
	private static File createRepo () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-content-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File work = git.getRepository ().getWorkTree ();
			write (new File (work, "text.txt"), "hello\r\nworld\n");
			write (new File (work, "gone.txt"), "bye\n");
			Files.write (new File (work, "bin.dat").toPath (), BINARY);
			git.add ().addFilepattern (".").call ();
			git.commit ().setMessage ("one").call ();

			write (new File (work, "text.txt"), "hello again\n");
			Files.write (new File (work, "img.bin").toPath (), new byte[] { 5, 0, 7 });
			git.add ().addFilepattern ("text.txt").addFilepattern ("img.bin").call ();
			git.rm ().addFilepattern ("gone.txt").addFilepattern ("bin.dat").call ();
			git.commit ().setMessage ("two").call ();
		}
		return dir;
	}

	private static void write (File file, String text) throws Exception
	{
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

	private static DiffEntry find (List<ChangeInfo> changes, String path)
	{
		for (ChangeInfo info : changes)
		{
			DiffEntry entry = info.getDiffEntry ();
			if (path.equals (entry.getNewPath ()) || path.equals (entry.getOldPath ()))
				return entry;
		}
		Assert.fail ("no change for " + path);
		return null;
	}

	private static RevCommit commit (GitRepo gitRepo, String message) throws Exception
	{
		for (RevCommit c : gitRepo.getCommitLogs (null))
		{
			if (message.equals (c.getShortMessage ()))
				return c;
		}
		Assert.fail ("no commit " + message);
		return null;
	}

	@Test
	public void testTextAndDeletedAndAdded () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			List<ChangeInfo> changes = gitRepo.getChanges (commit (gitRepo, "two"));

			// a modified text file shows the new side
			FileContent text = FileContent.load (gitRepo.getRepo (), find (changes, "text.txt"));
			Assert.assertFalse (text.isBinary ());
			Assert.assertEquals ("hello again\n", text.getText ());
			Assert.assertEquals (ChangeType.MODIFY, text.getChangeType ());

			// a deleted text file shows the content before the deletion
			FileContent gone = FileContent.load (gitRepo.getRepo (), find (changes, "gone.txt"));
			Assert.assertTrue (gone.isDeleted ());
			Assert.assertEquals ("bye\n", gone.getText ());
			Assert.assertEquals (-1, gone.getNewSize ());
			Assert.assertEquals (4, gone.getOldSize ());

			// an added binary file has no text and only the new size
			FileContent img = FileContent.load (gitRepo.getRepo (), find (changes, "img.bin"));
			Assert.assertTrue (img.isBinary ());
			Assert.assertNull (img.getText ());
			Assert.assertEquals (-1, img.getOldSize ());
			Assert.assertEquals (3, img.getNewSize ());
			Assert.assertNotNull (img.getNewId ());
			Assert.assertNull (img.getOldId ());

			// a deleted binary file keeps its old size
			FileContent bin = FileContent.load (gitRepo.getRepo (), find (changes, "bin.dat"));
			Assert.assertTrue (bin.isBinary ());
			Assert.assertEquals (4, bin.getOldSize ());
			Assert.assertEquals (-1, bin.getNewSize ());

			String html = CommitUtils.getBinaryComment (bin);
			Assert.assertTrue (html, html.contains ("bin.dat"));
			Assert.assertTrue (html, html.contains ("4 bytes"));
			Assert.assertTrue (html, html.contains ("Size after"));
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testBlobOfCommitTree () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			Repository repo = gitRepo.getRepo ();
			int regular = FileMode.REGULAR_FILE.getBits ();

			// a file of the commit tree has no change type
			FileContent text = FileContent.loadBlob (repo, "text.txt", repo.resolve ("HEAD:text.txt"), regular);
			Assert.assertNull (text.getChangeType ());
			Assert.assertEquals ("hello again\n", text.getText ());
			Assert.assertEquals (regular, text.getNewMode ());

			FileContent img = FileContent.loadBlob (repo, "img.bin", repo.resolve ("HEAD:img.bin"), regular);
			Assert.assertTrue (img.isBinary ());
			Assert.assertEquals (3, img.getNewSize ());
			String html = CommitUtils.getBinaryComment (img);
			Assert.assertTrue (html, html.contains ("img.bin"));
			Assert.assertFalse (html, html.contains ("<td class=\"subject\">Change</td>"));
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testCrLfIsShownAsLf () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			List<ChangeInfo> changes = gitRepo.getChanges (commit (gitRepo, "one"));
			FileContent content = FileContent.load (gitRepo.getRepo (), find (changes, "text.txt"));
			Assert.assertEquals ("hello\nworld\n", content.getText ());
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
