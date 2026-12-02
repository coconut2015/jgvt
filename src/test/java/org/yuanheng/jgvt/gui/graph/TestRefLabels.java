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
package org.yuanheng.jgvt.gui.graph;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.GitRepo;
import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.RelationEditList;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.RelationTreeFactory;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * Tests the branch and tag labels.
 * <p>
 * The upstream repository has master and feature/login at commit X, which
 * also has a lightweight tag v1 and an annotated tag v2.  The clone has the
 * local branches master and topic at X, plus the remote branches.
 *
 * @author Heng Yuan
 */
public class TestRefLabels
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private SyntheticRepo m_upstream;
	private GitRepo m_clone;
	private RevCommit m_x;

	@Before
	public void setUp () throws Exception
	{
		m_upstream = new SyntheticRepo (m_tmp.newFolder ("upstream"));
		m_upstream.commit ("R");
		m_x = m_upstream.commit ("X");
		m_upstream.branch ("feature/login");
		try (Git git = Git.open (m_upstream.getDir ()))
		{
			git.tag ().setName ("v1").setAnnotated (false).call ();
			git.tag ().setName ("v2").setAnnotated (true).setMessage ("release 2").call ();
		}

		File cloneDir = m_tmp.newFolder ("clone");
		try (Git git = Git.cloneRepository ().setURI (m_upstream.getDir ().toURI ().toString ()).setDirectory (cloneDir).call ())
		{
			git.branchCreate ().setName ("topic").call ();
		}
		m_clone = new GitRepo (cloneDir);
	}

	@After
	public void tearDown () throws Exception
	{
		m_clone.close ();
		m_upstream.close ();
	}

	private RelationNode nodeX () throws Exception
	{
		RelationTree tree = new RelationTreeFactory (m_clone, RelationTreeFactory.getDefaultImportantBranchNames ())
			.generateTree (m_clone.getCommitLogs (null), new RelationEditList (), new BranchLog ());
		Assert.assertEquals ("refs/heads/master", tree.getCurrentBranch ());
		return tree.getNode (m_x);
	}

	private static List<String> names (Ref[] refs)
	{
		ArrayList<String> list = new ArrayList<String> ();
		for (Ref ref : refs)
			list.add (ref.getName ());
		list.sort (null);
		return list;
	}

	/**
	 * Every branch and tag of a commit is listed, including annotated tags
	 * and a local and remote branch at the same commit.  origin/HEAD is not.
	 */
	@Test
	public void testAllRefsOfACommit () throws Exception
	{
		RelationNode x = nodeX ();
		Assert.assertEquals (Arrays.asList ("refs/heads/master", "refs/heads/topic", "refs/remotes/origin/feature/login", "refs/remotes/origin/master"),
							 names (x.getBranches ()));
		Assert.assertEquals (Arrays.asList ("refs/tags/v1", "refs/tags/v2"), names (x.getTags ()));
	}

	@Test
	public void testLabels () throws Exception
	{
		RelationNode x = nodeX ();
		GVTLabel[] labels = GVTLabel.create (x, "refs/heads/master");
		Assert.assertEquals ("master, topic, origin/feature/login, origin/master, v1, v2", GVTLabel.toString (labels));

		// the checked-out branch first, in bold
		Assert.assertEquals (GVTLabel.Kind.LOCAL_BRANCH, labels[0].getKind ());
		Assert.assertTrue (labels[0].isCurrent ());
		Assert.assertFalse (labels[1].isCurrent ());

		// remote branches keep the remote name and the full branch path
		Assert.assertEquals (GVTLabel.Kind.REMOTE_BRANCH, labels[2].getKind ());
		Assert.assertEquals ("origin/", labels[2].getPrefix ());
		Assert.assertEquals ("feature/login", labels[2].getName ());
		Assert.assertTrue (labels[2].getPrefixWidth () > 0);

		Assert.assertEquals (GVTLabel.Kind.TAG, labels[4].getKind ());
		Assert.assertEquals (GVTLabel.COLOR_TAG, labels[4].getColor ());
		Assert.assertEquals (GVTLabel.COLOR_BRANCH, labels[0].getColor ());

		double total = 0;
		for (GVTLabel label : labels)
		{
			Assert.assertTrue (label.getWidth () > 0);
			total += GVTLabel.GAP + label.getWidth ();
		}
		Assert.assertEquals (total, GVTLabel.getTotalWidth (labels), 1e-9);

		// without a checked-out branch, nothing is bold
		for (GVTLabel label : GVTLabel.create (x, null))
			Assert.assertFalse (label.isCurrent ());
	}

	/** The text form uses git's names. */
	@Test
	public void testAnnotationText () throws Exception
	{
		String text = nodeX ().getAnnotation ();
		Assert.assertTrue (text, text.startsWith ("("));
		Assert.assertTrue (text, text.contains ("v2"));
		Assert.assertTrue (text, text.contains ("origin/feature/login"));
		Assert.assertTrue (text, text.contains ("[") && text.endsWith ("]"));
		Assert.assertFalse (text, text.contains ("HEAD"));
		Assert.assertEquals ("origin/feature/login", CommitUtils.getShortRefName ("refs/remotes/origin/feature/login"));
		Assert.assertEquals ("master", CommitUtils.getShortRefName ("refs/heads/master"));
		Assert.assertEquals ("v1", CommitUtils.getShortRefName ("refs/tags/v1"));
	}

	/**
	 * The commit pane shows the branches and tags right under the hash, with
	 * short names.
	 */
	@Test
	public void testCommitPane () throws Exception
	{
		String html = CommitUtils.getComment (nodeX ());
		int sha = html.indexOf (">SHA-1<");
		int branches = html.indexOf (">Branches<");
		int tags = html.indexOf (">Tags<");
		int author = html.indexOf (">Author<");
		Assert.assertTrue (html, sha >= 0 && sha < branches && branches < tags && tags < author);
		Assert.assertTrue (html, html.contains ("master, topic, origin/feature/login, origin/master"));
		Assert.assertTrue (html, html.contains ("v1, v2"));
		Assert.assertFalse (html, html.contains ("refs/"));
	}

	/** The graph shows the labels and accounts for their width. */
	@Test
	public void testGraphLabels () throws Exception
	{
		RelationTree tree = new RelationTreeFactory (m_clone, RelationTreeFactory.getDefaultImportantBranchNames ())
			.generateTree (m_clone.getCommitLogs (null), new RelationEditList (), new BranchLog ());
		GVTGraph graph = new GVTGraph ();
		GVTGraphFactory.prepareGraphModel (tree).accept (graph);
		int x = graph.indexOf (tree.getNode (m_x));
		GVTLabel[] labels = graph.getRefLabels (x);
		Assert.assertEquals (6, labels.length);
		Assert.assertTrue (labels[0].isCurrent ());
		Assert.assertEquals (GVTLabel.getTotalWidth (labels), graph.getAnnotationWidth (x), 1e-9);
		Assert.assertTrue (graph.getMaxX () >= graph.getX (x) + graph.getNodeWidth () + graph.getAnnotationWidth (x));
		// R has no labels
		int r = graph.indexOf (tree.getNode (m_upstream.get ("R")));
		Assert.assertEquals (0, graph.getRefLabels (r).length);
	}
}
