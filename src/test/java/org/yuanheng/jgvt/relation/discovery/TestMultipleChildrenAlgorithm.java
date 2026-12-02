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

import java.util.HashSet;
import java.util.Set;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * @author Heng Yuan
 */
public class TestMultipleChildrenAlgorithm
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
	 * Builds A - F - C1 - C2 - C3 on master, with S1 and T1 forking off F.
	 * S1 is merged into C2.  T1 is merged into C3 if both is true.
	 * Branches are set up as [A, F], [C1, C2, C3], [S1], [T1].
	 *
	 * @return	the branch of F after running the algorithm.
	 */
	private RelationBranch run (boolean both) throws Exception
	{
		m_repo.commit ("A");
		m_repo.commit ("F");
		m_repo.branch ("s");
		m_repo.branch ("t");
		m_repo.checkout ("s");
		m_repo.commit ("S1");
		m_repo.checkout ("t");
		m_repo.commit ("T1");
		m_repo.checkout ("master");
		m_repo.commit ("C1");
		m_repo.merge ("s", "C2");
		if (both)
			m_repo.merge ("t", "C3");
		else
			m_repo.commit ("C3");

		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode f = m_repo.node (tree, "F");
		Assert.assertEquals (3, f.getChildren ().length);

		RelationBranch fBranch = new RelationBranch (m_repo.node (tree, "A"));
		fBranch.add (f);
		RelationBranch cBranch = new RelationBranch (m_repo.node (tree, "C1"));
		cBranch.add (m_repo.node (tree, "C2"));
		cBranch.add (m_repo.node (tree, "C3"));
		new RelationBranch (m_repo.node (tree, "S1"));
		new RelationBranch (m_repo.node (tree, "T1"));

		Set<RelationBranch> branches = new HashSet<RelationBranch> ();
		branches.add (fBranch);
		new MultipleChildrenAlgorithm ().discover (branches, new HashSet<RelationBranch> (), 0, new BranchLog ());
		return f.getRelationBranch ();
	}

	/**
	 * Only one of the two other children merges into C1's branch.  That is
	 * not more than half, so nothing is joined.  It used to be enough.
	 */
	@Test
	public void testOneOfThree () throws Exception
	{
		RelationBranch branch = run (false);
		Assert.assertEquals (2, branch.size ());
	}

	/** Both other children merge into C1's branch, so F continues to C1. */
	@Test
	public void testTwoOfThree () throws Exception
	{
		RelationBranch branch = run (true);
		Assert.assertEquals (5, branch.size ());
		Assert.assertEquals ("C3", branch.getLast ().getCommit ().getShortMessage ());
	}
}
