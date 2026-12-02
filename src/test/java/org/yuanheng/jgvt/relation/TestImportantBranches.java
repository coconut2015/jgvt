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

import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.RefUpdate;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.GitRepo;

/**
 * Tests picking the main branch.
 *
 * @author Heng Yuan
 */
public class TestImportantBranches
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

	private RelationTree generate (List<String> importantBranches) throws Exception
	{
		return m_repo.generateTree (new RelationEditList (), importantBranches, null);
	}

	private static void setRef (Repository repo, String name, String commitName, SyntheticRepo synthetic) throws Exception
	{
		RefUpdate update = repo.updateRef (name);
		update.setNewObjectId (synthetic.get (commitName));
		update.setForceUpdate (true);
		update.update ();
	}

	/**
	 * Builds A - B on master and A - C - D on main, and records origin's
	 * branches with origin/HEAD pointing to main.
	 */
	private void buildRemoteDefaultMain () throws Exception
	{
		m_repo.commit ("A");
		m_repo.branch ("main");
		m_repo.commit ("B");
		m_repo.checkout ("main");
		m_repo.commit ("C");
		m_repo.commit ("D");
		m_repo.checkout ("master");

		try (GitRepo gitRepo = m_repo.openGitRepo ())
		{
			Repository repo = gitRepo.getRepo ();
			StoredConfig config = repo.getConfig ();
			config.setString ("remote", "origin", "url", m_tmp.newFolder ().toURI ().toString ());
			config.save ();
			setRef (repo, "refs/remotes/origin/master", "B", m_repo);
			setRef (repo, "refs/remotes/origin/main", "D", m_repo);
			repo.updateRef ("refs/remotes/origin/HEAD").link ("refs/remotes/origin/main");
		}
	}

	@Test
	public void testBranchPattern ()
	{
		Pattern p = Pattern.compile (RelationTreeFactory.getBranchPattern ("master"));
		Assert.assertTrue (p.matcher ("refs/heads/master").matches ());
		Assert.assertTrue (p.matcher ("refs/remotes/origin/master").matches ());
		Assert.assertTrue (p.matcher ("refs/remotes/upstream/master").matches ());
		Assert.assertFalse (p.matcher ("refs/heads/feature/master").matches ());
		Assert.assertFalse (p.matcher ("refs/remotes/origin/feature/master").matches ());
		Assert.assertFalse (p.matcher ("refs/heads/master2").matches ());
	}

	/** "feature/master" used to match the master pattern and could win. */
	@Test
	public void testFeatureMasterIsNotMain () throws Exception
	{
		m_repo.commit ("A");
		m_repo.commit ("B");
		m_repo.branch ("feature/master");
		m_repo.checkout ("feature/master");
		m_repo.commit ("F");
		m_repo.checkout ("master");

		RelationTree tree = generate (RelationTreeFactory.getDefaultImportantBranchNames ());
		Assert.assertEquals ("B", tree.getStartNode ().getCommit ().getShortMessage ());
	}

	@Test
	public void testRemoteDefaultBranch () throws Exception
	{
		buildRemoteDefaultMain ();
		try (GitRepo gitRepo = m_repo.openGitRepo ())
		{
			Assert.assertEquals ("main", gitRepo.getRemoteDefaultBranch ());
		}
	}

	@Test
	public void testNoRemoteDefaultBranch () throws Exception
	{
		m_repo.commit ("A");
		try (GitRepo gitRepo = m_repo.openGitRepo ())
		{
			Assert.assertNull (gitRepo.getRemoteDefaultBranch ());
		}
	}

	/** origin/HEAD points to main, so main wins over master. */
	@Test
	public void testRemoteDefaultIsMain () throws Exception
	{
		buildRemoteDefaultMain ();
		RelationTree tree = generate (RelationTreeFactory.getDefaultImportantBranchNames ());
		Assert.assertEquals ("D", tree.getStartNode ().getCommit ().getShortMessage ());
	}

	/** Branches given by the user are used as they are. */
	@Test
	public void testUserBranchesWin () throws Exception
	{
		buildRemoteDefaultMain ();
		RelationTree tree = generate (Collections.singletonList ("refs/heads/master"));
		Assert.assertEquals ("B", tree.getStartNode ().getCommit ().getShortMessage ());
	}
}
