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
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * Tests that text from the repository (file contents, commit messages,
 * names, paths) is shown as text and not interpreted as HTML.
 *
 * @author Heng Yuan
 */
public class TestHtmlEscaping
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private static void write (File file, String content) throws Exception
	{
		try (FileOutputStream os = new FileOutputStream (file))
		{
			os.write (content.getBytes (StandardCharsets.UTF_8));
		}
	}

	@Test
	public void testEscapeHelpers ()
	{
		Assert.assertEquals ("a &lt;b&gt; &amp; &quot;c&quot;", CommitUtils.escapeHtml ("a <b> & \"c\""));
		Assert.assertEquals ("", CommitUtils.escapeHtml (null));
		Assert.assertEquals ("Fix &lt;T&gt;<br/><br/>Details", CommitUtils.escapeHtmlLines ("Fix <T>\r\n\nDetails\n"));
	}

	@Test
	public void testDiffMessageAndTooltip () throws Exception
	{
		File dir = m_tmp.newFolder ();
		SyntheticRepo repo = new SyntheticRepo (dir);
		RevCommit second;
		try (Git git = Git.open (dir))
		{
			File file = new File (dir, "pom & co.xml");
			write (file, "<project>\n  <modelVersion>4.0.0</modelVersion>\n</project>\n");
			git.add ().addFilepattern (file.getName ()).call ();
			PersonIdent author = new PersonIdent ("Ann & Co", "ann@example.com", new Date (1500000000000L), TimeZone.getTimeZone ("UTC"));
			PersonIdent committer = new PersonIdent ("Carl Committer", "carl@example.com", new Date (1500000060000L), TimeZone.getTimeZone ("UTC"));
			git.commit ().setMessage ("first").setAuthor (author).setCommitter (committer).call ();

			write (file, "<project>\n  <modelVersion>4.1.0</modelVersion>\n  a & b <img src=\"http://example.com/x.png\">\n</project>\n");
			git.add ().addFilepattern (file.getName ()).call ();
			second = git.commit ().setMessage ("Fix <T> & \"quotes\"\n\nSecond paragraph\n")
						.setAuthor (author).setCommitter (committer).call ();
		}

		try (GitRepo gitRepo = repo.openGitRepo ())
		{
			RelationTree tree = repo.buildNodesOnly ();
			RelationNode node = tree.getNode (second);

			// commit pane: message, names
			String pane = CommitUtils.getComment (node);
			Assert.assertTrue (pane, pane.contains ("Fix &lt;T&gt; &amp; &quot;quotes&quot;<br/><br/>Second paragraph"));
			Assert.assertTrue (pane, pane.contains ("Ann &amp; Co &lt;"));
			Assert.assertFalse (pane, pane.contains ("<T>"));

			// tooltip: message, and the committer's own name
			String tip = CommitUtils.getToolTipString (node.getCommit (), CommitUtils.TOOLTIP_ALL);
			Assert.assertTrue (tip, tip.contains ("Fix &lt;T&gt; &amp; &quot;quotes&quot;<br/><br/>Second paragraph"));
			Assert.assertTrue (tip, tip.contains ("Committer: Carl Committer"));

			// diff: file contents and path
			List<ChangeInfo> changes = gitRepo.getChanges (node.getCommit ());
			Assert.assertEquals (1, changes.size ());
			String diff = CommitUtils.getComment (node.getParents ()[0].getCommit (), node.getCommit (), changes.get (0), gitRepo);
			Assert.assertTrue (diff, diff.contains ("&lt;modelVersion&gt;4.1.0&lt;/modelVersion&gt;"));
			Assert.assertTrue (diff, diff.contains ("&lt;modelVersion&gt;4.0.0&lt;/modelVersion&gt;"));
			Assert.assertTrue (diff, diff.contains ("a &amp; b &lt;img"));
			Assert.assertFalse (diff, diff.contains ("<img"));
			Assert.assertFalse (diff, diff.contains ("<modelVersion>"));
			Assert.assertTrue (diff, diff.contains ("pom &amp; co.xml"));
		}
		finally
		{
			repo.close ();
		}
	}
}
