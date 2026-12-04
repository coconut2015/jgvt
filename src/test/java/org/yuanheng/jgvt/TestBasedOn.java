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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.merge.MergeStrategy;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.relation.ProgressListener;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * The filter mode: the parents or the children of a commit, within the commits
 * shown.
 *
 * @author	Heng Yuan
 */
public class TestBasedOn
{
	private static void deleteTree (File file)
	{
		File[] children = file.listFiles ();
		if (children != null)
		{
			for (File child : children)
				deleteTree (child);
		}
		file.delete ();
	}

	private static void write (File file, String text) throws IOException
	{
		file.getParentFile ().mkdirs ();
		Files.write (file.toPath (), text.getBytes (StandardCharsets.UTF_8));
	}

	private static RevCommit commit (Git git, String message) throws Exception
	{
		git.add ().addFilepattern (".").call ();
		return git.commit ().setMessage (message)
			.setAuthor ("Alice", "alice@example.com").setCommitter ("Alice", "alice@example.com").call ();
	}

	private static Set<ObjectId> ids (Iterable<RelationNode> nodes)
	{
		Set<ObjectId> set = new HashSet<ObjectId> ();
		for (RelationNode node : nodes)
			set.add (node.getCommit ().getId ());
		return set;
	}

	private static Set<ObjectId> set (ObjectId... ids)
	{
		Set<ObjectId> set = new HashSet<ObjectId> ();
		Collections.addAll (set, ids);
		return set;
	}

	private static RelationNode node (RelationTree tree, ObjectId id)
	{
		for (RelationNode node : tree.getNodes ())
		{
			if (node.getCommit ().getId ().equals (id))
				return node;
		}
		throw new AssertionError ("not in the tree: " + id.name ());
	}

	private static RelationTree buildTree (GitRepo repo, Set<ObjectId> visible) throws Exception
	{
		List<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RevCommit commit : visible == null ? repo.getCommitLogs (null, null) : repo.getCommitLogsIn (visible, null))
			commits.add (commit);
		RelationTree tree = new RelationTree ();
		tree.addNodes (commits, repo, ProgressListener.NONE);
		return tree;
	}

	@Test
	public void testParentsAndChildren () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filter-mode-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File file = new File (git.getRepository ().getWorkTree (), "a.txt");
			write (file, "0\n");
			RevCommit c0 = commit (git, "c0");
			write (file, "1\n");
			RevCommit c1 = commit (git, "c1");

			// feature branch based on c1
			git.checkout ().setCreateBranch (true).setName ("feature").call ();
			write (file, "f1\n");
			RevCommit f1 = commit (git, "f1");

			// master continues from c1
			git.checkout ().setName ("master").call ();
			write (file, "m1\n");
			RevCommit m1 = commit (git, "m1");

			// the feature branch merges master
			git.checkout ().setName ("feature").call ();
			git.merge ().include (git.getRepository ().resolve ("master")).setStrategy (MergeStrategy.OURS).call ();
			ObjectId merge = git.getRepository ().resolve ("HEAD");

			// unrelated history
			git.checkout ().setOrphan (true).setName ("other").call ();
			File other = new File (git.getRepository ().getWorkTree (), "x.txt");
			write (other, "x\n");
			RevCommit x0 = commit (git, "x0");

			GitRepo repo = new GitRepo (dir);
			RelationTree full = buildTree (repo, null);

			// the children of c1: itself and everything after it
			Set<ObjectId> children = ids (Controller.reachable (node (full, c1.getId ()), true));
			Assert.assertEquals (set (c1.getId (), f1.getId (), m1.getId (), merge), children);

			// the parents of the merge: itself and everything before it
			Set<ObjectId> parents = ids (Controller.reachable (node (full, merge), false));
			Assert.assertEquals (set (merge, f1.getId (), m1.getId (), c1.getId (), c0.getId ()), parents);
			Assert.assertFalse (parents.contains (x0.getId ()));

			// narrowing: keep only the parents of the merge within the children of c1
			RelationTree narrowed = buildTree (repo, children);
			Set<ObjectId> narrowedParents = ids (Controller.reachable (node (narrowed, merge), false));
			Assert.assertEquals (set (merge, f1.getId (), m1.getId (), c1.getId ()), narrowedParents);
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
