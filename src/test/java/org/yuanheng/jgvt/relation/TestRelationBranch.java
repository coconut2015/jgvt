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

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Tests joining branches.  A join that does not fit the graph must be
 * skipped without changing anything, so a heuristic with a wrong assumption
 * cannot stop the tree from loading.
 *
 * @author Heng Yuan
 */
public class TestRelationBranch
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private SyntheticRepo m_repo;
	private RelationNode m_a;
	private RelationNode m_b;
	private RelationNode m_c;
	private RelationBranch m_aBranch;
	private RelationBranch m_bBranch;
	private RelationBranch m_cBranch;

	/**
	 * Builds A - B - C, each commit in its own branch.
	 */
	@Before
	public void setUp () throws Exception
	{
		m_repo = new SyntheticRepo (m_tmp.newFolder ());
		m_repo.commit ("A");
		m_repo.commit ("B");
		m_repo.commit ("C");
		RelationTree tree = m_repo.buildNodesOnly ();
		m_a = m_repo.node (tree, "A");
		m_b = m_repo.node (tree, "B");
		m_c = m_repo.node (tree, "C");
		m_aBranch = new RelationBranch (m_a);
		m_bBranch = new RelationBranch (m_b);
		m_cBranch = new RelationBranch (m_c);
	}

	@After
	public void tearDown ()
	{
		m_repo.close ();
	}

	private void assertUnchanged ()
	{
		Assert.assertEquals (1, m_aBranch.size ());
		Assert.assertEquals (1, m_bBranch.size ());
		Assert.assertEquals (1, m_cBranch.size ());
		Assert.assertSame (m_aBranch, m_a.getRelationBranch ());
		Assert.assertSame (m_bBranch, m_b.getRelationBranch ());
		Assert.assertSame (m_cBranch, m_c.getRelationBranch ());
		Assert.assertSame (m_b, m_c.getParents ()[0]);
	}

	@Test
	public void testMergeParent ()
	{
		Assert.assertTrue (m_bBranch.mergeParent (m_aBranch));
		Assert.assertEquals (2, m_bBranch.size ());
		Assert.assertSame (m_bBranch, m_a.getRelationBranch ());
		Assert.assertSame (m_a, m_bBranch.getFirst ());
		Assert.assertSame (m_b, m_bBranch.getLast ());
	}

	@Test
	public void testMergeChild ()
	{
		Assert.assertTrue (m_bBranch.mergeChild (m_cBranch));
		Assert.assertEquals (2, m_bBranch.size ());
		Assert.assertSame (m_bBranch, m_c.getRelationBranch ());
		Assert.assertSame (m_b, m_bBranch.getFirst ());
		Assert.assertSame (m_c, m_bBranch.getLast ());
	}

	/** A is not a parent of C: the join used to throw and stop the load. */
	@Test
	public void testMergeNotAdjacent ()
	{
		Assert.assertFalse (m_cBranch.mergeParent (m_aBranch));
		assertUnchanged ();
		Assert.assertFalse (m_aBranch.mergeChild (m_cBranch));
		assertUnchanged ();
	}

	/** The wrong direction: C is a child of B, not a parent. */
	@Test
	public void testMergeWrongDirection ()
	{
		Assert.assertFalse (m_bBranch.mergeParent (m_cBranch));
		assertUnchanged ();
		Assert.assertFalse (m_cBranch.mergeChild (m_bBranch));
		assertUnchanged ();
	}

	@Test
	public void testMergeSelf ()
	{
		Assert.assertFalse (m_bBranch.mergeParent (m_bBranch));
		Assert.assertFalse (m_bBranch.mergeChild (m_bBranch));
		assertUnchanged ();
	}
}
