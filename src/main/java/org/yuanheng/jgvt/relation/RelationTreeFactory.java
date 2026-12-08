/*
 * Copyright (c) 2019-2026 Heng Yuan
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.GitRepo;
import org.yuanheng.jgvt.Messages;

/**
 * @author	Heng Yuan
 */
public class RelationTreeFactory
{
	/**
	 * @return	the default patterns of the important branches, in order of
	 *			importance.  Each matches the local branch and the branch of
	 *			any remote with that name, but not names such as
	 *			"feature/master".
	 */
	public static List<String> getDefaultImportantBranchNames ()
	{
		ArrayList<String> branches = new ArrayList<String> ();
		branches.add (getBranchPattern ("master"));
		branches.add (getBranchPattern ("main"));
		branches.add (getBranchPattern ("gh-pages"));
		return branches;
	}

	/**
	 * @param	name
	 *			a branch name without a remote, e.g. "main".
	 * @return	a pattern matching the full name of the local branch and of
	 *			the branch of any remote with that name.
	 */
	static String getBranchPattern (String name)
	{
		String quoted = Pattern.quote (name);
		return "refs/heads/" + quoted + "|refs/remotes/[^/]+/" + quoted;
	}

	/**
	 * Puts the remote's default branch (origin/HEAD) ahead of the default
	 * patterns, so that a repository whose main branch is "main" is not
	 * drawn around a stale "master".  Branches given by the user are used as
	 * they are.
	 *
	 * @return	the important branch patterns to use for the repository.
	 */
	static List<String> getImportantBranchNames (List<String> importantBranches, GitRepo gitRepo)
	{
		if (!importantBranches.equals (getDefaultImportantBranchNames ()))
			return importantBranches;
		String remoteDefault = gitRepo.getRemoteDefaultBranch ();
		if (remoteDefault == null)
			return importantBranches;
		ArrayList<String> branches = new ArrayList<String> ();
		branches.add (getBranchPattern (remoteDefault));
		branches.addAll (importantBranches);
		return branches;
	}

	private final GitRepo m_gitRepo;
	private final List<String> m_importantBranchNames;

	public RelationTreeFactory (GitRepo gitRepo, List<String> importantBranchNames)
	{
		m_gitRepo = gitRepo;
		m_importantBranchNames = importantBranchNames;
	}

	private static List<RelationNode> getImportantNodes (RelationTree tree, List<String> importantBranches, GitRepo gitRepo) throws GitAPIException
	{
		ArrayList<RelationNode> nodes = new ArrayList<RelationNode> ();

		if (importantBranches.size () == 0)
			return nodes;

		List<Ref> branches = gitRepo.getAllBranches ();
		for (int i = 0; i < importantBranches.size (); ++i)
		{
			Pattern p = Pattern.compile (importantBranches.get (i));
			for (Ref ref : branches)
			{
				String name = ref.getName ();
				{
					if (p.matcher (name).matches ())
					{
						RelationNode node = tree.getNode (ref.getObjectId ());
						// The branch tip may not be in the tree, e.g. when
						// only the history of a single file is shown.
						if (node != null && node.getWeight () > i)
						{
							node.setWeight (i);
							nodes.add (node);
						}
					}
				}
			}
		}
		Collections.sort (nodes, RelationNode.sortByWeightComparator);

		// now based on the order, renumber the weight
		int weight = 0;
		for (RelationNode node : nodes)
		{
			node.setWeight (weight);
			++weight;
		}

		return nodes;
	}

	/**
	 * Picks the start node of the main branch when no important branch is
	 * found in the tree: HEAD if it is in the tree, otherwise the newest
	 * commit.
	 */
	static RelationNode getDefaultStartNode (RelationTree tree, GitRepo gitRepo)
	{
		ObjectId head = gitRepo.getHead ();
		if (head != null)
		{
			RelationNode node = tree.getNode (head);
			if (node != null)
			{
				return node;
			}
		}
		return Collections.max (tree.getNodes (), RelationNode.sortByDateComparator);
	}

	/**
	 * @return	branch names of the main line used to read merge messages:
	 *			"master", "main" and the remote's default branch.
	 */
	static List<String> getMainBranchNames (GitRepo gitRepo)
	{
		ArrayList<String> names = new ArrayList<String> ();
		Collections.addAll (names, MergeHint.DEFAULT_MAIN_NAMES);
		String remoteDefault = gitRepo.getRemoteDefaultBranch ();
		if (remoteDefault != null && !names.contains (remoteDefault))
			names.add (remoteDefault);
		return names;
	}

	public RelationTree generateTree (Iterable<RevCommit> commitLogs, RelationEditList editList, BranchLog log) throws GitAPIException, IOException
	{
		return generateTree (commitLogs, editList, log, ProgressListener.NONE);
	}

	/**
	 * Builds the tree, reporting progress to the listener.
	 */
	public RelationTree generateTree (Iterable<RevCommit> commitLogs, RelationEditList editList, BranchLog log, ProgressListener listener) throws GitAPIException, IOException
	{
		RelationTree tree = new RelationTree ();
		// number the branches of this tree from 0 so that the result does
		// not depend on previously built trees.
		RelationBranch.resetIds ();

		// First pass to construct the node graph to construct basic node
		// relationship.
		listener.progress (Messages.get ("task.readingCommits"), 0, 0);
		tree.addNodes (commitLogs, m_gitRepo, listener);
		return finishTree (tree, editList, log, listener);
	}

	/**
	 * Finds the merge hints, the start node and the branches of a tree whose
	 * nodes and parents are set.
	 */
	private RelationTree finishTree (RelationTree tree, RelationEditList editList, BranchLog log, ProgressListener listener) throws GitAPIException, IOException
	{
		if (tree.getNodes ().size () == 0)
		{
			return tree;
		}

		// which parent of each merge is on the main line, from its message
		new MergeHint (getMainBranchNames (m_gitRepo)).annotate (tree, editList);

		List<RelationNode> importantNodes = getImportantNodes (tree, getImportantBranchNames (m_importantBranchNames, m_gitRepo), m_gitRepo);
		RelationNode startNode;
		if (importantNodes.size () > 0)
		{
			startNode = importantNodes.get (0);
		}
		else
		{
			startNode = getDefaultStartNode (tree, m_gitRepo);
		}
		tree.setStartNode (startNode);
		tree.setCurrentBranch (m_gitRepo.getCurrentBranch ());
		BranchDiscoveryAlgorithm.inferBranches (tree, editList, log, listener);

		// Third pass to layout the branches
		BranchLayoutAlgorithm.layoutBranches (tree, listener);

		return tree;
	}
}
