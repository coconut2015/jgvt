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

import java.util.*;

import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Debug;
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.relation.discovery.DiscoveryAlgorithm;
import org.yuanheng.jgvt.relation.discovery.DiscoveryAlgorithmManager;
import org.yuanheng.jgvt.relation.discovery.DiscoveryUtils;

/**
 * I am primarily using the following GitHub repos to learn the branch patterns:
 * <p>
 * <ul>
 * <li>SQLite JDBC Driver: https://github.com/xerial/sqlite-jdbc
 * <li>React: https://github.com/facebook/react
 * </ul>
 *
 * @author	Heng Yuan
 */
public class BranchDiscoveryAlgorithm
{
	/**
	 * Infer branches from the tree nodes, and a list of important branches.
	 *
	 * @param	tree
	 * 			relation tree
	 * @param	startNode
	 * 			the main branch start node.
	 * @param	editList
	 * 			a list of nodes which should be part of the parent branch.
	 */
	public static void inferBranches (RelationTree tree, RelationEditList editList, BranchLog log)
	{
		inferBranches (tree, editList, log, ProgressListener.NONE);
	}

	/**
	 * Same as {@link #inferBranches(RelationTree, RelationEditList, BranchLog)}
	 * but reports progress.
	 */
	public static void inferBranches (RelationTree tree, RelationEditList editList, BranchLog log, ProgressListener listener)
	{
		if (tree.size () == 0)
			return;

		final String task = "Discovering branches";
		listener.progress (task, 0, 0);

		// See if we can trace from the main branch and collect branches.
		discoverInitialBranches (tree.getStartNode (), true, editList);

		// Now find remaining nodes with multiple parents.
		ArrayList<RelationNode> multiParentNodes = new ArrayList<RelationNode> ();
		for (RelationNode node : tree.getNodes ())
		{
			if (node.isVisited ())
				continue;
			if (node.getParents ().length > 1)
			{
				multiParentNodes.add (node);
			}
		}
		Collections.sort (multiParentNodes, RelationNode.sortByDateComparator);
		int done = 0;
		for (RelationNode node : multiParentNodes)
		{
			if ((++done & 0xff) == 0)
				listener.progress (task, done, multiParentNodes.size ());
			if (node.isVisited ())
				continue;
			discoverInitialBranches (node, false, editList);
		}

		// find any remaining branches starting from leaves.
		List <RelationNode> leaves = tree.getLeaves ();
		Collections.sort (leaves, RelationNode.sortByDateComparator);
		done = 0;
		for (RelationNode node : leaves)
		{
			if ((++done & 0xff) == 0)
				listener.progress (task, done, leaves.size ());
			if (node.isVisited ())
				continue;
			discoverInitialBranches (node, false, editList);
		}

		mergeBranches (tree, log, listener);
	}

