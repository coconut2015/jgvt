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

import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.GitRepo;

/**
 * Tests that only the project history (HEAD, branches and tags) is read,
 * not internal refs such as refs/stash.
 *
 * @author Heng Yuan
 */
public class TestHistoryRefs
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

	@Test
	public void testIsHistoryRef ()
	{
		Assert.assertTrue (GitRepo.isHistoryRef ("HEAD"));
		Assert.assertTrue (GitRepo.isHistoryRef ("refs/heads/master"));
		Assert.assertTrue (GitRepo.isHistoryRef ("refs/remotes/origin/main"));
		Assert.assertTrue (GitRepo.isHistoryRef ("refs/tags/v1.0"));
		Assert.assertFalse (GitRepo.isHistoryRef ("refs/stash"));
		Assert.assertFalse (GitRepo.isHistoryRef ("refs/notes/commits"));
		Assert.assertFalse (GitRepo.isHistoryRef ("refs/original/refs/heads/master"));
	}

	/**
	 * A stash with untracked files is a commit with three parents.  It used
	 * to be read through refs/stash and crash the tree construction.
	 */
	@Test
	public void testStashIsIgnored () throws Exception
	{
		m_repo.commit ("R");
		m_repo.commit ("X");
		RevCommit stash = m_repo.stashWithUntracked ();
		Assert.assertEquals (3, stash.getParentCount ());

		RelationTree tree = m_repo.generateTree (new RelationEditList (), RelationTreeFactory.getDefaultImportantBranchNames (), null);
		Assert.assertEquals (2, tree.size ());
		Assert.assertNull (tree.getNode (stash));
		Assert.assertSame (m_repo.node (tree, "X"), tree.getStartNode ());
	}

	/** A commit only reachable from a tag is still shown. */
	@Test
	public void testTagOnlyCommitIsShown () throws Exception
	{
		m_repo.commit ("R");
		m_repo.branch ("topic");
		m_repo.checkout ("topic");
		m_repo.commit ("T1");
		try (org.eclipse.jgit.api.Git git = org.eclipse.jgit.api.Git.open (m_repo.getDir ()))
		{
			git.tag ().setName ("v1").setAnnotated (true).setMessage ("v1").call ();
			git.checkout ().setName ("master").call ();
			git.branchDelete ().setBranchNames ("topic").setForce (true).call ();
		}

		RelationTree tree = m_repo.generateTree (new RelationEditList (), RelationTreeFactory.getDefaultImportantBranchNames (), null);
		Assert.assertEquals (2, tree.size ());
		Assert.assertNotNull (m_repo.node (tree, "T1"));
	}
}
