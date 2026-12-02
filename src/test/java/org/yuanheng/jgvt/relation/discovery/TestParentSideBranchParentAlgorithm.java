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
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * @author Heng Yuan
 */
public class TestParentSideBranchParentAlgorithm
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
	 * The mirror case: M = merge (Y2, X2) where Y2 is in the middle of
	 * [Y1, Y2, Y3], and X2 ends [X2] and was also merged into W of [Q1, W].
	 * Y2's branch already continues to Y3, so M continues X2's branch, even
	 * with "trust parent 0" on.
	 */
	@Test
	public void testRightParentWhenLeftContinues () throws Exception
	{
		Main.pref.setLeftOnly (true);

		m_repo.commit ("Y1");
		m_repo.branch ("x");
		m_repo.branch ("q");
		m_repo.commit ("Y2");
		m_repo.branch ("m");
		m_repo.commit ("Y3");
		m_repo.checkout ("x");
		m_repo.commit ("X2");
		m_repo.checkout ("q");
		m_repo.commit ("Q1");
		m_repo.merge ("x", "W");
		m_repo.checkout ("m");
		m_repo.merge ("x", "M");

		RelationTree tree = m_repo.buildNodesOnly ();
		RelationNode y1 = m_repo.node (tree, "Y1");
		RelationNode y2 = m_repo.node (tree, "Y2");
		RelationNode y3 = m_repo.node (tree, "Y3");
		RelationNode x2 = m_repo.node (tree, "X2");
		RelationNode q1 = m_repo.node (tree, "Q1");
		RelationNode w = m_repo.node (tree, "W");
		RelationNode m = m_repo.node (tree, "M");
		Assert.assertSame (y2, m.getParents ()[0]);
		Assert.assertSame (x2, m.getParents ()[1]);

		RelationBranch yBranch = new RelationBranch (y1);
		yBranch.add (y2);
		yBranch.add (y3);
		new RelationBranch (x2);
		RelationBranch qBranch = new RelationBranch (q1);
		qBranch.add (w);
		RelationBranch mBranch = new RelationBranch (m);

		Set<RelationBranch> branches = new HashSet<RelationBranch> ();
		branches.add (mBranch);
		new ParentSideBranchParentAlgorithm ().discover (branches, new HashSet<RelationBranch> (), 0, new BranchLog ());

		RelationBranch branch = m.getRelationBranch ();
		Assert.assertEquals (2, branch.size ());
		Assert.assertSame (x2, branch.getFirst ());
		Assert.assertSame (x2, m.getParents ()[0]);
		Assert.assertEquals (3, yBranch.size ());
		Assert.assertEquals (2, qBranch.size ());
	}
}
