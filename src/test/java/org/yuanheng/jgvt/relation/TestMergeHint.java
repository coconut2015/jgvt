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

import java.util.Arrays;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Tests reading the main line from merge messages.
 *
 * @author Heng Yuan
 */
public class TestMergeHint
{
	private final static int P0 = 0;
	private final static int P1 = 1;
	private final static int NONE = MergeHint.UNKNOWN;

	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private final MergeHint m_hint = new MergeHint (Arrays.asList (MergeHint.DEFAULT_MAIN_NAMES));
	private SyntheticRepo m_repo;

	@Before
	public void setUp () throws Exception
	{
		m_repo = new SyntheticRepo (m_tmp.newFolder ());
	}

	@After
	public void tearDown ()
	{
		m_repo.close ();
	}

	private void check (int expected, String message)
	{
		Assert.assertEquals (message, expected, m_hint.getMainParent (message));
	}

	@Test
	public void testGit ()
	{
		// merged into the default branch: "into" is omitted
		check (P0, "Merge branch 'feature'");
		check (P0, "Merge branch 'feature'\n\nDetails\n");
		// the main line merged into a feature branch
		check (P1, "Merge branch 'master' into feature");
		check (P1, "Merge branch 'main' into topic/x");
		check (P0, "Merge branch 'feature' into master");
		// release branches rank between the main line and the others
		check (P1, "Merge branch 'release/1.2' into feature");
		check (P0, "Merge branch 'feature' into release/1.2");
		check (NONE, "Merge branch 'hotfix-3' into release/1.2");
		check (P1, "Merge branch 'master' into release/1.2");
		check (P0, "Merge branch 'feature' into 1.2.x");
		// two feature branches: no hint
		check (NONE, "Merge branch 'a' into b");
		// no hint either way
		check (NONE, "Merge branch 'master'");
	}

	@Test
	public void testGitPull ()
	{
		// git pull on master: local commits (parent 0), shared line (parent 1)
		check (P1, "Merge branch 'master' of github.com:mongodb/mongo");
		check (P1, "Merge branch 'main' of https://example.com/repo.git");
		check (P1, "Merge branch 'feature' of https://example.com/repo.git into feature");
		// pulling someone's feature branch into the default branch
		check (P0, "Merge branch 'feature' of https://example.com/repo.git");
		check (P1, "Merge remote-tracking branch 'origin/master'");
		check (P1, "Merge remote-tracking branch 'origin/master' into feature");
		check (P1, "Merge remote-tracking branch 'origin/feature' into feature");
		check (P0, "Merge remote-tracking branch 'origin/feature'");
	}

	@Test
	public void testGitHub ()
	{
		check (P0, "Merge pull request #12 from someone/feature");
		check (P0, "Merge pull request #12 from someone/fix/deep/name\n\nFix a bug");
		// even when the fork's branch is called master
		check (P0, "Merge pull request #12 from someone/master");
		// "Update branch" merges the base branch into the pull request
		check (P1, "Merge branch 'main' into someone-patch-1");
	}

	@Test
	public void testGitLab ()
	{
		check (P0, "Merge branch 'feature' into 'main'\n\nAdd it\n\nSee merge request group/project!42");
		check (P1, "Merge branch 'main' into 'feature'");
		// two feature branches in a merge request: merged into its target
		check (P0, "Merge branch 'a' into 'b'\n\nSee merge request group/project!7");
		check (P0, "Merge branch 'a' into b\n\nSee merge request group/sub/project!7\n");
	}

	@Test
	public void testUnknown ()
	{
		check (NONE, null);
		check (NONE, "M");
		check (NONE, "Merge tag 'v1.2'");
		check (NONE, "Merge commit 'abc1234'");
		check (NONE, "Merge branches 'a' and 'b'");
		check (NONE, "merge commit for archive created by Sapling");
		check (NONE, "Merged in feature (pull request #12)");
	}

	@Test
	public void testParse ()
	{
		MergeHint.Parsed p = MergeHint.parse ("Merge branch 'x' of https://example.com/r.git into y");
		Assert.assertEquals ("x", p.source);
		Assert.assertEquals ("y", p.target);
		Assert.assertTrue (p.remote);
		Assert.assertFalse (p.request);

		p = MergeHint.parse ("Merge pull request #1 from owner/a/b");
		Assert.assertEquals ("a/b", p.source);
		Assert.assertNull (p.target);
		Assert.assertTrue (p.request);
	}

	@Test
	public void testRemoteDefaultName ()
	{
		MergeHint hint = new MergeHint (Arrays.asList ("master", "main", "next"));
		Assert.assertEquals (1, hint.getMainParent ("Merge branch 'next' into feature"));
		Assert.assertEquals (MergeHint.UNKNOWN, m_hint.getMainParent ("Merge branch 'next' into feature"));
		// develop and trunk are main line names by default
		Assert.assertEquals (1, m_hint.getMainParent ("Merge branch 'develop' into feature"));
		Assert.assertEquals (0, m_hint.getMainParent ("Merge branch 'feature' into trunk"));
		// git-flow release: both are main line names
		Assert.assertEquals (MergeHint.UNKNOWN, m_hint.getMainParent ("Merge branch 'develop' into master"));
	}

	/** a choice of the user in the edit list overrides the message. */
		@Test
		public void testEditListOverride () throws Exception
		{
			m_repo.commit ("A");
			m_repo.branch ("feature");
			m_repo.commit ("B");
			m_repo.checkout ("feature");
			m_repo.commit ("F");
			m_repo.merge ("master", "Merge branch 'master' into feature");
			m_repo.checkout ("master");
			m_repo.commit ("C");

			RelationTree tree = m_repo.buildNodesOnly ();
			RelationNode merge = m_repo.node (tree, "Merge branch 'master' into feature");
			// the message names B, parent 1, as the main line
			RelationEditList editList = new RelationEditList ();
			editList.setMainParent (merge.getCommit (), 0);
			m_hint.annotate (tree, editList);
			Assert.assertSame (m_repo.node (tree, "F"), merge.getMainParent ());
		}

		/** annotate () records the parent node, which is robust to parent swaps. */
	@Test
	public void testAnnotate () throws Exception
	{
		m_repo.commit ("A");
		m_repo.branch ("feature");
		m_repo.commit ("B");
		m_repo.checkout ("feature");
		m_repo.commit ("F");
		m_repo.merge ("master", "Merge branch 'master' into feature");
		m_repo.checkout ("master");
		m_repo.commit ("C");

		RelationTree tree = m_repo.buildNodesOnly ();
		m_hint.annotate (tree);
		RelationNode merge = m_repo.node (tree, "Merge branch 'master' into feature");
		Assert.assertSame (m_repo.node (tree, "B"), merge.getMainParent ());
		Assert.assertNull (m_repo.node (tree, "C").getMainParent ());
	}
}
