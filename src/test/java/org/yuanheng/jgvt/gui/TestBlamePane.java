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

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.Blame;

/**
 * Paints the blame view of a file, to check that the drawing works.
 *
 * @author	Heng Yuan
 */
public class TestBlamePane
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
	public void testPaintsLines () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-blamepane-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			Repository repo = git.getRepository ();
			File f = new File (repo.getWorkTree (), "f.txt");
			Files.write (f.toPath (), "a\nb\nc\n".getBytes (StandardCharsets.UTF_8));
			git.add ().addFilepattern ("f.txt").call ();
			RevCommit c1 = git.commit ().setMessage ("one")
				.setAuthor ("Alice", "alice@example.com").setCommitter ("Alice", "alice@example.com").call ();

			Blame blame = Blame.load (repo, c1, "f.txt");
			List<Blame.Line> lines = blame.getLines ();
			Assert.assertEquals (3, lines.size ());

			BlamePane pane = new BlamePane (new BlamePane.Listener ()
			{
				@Override
				public void hashClicked (RevCommit commit)
				{
				}

				@Override
				public void lineDoubleClicked (RevCommit commit)
				{
				}

				@Override
				public void arrowClicked (Blame.Line line, int row)
				{
				}
			});
			pane.setSize (400, 200);
			pane.setLines (lines);
			pane.setSelectedCommit (c1.getId ());
			Dimension size = pane.getPreferredSize ();
			Assert.assertTrue (size.height >= lines.size ());

			// painting the whole view and a part of it must not fail
			BufferedImage image = new BufferedImage (400, 200, BufferedImage.TYPE_INT_ARGB);
			pane.paint (image.createGraphics ());
			pane.scrollToRow (2);
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
