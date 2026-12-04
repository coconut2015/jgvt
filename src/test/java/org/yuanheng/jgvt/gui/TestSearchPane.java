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
package org.yuanheng.jgvt.gui;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;

/**
 * Tests the text copied from the Search commits table.
 *
 * @author	Heng Yuan
 */
public class TestSearchPane
{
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
	public void testFormatRow () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-search-copy-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File file = new File (git.getRepository ().getWorkTree (), "a.txt");
			Files.write (file.toPath (), "a\n".getBytes (StandardCharsets.UTF_8));
			git.add ().addFilepattern (".").call ();
			RevCommit commit = git.commit ().setMessage ("Fix the tag search error")
				.setAuthor ("Alice", "alice@example.com").setCommitter ("Bob", "bob@example.com").call ();

			DateFormat format = new SimpleDateFormat ("yyyy-MM-dd", Locale.ROOT);
			String line = SearchPane.formatRow (commit, 6, format);
			String hash = commit.abbreviate (6).name ();
			Assert.assertEquals (6, hash.length ());
			Assert.assertTrue (line, line.startsWith (hash + " | "));
			Assert.assertTrue (line, line.endsWith (" | Alice | Fix the tag search error"));
			Assert.assertTrue (line, line.contains (" | " + format.format (commit.getCommitterIdent ().getWhen ()) + " | "));
			Assert.assertEquals (-1, line.indexOf ('\n'));
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
