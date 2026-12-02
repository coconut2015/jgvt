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
package org.yuanheng.jgvt;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.yuanheng.jgvt.relation.SyntheticRepo;

/**
 * Tests fetching.  Local repositories serve as remotes, so no network is
 * used.
 *
 * @author Heng Yuan
 */
public class TestFetch
{
	@Rule
	public TemporaryFolder m_tmp = new TemporaryFolder ();

	private SyntheticRepo m_upstream;
	private File m_cloneDir;
	private GitRepo m_clone;

	@Before
	public void setUp () throws Exception
	{
		m_upstream = new SyntheticRepo (m_tmp.newFolder ("upstream"));
		m_upstream.commit ("R");
		m_cloneDir = m_tmp.newFolder ("clone");
		Git.cloneRepository ().setURI (m_upstream.getDir ().toURI ().toString ()).setDirectory (m_cloneDir).call ().close ();
		m_clone = new GitRepo (m_cloneDir);
	}

	@After
	public void tearDown () throws Exception
	{
		m_clone.close ();
		m_upstream.close ();
	}

	private static Set<String> messages (Iterable<RevCommit> commits)
	{
		HashSet<String> set = new HashSet<String> ();
		for (RevCommit c : commits)
			set.add (c.getShortMessage ());
		return set;
	}

	private void addRemote (String name, File dir) throws Exception
	{
		StoredConfig config = m_clone.getRepo ().getConfig ();
		config.setString ("remote", name, "url", dir.toURI ().toString ());
		config.setString ("remote", name, "fetch", "+refs/heads/*:refs/remotes/" + name + "/*");
		config.save ();
	}

	@Test
	public void testNoRemotes () throws Exception
	{
		SyntheticRepo repo = new SyntheticRepo (m_tmp.newFolder ("alone"));
		repo.commit ("A");
		try (GitRepo gitRepo = repo.openGitRepo ())
		{
			GitRepo.FetchSummary summary = gitRepo.fetchAll (5);
			Assert.assertFalse (summary.changed);
			Assert.assertTrue (summary.errors.isEmpty ());
		}
		finally
		{
			repo.close ();
		}
	}

	/**
	 * Reading the history only reads the local repository.  New commits
	 * appear after an explicit fetch, and a second fetch reports no change.
	 */
	@Test
	public void testFetchOnlyWhenAsked () throws Exception
	{
		m_upstream.commit ("X");

		Assert.assertEquals (setOf ("R"), messages (m_clone.getCommitLogs (null)));
		// listing branches does not fetch either
		m_clone.getAllBranches ();
		Assert.assertEquals (m_upstream.get ("R"), m_clone.getRepo ().resolve ("refs/remotes/origin/master"));

		GitRepo.FetchSummary summary = m_clone.fetchAll (5);
		Assert.assertTrue (summary.errors.toString (), summary.errors.isEmpty ());
		Assert.assertTrue (summary.changed);
		Assert.assertEquals (setOf ("R", "X"), messages (m_clone.getCommitLogs (null)));

		summary = m_clone.fetchAll (5);
		Assert.assertTrue (summary.errors.isEmpty ());
		Assert.assertFalse (summary.changed);
	}

	@Test
	public void testAllRemotesAreFetched () throws Exception
	{
		SyntheticRepo other = new SyntheticRepo (m_tmp.newFolder ("other"));
		try
		{
			other.commit ("O");
			addRemote ("other", other.getDir ());
			m_upstream.commit ("X");

			GitRepo.FetchSummary summary = m_clone.fetchAll (5);
			Assert.assertTrue (summary.errors.toString (), summary.errors.isEmpty ());
			Assert.assertTrue (summary.changed);
			Assert.assertEquals (setOf ("R", "X", "O"), messages (m_clone.getCommitLogs (null)));
		}
		finally
		{
			other.close ();
		}
	}

	/** A remote that cannot be fetched is reported, the others still work. */
	@Test
	public void testBrokenRemoteIsReported () throws Exception
	{
		addRemote ("broken", new File (m_tmp.getRoot (), "does-not-exist"));
		m_upstream.commit ("X");

		GitRepo.FetchSummary summary = m_clone.fetchAll (5);
		Assert.assertEquals (1, summary.errors.size ());
		Assert.assertTrue (summary.errors.get (0), summary.errors.get (0).startsWith ("broken: "));
		Assert.assertTrue (summary.changed);
		Assert.assertEquals (setOf ("R", "X"), messages (m_clone.getCommitLogs (null)));
	}

	private static Set<String> setOf (String... values)
	{
		HashSet<String> set = new HashSet<String> ();
		for (String v : values)
			set.add (v);
		return set;
	}
}