	/**
	 * Discover the initial branches by having the the start (i.e. last node)
	 * of the main branch.  Once the main branch is set, we can discover
	 * side branches.
	 *
	 * @param	startNode
	 * 			the last node of the main branch
	 * @param	reachRoot
	 * 			should reaching root via parent 0 be the goal of the initial search
	 * @param	editList
	 * 			a list of nodes which should be part of the parent branch.
	 */
	private static void discoverInitialBranches (RelationNode startNode, boolean reachRoot, RelationEditList editList)
	{
		ArrayList<RelationNode> stack = new ArrayList<RelationNode> ();
		editList = (RelationEditList) editList.clone ();

		// initiate the tree with the main branch on the left.
		RelationNode node = startNode;
		RelationBranch mainBranch = new RelationBranch (startNode);
		for (;;)
		{
			stack.add (node);
			RelationNode[] parents = node.getParents ();
			if (parents.length == 0)
			{
				break;
			}

			int joinParent = editList.getJoinParent (node.getCommit ());
			if (joinParent >= 0 && joinParent < parents.length)
			{
				editList.remove (node.getCommit ());

				RelationNode parentNode = parents[joinParent];
				RelationBranch parentBranch = parentNode.getRelationBranch ();
				if (parentBranch != null)
				{
					if (DiscoveryUtils.isLastInBranch (parentNode))
					{
						joinParent (node, parentNode);
						if (!mainBranch.mergeParent (parentBranch))
						{
							Debug.println ("Unable to apply edit list: " + CommitUtils.getName (node));
						}
					}
					else
					{
						Debug.println ("Unable to apply edit list: " + CommitUtils.getName (node));
					}
					break;
				}

				// The edit list takes precedence over the stop conditions
				// below since the user explicitly asked for this join.
				joinParent (node, parentNode);
				node = parentNode;
				mainBranch.add (node);
				continue;
			}

			RelationNode parentNode = parents[0];
			if (parentNode.getRelationBranch () != null)
			{
				break;
			}
			if (!reachRoot &&
				(parents.length > 1 ||
				 parentNode.getChildren ().length > 1))
			{
				break;
			}

			// set this child as the parent's first
			parentNode.setNthChild (node, 0);
			node = parentNode;
			mainBranch.add (node);
		}

		// now walk the tree
		while (stack.size () > 0)
		{
			node = stack.remove (stack.size () - 1);
			RelationBranch branch = node.getRelationBranch ();
			if (node.isVisited ())
				continue;

			if (branch == null)
			{
				branch = new RelationBranch (node);
			}
			node.visit ();

			RelationNode[] parents = node.getParents ();
			boolean joined = false;
			int joinParent = editList.getJoinParent (node.getCommit ());
			if (joinParent >= 0 && joinParent < parents.length)
			{
				editList.remove (node.getCommit ());

				RelationNode parentNode = parents[joinParent];
				RelationBranch parentBranch = parentNode.getRelationBranch ();
				if (parentBranch == null)
				{
					joinParent (node, parentNode);
					branch.add (parentNode);
					stack.add (parentNode);
					joined = true;
				}
				else if (parentBranch != branch &&
						 DiscoveryUtils.isLastInBranch (parentNode))
				{
					joinParent (node, parentNode);
					joined = branch.mergeParent (parentBranch);
					if (!joined)
					{
						Debug.println ("Unable to apply edit list: " + CommitUtils.getName (node));
					}
				}
				else
				{
					Debug.println ("Unable to apply edit list: " + CommitUtils.getName (node));
				}
			}

			if (joined)
			{
				// The joined parent is handled.  The remaining parents
				// still need to be visited, or nodes only reachable through
				// them would never get a branch.
				pushNewBranches (node, stack);
			}
			else if (parents.length == 1 &&
					 parents[0].getChildren ().length == 1 &&
					 parents[0].getRelationBranch () == null)
			{
				branch.add (parents[0]);
				stack.add (parents[0]);
			}
			else
			{
				pushNewBranches (node, stack);
			}
		}
	}

	/**
	 * Makes parentNode the parent 0 of node, and node the child 0 of
	 * parentNode.
	 *
	 * @param	node
	 *			the child node
	 * @param	parentNode
	 *			the parent to join.
	 */
	private static void joinParent (RelationNode node, RelationNode parentNode)
	{
		node.moveParentToFront (parentNode);
		parentNode.setNthChild (node, 0);
	}

	/**
	 * Starts a new branch for each parent of the node that does not have a
	 * branch yet, and schedules it to be visited.
	 */
	private static void pushNewBranches (RelationNode node, ArrayList<RelationNode> stack)
	{
		for (RelationNode parent : node.getParents ())
		{
			if (parent.getRelationBranch () != null)
			{
				continue;
			}
			new RelationBranch (parent);
			stack.add (parent);
		}
	}

	public static void mergeBranches (RelationTree tree, BranchLog log)
	{
		mergeBranches (tree, log, ProgressListener.NONE);
	}

