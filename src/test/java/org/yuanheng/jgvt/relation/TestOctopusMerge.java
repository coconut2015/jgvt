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
import java.util.HashSet;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTGraphFactory;

/**
 * Tests for commits with more than two parents (octopus merges).
 * <p>
 * History used (Y is the master tip, O merges a and b into master):
 * <pre>
 * * Y
 * *-.   O     parents: X, A1, B1
 * |\ \
 * | | * B1    (b)
 * | * | A1    (a)
 * | |/
 * * / X       (master)
 * |/
 * * R
 * </pre>
 *
 * @author Heng Yuan
 */
public class TestOctopusMerge
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private SyntheticRepo m_repo;

	@Before
	public void setUp () throws Exception
	{
		m_repo = new SyntheticRepo (m_tmp.newFolder ());
		m_repo.commit ("R");
		m_repo.branch ("a");
		m_repo.branch ("b");
		m_repo.commit ("X");
		m_repo.checkout ("a");
		m_repo.commit ("A1");
		m_repo.checkout ("b");
		m_repo.commit ("B1");
		m_repo.checkout ("master");
		m_repo.octopus ("O", "a", "b");
		m_repo.commit ("Y");
	}

	@After
	public void tearDown ()
	{
		m_repo.close ();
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

	@Test
	public void testTreeBuilds () throws Exception
	{
		RelationTree tree = generate (new RelationEditList ());
		Assert.assertEquals (6, tree.size ());
		assertAllNodesHaveBranches (tree);

		RelationNode o = m_repo.node (tree, "O");
		RelationNode x = m_repo.node (tree, "X");
		RelationNode a1 = m_repo.node (tree, "A1");
		RelationNode b1 = m_repo.node (tree, "B1");
		RelationNode y = m_repo.node (tree, "Y");

		Assert.assertEquals (3, o.getParents ().length);
		// parent 0 continues the main branch
		Assert.assertSame (x, o.getParents ()[0]);
		Assert.assertSame (x.getRelationBranch (), o.getRelationBranch ());
		Assert.assertSame (y.getRelationBranch (), o.getRelationBranch ());
		Assert.assertSame (y, tree.getStartNode ());
		// the other parents are merged in
		Assert.assertNotSame (o.getRelationBranch (), a1.getRelationBranch ());
		Assert.assertNotSame (o.getRelationBranch (), b1.getRelationBranch ());
		Assert.assertEquals (RelationType.CHILD, o.getRelation (x));
		Assert.assertEquals (RelationType.MERGE, o.getRelation (a1));
		Assert.assertEquals (RelationType.MERGE, o.getRelation (b1));
	}

	@Test
	public void testEditListJoinsThirdParent () throws Exception
	{
		RelationEditList editList = new RelationEditList ();
		editList.add (m_repo.get ("O"), 2);

		RelationTree tree = generate (editList);
		assertAllNodesHaveBranches (tree);
		RelationNode o = m_repo.node (tree, "O");
		RelationNode b1 = m_repo.node (tree, "B1");
		Assert.assertSame (b1, o.getParents ()[0]);
		Assert.assertSame (b1.getRelationBranch (), o.getRelationBranch ());
		Assert.assertNotSame (o.getRelationBranch (), m_repo.node (tree, "X").getRelationBranch ());
		// the index in the commit's original order is unchanged
		Assert.assertEquals (2, o.getCommitParentIndex (b1));
	}

	@Test
	public void testMoveParentToFront () throws Exception
	{
		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode o = m_repo.node (tree, "O");
		RelationNode x = m_repo.node (tree, "X");
		RelationNode a1 = m_repo.node (tree, "A1");
		RelationNode b1 = m_repo.node (tree, "B1");
		Assert.assertEquals (Arrays.asList (x, a1, b1), Arrays.asList (o.getParents ()));

		Assert.assertTrue (o.moveParentToFront (b1));
		Assert.assertSame (b1, o.getParents ()[0]);
		Assert.assertEquals (new HashSet<RelationNode> (Arrays.asList (x, a1, b1)), new HashSet<RelationNode> (Arrays.asList (o.getParents ())));
		Assert.assertTrue (o.moveParentToFront (b1));
		Assert.assertSame (b1, o.getParents ()[0]);
		Assert.assertFalse (o.moveParentToFront (m_repo.node (tree, "R")));
		Assert.assertEquals (3, o.getParents ().length);
	}

	/**
	 * Every parent that ends its branch can be joined, and joining one of
	 * them makes it parent 0.
	 */
	@Test
	public void testJoinAnyParent () throws Exception
	{
		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode r = m_repo.node (tree, "R");
		RelationNode x = m_repo.node (tree, "X");
		RelationNode a1 = m_repo.node (tree, "A1");
		RelationNode b1 = m_repo.node (tree, "B1");
		RelationNode o = m_repo.node (tree, "O");
		RelationNode y = m_repo.node (tree, "Y");

		RelationBranch main = new RelationBranch (r);
		main.add (x);
		new RelationBranch (a1);
		RelationBranch bBranch = new RelationBranch (b1);
		RelationBranch oBranch = new RelationBranch (o);
		oBranch.add (y);

		RelationNode[] joinable = o.canJoinParentBranch ();
		Assert.assertNotNull (joinable);
		Assert.assertEquals (new HashSet<RelationNode> (Arrays.asList (x, a1, b1)), new HashSet<RelationNode> (Arrays.asList (joinable)));

		oBranch.mergeParent (bBranch);
		Assert.assertSame (b1, o.getParents ()[0]);
		Assert.assertEquals (Arrays.asList (b1, o, y), oBranch.getOrderedList ());
	}

	/** The graph has one edge per parent: one commit edge and two merges. */
	@Test
	public void testGraphEdges () throws Exception
	{
		RelationTree tree = generate (new RelationEditList ());
		GVTGraph graph = new GVTGraph ();
		new GVTGraphFactory (graph).updateGraphModel (tree, graph.getToolTipFlag ());

		int o = graph.indexOf (m_repo.node (tree, "O"));
		int commitEdges = 0;
		int mergeEdges = 0;
		for (int e = 0; e < graph.getEdgeCount (); ++e)
		{
			if (graph.getEdgeTarget (e) != o)
				continue;
			if (graph.getEdgeType (e) == GVTGraph.EDGE_MERGE)
				++mergeEdges;
			else
				++commitEdges;
		}
		Assert.assertEquals (1, commitEdges);
		Assert.assertEquals (2, mergeEdges);
	}
}
