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

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.GitRepo;

/**
 * @author	Heng Yuan
 */
public class RelationTree
{
	private String m_currentBranch;
	private final Map<ObjectId, RelationNode> m_nodeMap;
	private RelationNode m_startNode;

	public RelationTree ()
	{
		m_nodeMap = new HashMap<ObjectId, RelationNode> ();
	}

	public int size ()
	{
		return m_nodeMap.size ();
	}

	public void clear ()
	{
		m_nodeMap.clear ();
	}

	private RelationNode getNode (RevCommit commit, GitRepo gitRepo) throws GitAPIException
	{
		ObjectId commitId = commit.getId ();
		RelationNode node = m_nodeMap.get (commitId);
		if (node == null)
		{
			node = new RelationNode (commit);
			m_nodeMap.put (commit.getId (), node);

			List<Ref> tags = gitRepo.getTagMap ().get (commitId);
			if (tags != null)
			{
				for (Ref tag : tags)
					node.addTag (tag);
			}
			List<Ref> branches = gitRepo.getBranchMap ().get (commitId);
			if (branches != null)
			{
				for (Ref branch : branches)
					node.addBranch (branch);
			}
		}
		return node;
	}

	/**
	 * Finds the listed commits that an unlisted commit leads to, following
	 * its ancestors through unlisted commits.  The result is kept in
	 * {@code nearest} for the commit and for the commits passed on the way.
	 */
	private static void findNearest (RevCommit start, Set<ObjectId> listed, Map<ObjectId, List<RevCommit>> nearest)
	{
		ArrayDeque<RevCommit> stack = new ArrayDeque<RevCommit> ();
		stack.push (start);
		while (!stack.isEmpty ())
		{
			RevCommit top = stack.peek ();
			if (nearest.containsKey (top.getId ()))
			{
				stack.pop ();
				continue;
			}
			// the parents must be known before the commit itself
			boolean ready = true;
			for (RevCommit parent : top.getParents ())
			{
				if (!listed.contains (parent.getId ()) && !nearest.containsKey (parent.getId ()))
				{
					stack.push (parent);
					ready = false;
				}
			}
			if (!ready)
				continue;
			stack.pop ();

			ArrayList<RevCommit> result = new ArrayList<RevCommit> ();
			for (RevCommit parent : top.getParents ())
			{
				if (listed.contains (parent.getId ()))
					result.add (parent);
				else
					result.addAll (nearest.get (parent.getId ()));
			}
			nearest.put (top.getId (), result);
		}
	}

	/**
	 * Add nodes to the tree.
	 *
	 * @param	commitLogs
	 *			a list of git commits
	 * @param	gitRepo
	 * 			the git repo
	 * @throws	GitAPIException
	 * 			in case of git error
	 */
	public void addNodes (Iterable<RevCommit> commitLogs, GitRepo gitRepo) throws GitAPIException
	{
		addNodes (commitLogs, gitRepo, ProgressListener.NONE);
	}

	/**
	 * Add nodes to the tree, reporting the number of commits read.
	 *
	 * @param	commitLogs
	 *			a list of git commits
	 * @param	gitRepo
	 * 			the git repo
	 * @param	listener
	 *			the progress listener
	 * @throws	GitAPIException
	 * 			in case of git error
	 */
	public void addNodes (Iterable<RevCommit> commitLogs, GitRepo gitRepo, ProgressListener listener) throws GitAPIException
	{
		// The commits may have been filtered.  A parent that is not in the list
		// is skipped, and the commit is linked to the nearest listed ancestors.
		ArrayList<RevCommit> commits = new ArrayList<RevCommit> ();
		HashSet<ObjectId> listed = new HashSet<ObjectId> ();
		for (RevCommit commit : commitLogs)
		{
			commits.add (commit);
			listed.add (commit.getId ());
		}

		HashMap<ObjectId, List<RevCommit>> nearest = new HashMap<ObjectId, List<RevCommit>> ();
		int count = 0;
		for (RevCommit commit : commits)
		{
			if ((++count & 0x3ff) == 0)
				listener.progress ("Reading commits", count, 0);
			RelationNode node = getNode (commit, gitRepo);

			HashSet<ObjectId> linked = new HashSet<ObjectId> ();
			for (RevCommit parentCommit : commit.getParents ())
			{
				List<RevCommit> targets;
				if (listed.contains (parentCommit.getId ()))
				{
					targets = Collections.singletonList (parentCommit);
				}
				else
				{
					findNearest (parentCommit, listed, nearest);
					targets = nearest.get (parentCommit.getId ());
				}
				for (RevCommit target : targets)
				{
					if (linked.add (target.getId ()))
						node.addParent (getNode (target, gitRepo));
				}
			}
		}

		// sort the children
		for (RelationNode node : getNodes ())
		{
			RelationNode[] children = node.getChildren ();
			if (children.length > 1)
			{
				Arrays.sort (children, RelationNode.sortByDateComparator);
			}
		}
	}

	/**
	 * @return	the full name of the checked-out branch, or null.
	 */
	public String getCurrentBranch ()
	{
		return m_currentBranch;
	}

	public void setCurrentBranch (String currentBranch)
	{
		m_currentBranch = currentBranch;
	}

	public RelationNode getNode (ObjectId id)
	{
		return m_nodeMap.get (id);
	}

	public RelationNode getNode (RevCommit commit)
	{
		return m_nodeMap.get (commit.getId ());
	}

	public Collection<RelationNode> getNodes ()
	{
		return m_nodeMap.values ();
	}

	public void resetVisit ()
	{
		for (RelationNode node : m_nodeMap.values ())
		{
			node.resetVisit ();
		}
	}

	public List<RelationNode> getRoots ()
	{
		ArrayList<RelationNode> rootNodes = new ArrayList<RelationNode> ();

		for (RelationNode node : m_nodeMap.values ())
		{
			if (node.getParents ().length == 0)
				rootNodes.add (node);
		}
		return rootNodes;
	}

	public List<RelationNode> getLeaves ()
	{
		ArrayList<RelationNode> rootNodes = new ArrayList<RelationNode> ();

		for (RelationNode node : m_nodeMap.values ())
		{
			if (node.getChildren ().length == 0)
				rootNodes.add (node);
		}
		return rootNodes;
	}

	/**
	 * Find all the branches in the tree.
	 *
	 * @return	all the unique branches in the tree.
	 */
	public HashSet<RelationBranch> getBranchSet ()
	{
		// scan and put all the branches in a list
		HashSet<RelationBranch> branchSet = new HashSet<RelationBranch> ();
		for (RelationNode node : getNodes ())
		{
			branchSet.add (node.getRelationBranch ());
		}
		return branchSet;
	}

	public RelationNode getStartNode ()
	{
		return m_startNode;
	}

	public void setStartNode (RelationNode startNode)
	{
		m_startNode = startNode;
	}
}
