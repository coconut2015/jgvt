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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Tests the branch layout in both row styles on random histories.
 *
 * @author Heng Yuan
 */
public class TestBranchLayout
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

	/**
	 * Creates a random history of commits, branches and merges on master and
	 * feature branches.
	 */
	private void createRandomHistory (long seed, int steps) throws Exception
	{
		Random rand = new Random (seed);
		ArrayList<String> branches = new ArrayList<String> ();
		branches.add ("master");
		m_repo.commit ("c0");
		int id = 1;
		for (int i = 0; i < steps; ++i)
		{
			int r = rand.nextInt (100);
			String branch = branches.get (rand.nextInt (branches.size ()));
			if (r < 55)
			{
				m_repo.checkout (branch);
				m_repo.commit ("c" + id++);
			}
			else if (r < 75)
			{
				m_repo.checkout (branch);
				String name = "b" + id;
				m_repo.branch (name);
				branches.add (name);
				m_repo.checkout (name);
				m_repo.commit ("c" + id++);
			}
			else
			{
				String target = branches.get (rand.nextInt (branches.size ()));
				if (target.equals (branch) || m_repo.isAncestor (branch, target))
					continue;
				m_repo.checkout (target);
				m_repo.merge (branch, "m" + id++);
			}
		}
		m_repo.checkout ("master");
	}

	private RelationTree generate () throws Exception
	{
		return m_repo.generateTree (new RelationEditList (), RelationTreeFactory.getDefaultImportantBranchNames (), null);
	}

	private static int maxOverlap (List<int[]> intervals)
	{
		TreeMap<Integer, Integer> delta = new TreeMap<Integer, Integer> ();
		for (int[] i : intervals)
		{
			delta.merge (i[0], 1, Integer::sum);
			delta.merge (i[1] + 1, -1, Integer::sum);
		}
		int current = 0;
		int max = 0;
		for (int d : delta.values ())
		{
			current += d;
			max = Math.max (max, current);
		}
		return max;
	}

	private static void checkLayout (RelationTree tree, boolean orderedRows)
	{
		String mode = orderedRows ? "ordered: " : "compact: ";
		RelationBranch mainBranch = tree.getStartNode ().getRelationBranch ();

		// no two nodes share a cell
		HashSet<Long> cells = new HashSet<Long> ();
		int columns = 0;
		for (RelationNode node : tree.getNodes ())
		{
			LayoutInfo info = node.getLayoutInfo ();
			Assert.assertTrue (mode + "x", info.getX () >= 0);
			Assert.assertTrue (mode + "y", info.getY () >= 0);
			Assert.assertTrue (mode + "overlap", cells.add (((long)info.getX () << 32) | info.getY ()));
			columns = Math.max (columns, info.getX () + 1);
		}

		// each branch is in one column; only the main branch uses column 0
		ArrayList<int[]> intervals = new ArrayList<int[]> ();
		for (RelationBranch branch : tree.getBranchSet ())
		{
			List<RelationNode> nodes = branch.getOrderedList ();
			int x = nodes.get (0).getLayoutInfo ().getX ();
			Assert.assertEquals (mode + "main branch column", branch == mainBranch, x == 0);
			for (int i = 0; i < nodes.size (); ++i)
			{
				Assert.assertEquals (mode + "branch column", x, nodes.get (i).getLayoutInfo ().getX ());
				if (!orderedRows && i > 0)
					Assert.assertEquals (mode + "consecutive rows", nodes.get (i - 1).getLayoutInfo ().getY () + 1, nodes.get (i).getLayoutInfo ().getY ());
			}
			if (branch != mainBranch)
				intervals.add (new int[] { nodes.get (0).getLayoutInfo ().getY (), nodes.get (nodes.size () - 1).getLayoutInfo ().getY () });
		}

		// the fewest columns possible: column 0 plus the maximum number of
		// other branches that overlap in rows
		Assert.assertEquals (mode + "columns", 1 + maxOverlap (intervals), columns);

		// edge types, and the direction of arrows for ordered rows
		for (RelationNode node : tree.getNodes ())
		{
			RelationNode[] parents = node.getParents ();
			for (int i = 0; i < parents.length; ++i)
			{
				RelationNode parent = parents[i];
				RelationType expected = parent.getRelationBranch () == node.getRelationBranch () ? RelationType.CHILD
									  : (i == 0 ? RelationType.BRANCH : RelationType.MERGE);
				Assert.assertEquals (mode + "edge type", expected, node.getRelation (parent));
				if (orderedRows)
					Assert.assertTrue (mode + "arrow points down", node.getLayoutInfo ().getY () > parent.getLayoutInfo ().getY ());
			}
		}
	}

	private static Map<RelationNode, Long> positions (RelationTree tree)
	{
		HashMap<RelationNode, Long> map = new HashMap<RelationNode, Long> ();
		for (RelationNode node : tree.getNodes ())
			map.put (node, ((long)node.getLayoutInfo ().getX () << 32) | node.getLayoutInfo ().getY ());
		return map;
	}

	@Test
	public void testRandomHistories () throws Exception
	{
		createRandomHistory (11, 90);
		RelationTree tree = generate ();
		Assert.assertTrue (tree.getBranchSet ().size () > 5);
		for (boolean ordered : new boolean[] { false, true })
		{
			BranchLayoutAlgorithm.layoutBranches (tree, ordered, ProgressListener.NONE);
			checkLayout (tree, ordered);
			Map<RelationNode, Long> first = positions (tree);
			BranchLayoutAlgorithm.layoutBranches (tree, ordered, ProgressListener.NONE);
			Assert.assertEquals ("deterministic", first, positions (tree));
		}
	}

	@Test
	public void testAnotherRandomHistory () throws Exception
	{
		createRandomHistory (23, 110);
		RelationTree tree = generate ();
		for (boolean ordered : new boolean[] { false, true })
		{
			BranchLayoutAlgorithm.layoutBranches (tree, ordered, ProgressListener.NONE);
			checkLayout (tree, ordered);
		}
	}

	/** Octopus merges are laid out like other merges. */
	@Test
	public void testOctopusMerge () throws Exception
	{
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
		RelationTree tree = generate ();
		for (boolean ordered : new boolean[] { false, true })
		{
			BranchLayoutAlgorithm.layoutBranches (tree, ordered, ProgressListener.NONE);
			checkLayout (tree, ordered);
		}
	}
}
