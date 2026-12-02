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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Regression tests for branch discovery, the edit list and the start node.
 * <p>
 * Most tests use this history (T is the master tip):
 * <pre>
 * *   T       merge feature into master
 * |\
 * | *   M     merge side into feature
 * | |\
 * | | * S1    (side)
 * | * | F1    (feature)
 * | |/
 * * / X       (master)
 * |/
 * * R
 * </pre>
 *
 * @author Heng Yuan
 */
public class TestBranchDiscovery
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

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

	private void createSideMergeHistory () throws Exception
	{
		m_repo.commit ("R");
		m_repo.branch ("side");
		m_repo.branch ("feature");
		m_repo.commit ("X");
		m_repo.checkout ("side");
		m_repo.commit ("S1");
		m_repo.checkout ("feature");
		m_repo.commit ("F1");
		m_repo.merge ("side", "M");
		m_repo.checkout ("master");
		m_repo.merge ("feature", "T");
	}

	private RelationTree generate (RelationEditList editList) throws Exception
	{
		return m_repo.generateTree (editList, RelationTreeFactory.getDefaultImportantBranchNames (), null);
	}

	private static void assertAllNodesHaveBranches (RelationTree tree)
	{
		for (RelationNode node : tree.getNodes ())
		{
			Assert.assertNotNull ("node without branch: " + node.getCommit ().getShortMessage (), node.getRelationBranch ());
		}
	}

	private void assertSameBranch (RelationTree tree, String child, String parent)
	{
		RelationNode c = m_repo.node (tree, child);
		RelationNode p = m_repo.node (tree, parent);
		Assert.assertSame (child + " and " + parent + " should be in the same branch", p.getRelationBranch (), c.getRelationBranch ());
		Assert.assertSame (parent + " should be parent 0 of " + child, p, c.getParents ()[0]);
	}

	@Test
	public void testNoEditList () throws Exception
	{
		createSideMergeHistory ();
		RelationTree tree = generate (new RelationEditList ());
		assertAllNodesHaveBranches (tree);
		Assert.assertSame (m_repo.node (tree, "T"), tree.getStartNode ());
		assertSameBranch (tree, "T", "X");
		assertSameBranch (tree, "X", "R");
	}

	/**
	 * An edit list entry for a side merge used to leave the other parent
	 * without a branch, crashing with a NullPointerException.
	 */
	@Test
	public void testEditListJoinParent0 () throws Exception
	{
		createSideMergeHistory ();
		RelationEditList editList = new RelationEditList ();
		editList.add (m_repo.get ("M"), 0);

		RelationTree tree = generate (editList);
		assertAllNodesHaveBranches (tree);
		assertSameBranch (tree, "M", "F1");
	}

	@Test
	public void testEditListJoinParent1 () throws Exception
	{
		createSideMergeHistory ();
		RelationEditList editList = new RelationEditList ();
		editList.add (m_repo.get ("M"), 1);

		RelationTree tree = generate (editList);
		assertAllNodesHaveBranches (tree);
		assertSameBranch (tree, "M", "S1");
	}

	/**
	 * Applying an entry removes it from the (copied) edit list.  With
	 * several entries, the removals used to corrupt the list.
	 */
	@Test
	public void testSeveralEditEntries () throws Exception
	{
		createSideMergeHistory ();
		RelationEditList editList = new RelationEditList ();
		editList.add (m_repo.get ("T"), 1);
		editList.add (m_repo.get ("M"), 1);

		RelationTree tree = generate (editList);
		assertAllNodesHaveBranches (tree);
		// main branch: T - M - S1 - R
		assertSameBranch (tree, "T", "M");
		assertSameBranch (tree, "M", "S1");
		assertSameBranch (tree, "S1", "R");
		Assert.assertNotSame (m_repo.node (tree, "T").getRelationBranch (), m_repo.node (tree, "X").getRelationBranch ());

		// the caller's edit list is not modified
		Assert.assertEquals (2, editList.size ());
	}

	@Test
	public void testDefaultBranchNamedMain () throws Exception
	{
		createSideMergeHistory ();
		m_repo.renameBranch ("master", "main");

		RelationTree tree = generate (new RelationEditList ());
		Assert.assertSame (m_repo.node (tree, "T"), tree.getStartNode ());
		assertSameBranch (tree, "T", "X");
	}

	@Test
	public void testStartNodeFallsBackToHead () throws Exception
	{
		createSideMergeHistory ();
		m_repo.renameBranch ("master", "trunk");

		List<String> important = new ArrayList<String> ();
		RelationTree tree = m_repo.generateTree (new RelationEditList (), important, null);
		Assert.assertSame (m_repo.node (tree, "T"), tree.getStartNode ());
	}

	/**
	 * When only the history of a file is shown, the master tip may not be in
	 * the tree.  This used to crash with a NullPointerException.  The start
	 * node falls back to the newest commit.
	 */
	@Test
	public void testFileHistoryWithoutMasterTip () throws Exception
	{
		m_repo.commit ("R");
		m_repo.branch ("side");
		m_repo.commit ("X");
		m_repo.checkout ("side");
		m_repo.commit ("A1", "shared");
		m_repo.commit ("A2", "shared");
		m_repo.checkout ("master");
		m_repo.merge ("side", "T");

		RelationTree tree = m_repo.generateTree (new RelationEditList (), RelationTreeFactory.getDefaultImportantBranchNames (), "shared");
		Assert.assertEquals (2, tree.size ());
		Assert.assertNull (m_repo.node (tree, "T"));
		assertAllNodesHaveBranches (tree);
		Assert.assertSame (m_repo.node (tree, "A2"), tree.getStartNode ());
	}

	/**
	 * Describes the result of branch discovery: for each commit, the first
	 * commit of its branch and its parent 0.
	 */
	private static Map<String, String> describe (RelationTree tree)
	{
		TreeMap<String, String> map = new TreeMap<String, String> ();
		for (RelationNode node : tree.getNodes ())
		{
			String parent0 = node.getParents ().length == 0 ? "-" : node.getParents ()[0].getCommit ().getShortMessage ();
			map.put (node.getCommit ().getShortMessage (),
					 node.getRelationBranch ().getFirst ().getCommit ().getShortMessage () + " / " + parent0);
		}
		return map;
	}

	/**
	 * Building the same tree twice gives the same result, even when other
	 * branches were created in between.  Branch ids determine the iteration
	 * order of the discovery algorithms, so they are numbered per tree.
	 */
	@Test
	public void testDeterministicAcrossBuilds () throws Exception
	{
		createSideMergeHistory ();
		m_repo.checkout ("feature");
		m_repo.commit ("F2");
		m_repo.checkout ("side");
		m_repo.commit ("S2");
		m_repo.checkout ("master");
		m_repo.merge ("side", "U");
		m_repo.merge ("feature", "V");

		RelationTree first = generate (new RelationEditList ());
		int minId = Integer.MAX_VALUE;
		for (RelationBranch branch : first.getBranchSet ())
			minId = Math.min (minId, branch.getId ());
		Assert.assertEquals (0, minId);

		// shift the id counter as building other trees would
		RelationNode scratch = m_repo.buildNodesOnly ().getNodes ().iterator ().next ();
		for (int i = 0; i < 12345; ++i)
			new RelationBranch (scratch);

		RelationTree second = generate (new RelationEditList ());
		Assert.assertEquals (describe (first), describe (second));
		Assert.assertEquals (first.getBranchSet ().size (), second.getBranchSet ().size ());
	}

	@Test
	public void testCommitParentIndexIgnoresSwap () throws Exception
	{
		createSideMergeHistory ();
		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode m = m_repo.node (tree, "M");
		RelationNode f1 = m_repo.node (tree, "F1");
		RelationNode s1 = m_repo.node (tree, "S1");

		Assert.assertEquals (0, m.getCommitParentIndex (f1));
		Assert.assertEquals (1, m.getCommitParentIndex (s1));
		m.swapParentOrder ();
		Assert.assertSame (s1, m.getParents ()[0]);
		Assert.assertEquals (0, m.getCommitParentIndex (f1));
		Assert.assertEquals (1, m.getCommitParentIndex (s1));
		Assert.assertEquals (-1, m.getCommitParentIndex (m_repo.node (tree, "X")));
	}

	/**
	 * Building the ordered list makes the previous node in the branch
	 * parent 0, and the next node child 0, for every node.
	 */
	@Test
	public void testOrderedListNormalizesLinks () throws Exception
	{
		createSideMergeHistory ();
		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode r = m_repo.node (tree, "R");
		RelationNode s1 = m_repo.node (tree, "S1");
		RelationNode m = m_repo.node (tree, "M");
		// S1 is parent 1 of M in git
		Assert.assertSame (s1, m.getParents ()[1]);

		RelationBranch branch = new RelationBranch (m);
		branch.add (s1);
		branch.add (r);

		Assert.assertEquals (Arrays.asList (r, s1, m), branch.getOrderedList ());
		Assert.assertSame (s1, m.getParents ()[0]);
		Assert.assertSame (s1, r.getChildren ()[0]);
		Assert.assertSame (m, s1.getChildren ()[0]);
		Assert.assertSame (r, branch.getFirst ());
		Assert.assertSame (m, branch.getLast ());
	}
}