	/**
	 * Same as {@link #mergeBranches(RelationTree, BranchLog)} but reports
	 * progress.
	 */
	public static void mergeBranches (RelationTree tree, BranchLog log, ProgressListener listener)
	{
		int iteration = 0;

		@SuppressWarnings ("unchecked")
		HashSet<RelationBranch>[] branchSets = (HashSet<RelationBranch>[]) new HashSet<?>[2];
		branchSets[0] = tree.getBranchSet ();
		branchSets[1] = new HashSet<RelationBranch> ();

		@SuppressWarnings ("unchecked")
		HashSet<RelationBranch>[] singleNodeBranchSets = (HashSet<RelationBranch>[]) new HashSet<?>[2];
		singleNodeBranchSets[0] = new HashSet<RelationBranch> ();
		singleNodeBranchSets[1] = new HashSet<RelationBranch> ();
		for (RelationNode node : tree.getNodes ())
		{
			if (node.getRelationBranch ().size () == 1)
				singleNodeBranchSets[0].add (node.getRelationBranch ());
		}

		// first do only safe searches
		int index = 0;
		Debug.println ("safe searches only");
		Debug.println ("index: " + index + ": " + branchSets[index].size ());
		int maxIterations = getMaxIterations (branchSets[index]);
		int phaseIteration = 0;
		while (branchSets[index].size () > 0)
		{
			// Each productive pass normally merges at least one branch, so the
			// loop ends well before this.  The cap guards against algorithms
			// that move nodes between branches without reducing their count.
			if (++phaseIteration > maxIterations)
			{
				Debug.println ("Stopping branch merging after " + maxIterations + " iterations.");
				break;
			}
			listener.progress ("Merging branches, pass " + (iteration + 1), 0, 0);
			int nextIndex = 1 - index;
			branchSets[nextIndex].clear ();
			Debug.println ("index: " + index + ": " + branchSets[index].size ());

			branchSets[index].addAll (singleNodeBranchSets[index]);

			for (DiscoveryAlgorithm algorithm : DiscoveryAlgorithmManager.getInstance ().getList (0))
			{
				algorithm.discover (branchSets[index], branchSets[nextIndex], iteration, log);
			}

			/////////////////////////////////////////////////////////////
			// end of algorithms
			/////////////////////////////////////////////////////////////
			singleNodeBranchSets[nextIndex].clear ();
			for (RelationBranch branch : singleNodeBranchSets[index])
			{
				if (branch.size () == 1)
					singleNodeBranchSets[nextIndex].add (branch);
			}
			index = nextIndex;
			expandSearch(branchSets[index]);

			++iteration;
		}

		// then do both safe and unsafe searches
		index = 0;
		branchSets[0] = tree.getBranchSet ();
		branchSets[1].clear ();
		singleNodeBranchSets[0].clear ();
		singleNodeBranchSets[1].clear ();
		for (RelationNode node : tree.getNodes ())
		{
			if (node.getRelationBranch ().size () == 1)
				singleNodeBranchSets[0].add (node.getRelationBranch ());
		}
		Debug.println ("safe + unsafe searches");
		Debug.println ("index: " + index + ": " + branchSets[index].size ());
		maxIterations = getMaxIterations (branchSets[index]);
		phaseIteration = 0;
		while (branchSets[index].size () > 0)
		{
			// Each productive pass normally merges at least one branch, so the
			// loop ends well before this.  The cap guards against algorithms
			// that move nodes between branches without reducing their count.
			if (++phaseIteration > maxIterations)
			{
				Debug.println ("Stopping branch merging after " + maxIterations + " iterations.");
				break;
			}
			listener.progress ("Merging branches, pass " + (iteration + 1), 0, 0);
			int nextIndex = 1 - index;
			branchSets[nextIndex].clear ();
			Debug.println ("index: " + index + ": " + branchSets[index].size ());

			branchSets[index].addAll (singleNodeBranchSets[index]);

			for (int level = 0; level < 2; ++level)
			{
				for (DiscoveryAlgorithm algorithm : DiscoveryAlgorithmManager.getInstance ().getList (level))
				{
					algorithm.discover (branchSets[index], branchSets[nextIndex], iteration, log);
				}
			}


			/////////////////////////////////////////////////////////////
			// end of algorithms
			/////////////////////////////////////////////////////////////
			singleNodeBranchSets[nextIndex].clear ();
			for (RelationBranch branch : singleNodeBranchSets[index])
			{
				if (branch.size () == 1)
					singleNodeBranchSets[nextIndex].add (branch);
			}
			index = nextIndex;
			expandSearch(branchSets[index]);

			++iteration;
		}

		if (Main.configs.debug)
		{
			for (RelationNode node : tree.getNodes ())
			{
				RelationBranch branch = node.getRelationBranch ();
				if (node == branch.getFirst () ||
					node == branch.getLast ())
				{
					if (node.getCommit ().getFullMessage ().startsWith ("Merge"))
					{
						Debug.println ("Investigate: " + CommitUtils.getName (node));
					}
				}
			}
		}
		tree.resetVisit ();
	}

	/**
	 * @param	branches
	 *			the branches at the start of a merge phase.
	 * @return	the maximum number of iterations for the phase.
	 */
	private static int getMaxIterations (Set<RelationBranch> branches)
	{
		return branches.size () * 2 + 10;
	}

	/**
	 * We need to expand the search since the branchSet only contains the ones
	 * just got modified.  We need to include parents and children the modified
	 * branches.
	 *
	 * @param	branchSet
	 *			the modified branches
	 */
	private static void expandSearch (Set<RelationBranch> branchSet)
	{
		HashSet<RelationBranch> expandSet = new HashSet<RelationBranch> ();

		for (RelationBranch branch: branchSet)
		{
			if (branch.size () == 0)
				continue;

			RelationNode firstNode = branch.getFirst ();
			for (RelationNode parent : firstNode.getParents ())
			{
				expandSet.add (parent.getRelationBranch ());
			}
			RelationNode lastNode = branch.getLast ();
			for (RelationNode child : lastNode.getChildren ())
			{
				expandSet.add (child.getRelationBranch ());
			}
		}

		branchSet.addAll (expandSet);
	}
}
