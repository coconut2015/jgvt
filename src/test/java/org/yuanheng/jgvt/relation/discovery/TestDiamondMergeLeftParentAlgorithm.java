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
package org.yuanheng.jgvt.relation.discovery;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.MergeHint;
import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * @author Heng Yuan
 */
public class TestDiamondMergeLeftParentAlgorithm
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
	 * Builds A - B on master, L1 off A, R1 off rightBase, and M = merge (L1, R1).
	 * Branches are set up as [A, B], [L1], [R1], [M].
	 *
	 * @return	the branch of M after running the algorithm.
	 */
	private RelationBranch run (boolean diamond) throws Exception
	{
		return run (diamond, "M");
	}

	/**
	 * Same as {@link #run(boolean)}, with the given message for M, which is
	 * read for a merge hint.
	 */
	private RelationBranch run (boolean diamond, String message) throws Exception
	{
		m_repo.commit ("A");
		m_repo.branch ("left");
		if (diamond)
			m_repo.branch ("right");
		m_repo.commit ("B");
		if (!diamond)
			m_repo.branch ("right");
		m_repo.checkout ("left");
		m_repo.commit ("L1");
		m_repo.checkout ("right");
		m_repo.commit ("R1");
		m_repo.checkout ("left");
		m_repo.merge ("right", message);

		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode a = m_repo.node (tree, "A");
		RelationNode b = m_repo.node (tree, "B");
		RelationNode l1 = m_repo.node (tree, "L1");
		RelationNode r1 = m_repo.node (tree, "R1");
		RelationNode m = m_repo.node (tree, message);
		new MergeHint (Arrays.asList (MergeHint.DEFAULT_MAIN_NAMES)).annotate (tree);
		Assert.assertSame (l1, m.getParents ()[0]);
		Assert.assertSame (r1, m.getParents ()[1]);

		RelationBranch main = new RelationBranch (a);
		main.add (b);
		new RelationBranch (l1);
		new RelationBranch (r1);
		RelationBranch mBranch = new RelationBranch (m);

		Set<RelationBranch> branches = new HashSet<RelationBranch> ();
		branches.add (mBranch);
		Set<RelationBranch> changed = new HashSet<RelationBranch> ();
		new DiamondMergeLeftParentAlgorithm ().discover (branches, changed, 0, new BranchLog ());
		return m.getRelationBranch ();
	}

	/** L1 and R1 both start from A: a diamond, so M joins the left parent. */
	@Test
	public void testDiamond () throws Exception
	{
		RelationBranch branch = run (true);
		Assert.assertEquals (2, branch.size ());
		Assert.assertEquals ("L1", branch.getFirst ().getCommit ().getShortMessage ());
	}

	/** The message names the right side as the main line, so M joins R1. */
	@Test
	public void testDiamondHintRight () throws Exception
	{
		RelationBranch branch = run (true, "Merge branch 'main' into left");
		Assert.assertEquals (2, branch.size ());
		Assert.assertEquals ("R1", branch.getFirst ().getCommit ().getShortMessage ());
		Assert.assertEquals ("R1", branch.getLast ().getParents ()[0].getCommit ().getShortMessage ());
	}

	/** The message names the left side as the main line. */
	@Test
	public void testDiamondHintLeft () throws Exception
	{
		RelationBranch branch = run (true, "Merge branch 'right'");
		Assert.assertEquals (2, branch.size ());
		Assert.assertEquals ("L1", branch.getFirst ().getCommit ().getShortMessage ());
	}

	/**
	 * L1 starts from A but R1 starts from B: not a diamond.  The algorithm
	 * used to compare the left branch with itself and join anyway.
	 */
	@Test
	public void testNotDiamond () throws Exception
	{
		RelationBranch branch = run (false);
		Assert.assertEquals (1, branch.size ());
	}
}
