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
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.MergeHint;
import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * Tests that the parents are swapped only with a reason: a merge message
 * naming the main line, or "trust parent 0" turned off.
 *
 * @author Heng Yuan
 */
public class TestSwapParentsLongerChainAlgorithm
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private SyntheticRepo m_repo;
	private boolean m_leftOnly;

	@Before
	public void setUp () throws Exception
	{
		m_repo = new SyntheticRepo (m_tmp.newFolder ());
		m_leftOnly = Main.pref.getLeftOnly ();
	}

	@After
	public void tearDown ()
	{
		Main.pref.setLeftOnly (m_leftOnly);
		m_repo.close ();
	}

	/**
	 * Builds P0 - P1 - P2 on master, F off P1 on feature, S = merge (F, P2)
	 * with the given message, then S2.  Branches are set up as
	 * [P0, P1, P2] and [F, S, S2].
	 *
	 * @return	the branch of S after running the algorithm.
	 */
	private RelationBranch run (boolean leftOnly, String message) throws Exception
	{
		Main.pref.setLeftOnly (leftOnly);

		m_repo.commit ("P0");
		m_repo.commit ("P1");
		m_repo.branch ("feature");
		m_repo.commit ("P2");
		m_repo.checkout ("feature");
		m_repo.commit ("F");
		m_repo.merge ("master", message);
		m_repo.commit ("S2");

		RelationTree tree = m_repo.buildNodesOnly ();
		new MergeHint (Arrays.asList (MergeHint.DEFAULT_MAIN_NAMES)).annotate (tree);
		RelationNode f = m_repo.node (tree, "F");
		RelationNode s = m_repo.node (tree, message);
		Assert.assertSame (f, s.getParents ()[0]);

		RelationBranch pBranch = new RelationBranch (m_repo.node (tree, "P0"));
		pBranch.add (m_repo.node (tree, "P1"));
		pBranch.add (m_repo.node (tree, "P2"));
		RelationBranch sBranch = new RelationBranch (f);
		sBranch.add (s);
		sBranch.add (m_repo.node (tree, "S2"));

		Set<RelationBranch> branches = new HashSet<RelationBranch> ();
		branches.add (sBranch);
		new SwapParentsLongerChainAlgorithm ().discover (branches, new HashSet<RelationBranch> (), 0, new BranchLog ());
		return s.getRelationBranch ();
	}

	private static void assertSwapped (RelationBranch branch)
	{
		Assert.assertEquals (5, branch.size ());
		Assert.assertEquals ("P0", branch.getFirst ().getCommit ().getShortMessage ());
		Assert.assertEquals ("S2", branch.getLast ().getCommit ().getShortMessage ());
	}

	private static void assertNotSwapped (RelationBranch branch)
	{
		Assert.assertEquals (3, branch.size ());
		Assert.assertEquals ("F", branch.getFirst ().getCommit ().getShortMessage ());
	}

	/** No hint and "trust parent 0" on: parent 0 is kept. */
	@Test
	public void testTrustParent0 () throws Exception
	{
		assertNotSwapped (run (true, "S"));
	}

	/** The message names master (parent 1) as the main line. */
	@Test
	public void testHintSwaps () throws Exception
	{
		assertSwapped (run (true, "Merge branch 'master' into feature"));
	}

	/** No hint and "trust parent 0" off: swapped, as before. */
	@Test
	public void testNoTrustParent0 () throws Exception
	{
		assertSwapped (run (false, "S"));
	}

	/** The message names parent 0 as the main line: never swapped. */
	@Test
	public void testHintKeeps () throws Exception
	{
		assertNotSwapped (run (false, "Merge branch 'topic' into main"));
	}
}
