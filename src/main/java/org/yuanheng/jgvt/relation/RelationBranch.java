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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Debug;

/**
 * @author	Heng Yuan
 */
public class RelationBranch implements Comparable<RelationBranch>
{
	/**
	 * The next branch id.  Branch ids are the hash codes of branches, so
	 * they determine the iteration order of the branch sets used by the
	 * discovery algorithms, and with it the results.  The counter is reset
	 * for each tree (see {@link #resetIds()}) so that building the same
	 * tree always gives the same result, regardless of what was built
	 * before in the same process.
	 */
	private static int s_id = 0;

	/**
	 * Restarts branch numbering from 0.  Called when a new tree is built.
	 */
	static void resetIds ()
	{
		s_id = 0;
	}

	private final int m_id;
	private final Set<RelationNode> m_nodes = new HashSet<RelationNode> ();
	private final LayoutInfo m_layoutInfo = new LayoutInfo ();
	private ArrayList<RelationNode> m_orderedList;

	public RelationBranch (RelationNode node)
	{
		m_id = s_id++;
		add (node);
	}

	public int size ()
	{
		return m_nodes.size ();
	}

	public boolean has (RelationNode node)
	{
		return m_nodes.contains (node);
	}

	public void add (RelationNode node)
	{
		RelationBranch otherBranch = node.getRelationBranch ();
		if (otherBranch != null)
		{
			if (otherBranch == this)
			{
				return;
			}

			if (otherBranch.has (node))
			{
				otherBranch.remove (node);
			}
		}
		node.setRelationBranch (this);
		m_nodes.add (node);
		m_orderedList = null;

		if (node.getWeight () < getWeight ())
		{
			setWeight (node.getWeight ());
		}
	}

	public void remove (RelationNode node)
	{
		m_nodes.remove (node);
		node.setRelationBranch (null);
		m_orderedList = null;
	}

	private void merge (RelationBranch otherBranch)
	{
		ArrayList<RelationNode> nodes = new ArrayList<RelationNode> ();
		nodes.addAll (otherBranch.m_nodes);
		for (RelationNode node : nodes)
		{
			add (node);
		}
		m_orderedList = null;
	}

	/**
	 * Joins the parent branch to this branch: the last node of the parent
	 * branch becomes parent 0 of the first node of this branch.
	 *
	 * @param	parentBranch
	 *			the branch to join.
	 * @return	true if the branches are joined.  false if the last node of
	 *			the parent branch is not a parent of the first node of this
	 *			branch, in which case nothing is changed.
	 */
	public boolean mergeParent (RelationBranch parentBranch)
	{
		return join (parentBranch, this);
	}

	/**
	 * Joins the child branch to this branch: the last node of this branch
	 * becomes parent 0 of the first node of the child branch.
	 *
	 * @param	childBranch
	 *			the branch to join.
	 * @return	true if the branches are joined.  false if the last node of
	 *			this branch is not a parent of the first node of the child
	 *			branch, in which case nothing is changed.
	 */
	public boolean mergeChild (RelationBranch childBranch)
	{
		return join (this, childBranch);
	}

	/**
	 * Joins two branches into this branch.  A heuristic whose assumptions do
	 * not hold must not stop the tree from loading, so an impossible join is
	 * logged and skipped.
	 */
	private boolean join (RelationBranch parentBranch, RelationBranch childBranch)
	{
		RelationNode parentLast = parentBranch.getLast ();
		RelationNode childFirst = childBranch.getFirst ();
		if (parentBranch == childBranch ||
			!childFirst.moveParentToFront (parentLast))
		{
			Debug.println ("Incorrect merge skipped: " + CommitUtils.getName (parentLast) + " -> " + CommitUtils.getName (childFirst));
			return false;
		}
		merge (parentBranch == this ? childBranch : parentBranch);
		return true;
	}

	/**
	 * Gets the nodes of the branch from the first (oldest) to the last.
	 * <p>
	 * Building the list also normalizes the links inside the branch: each
	 * node (except the first) gets the previous node as its parent 0, and
	 * each node (except the last) gets the next node as its child 0.  The
	 * discovery algorithms rely on parent 0 being the in-branch link.
	 */
	public List<RelationNode> getOrderedList ()
	{
		if (m_orderedList == null)
		{
			// The first node is the one without a parent in this branch.
			RelationNode node = null;
			for (RelationNode n : m_nodes)
			{
				boolean hasParentInBranch = false;
				for (RelationNode p : n.getParents ())
				{
					if (has (p))
					{
						hasParentInBranch = true;
						break;
					}
				}
				if (!hasParentInBranch)
				{
					node = n;
					break;
				}
			}
			if (node == null)
				throw new RuntimeException ("Build ordered list failure: no first node, size = " + size ());

			ArrayList<RelationNode> list = new ArrayList<RelationNode> ();
			for (;;)
			{
				list.add (node);
				RelationNode next = null;
				for (RelationNode c : node.getChildren ())
				{
					if (has (c))
					{
						next = c;
						break;
					}
				}
				if (next == null)
					break;
				node.setNthChild (next, 0);
				next.moveParentToFront (node);
				node = next;
			}
			if (list.size () != m_nodes.size ())
				throw new RuntimeException ("Build ordered list failure: size = " + size () + ", order = " + list.size ());
			m_orderedList = list;
		}
		return m_orderedList;
	}

	public RelationNode getFirst ()
	{
		return getOrderedList ().get (0);
	}

	public RelationNode getLast ()
	{
		List<RelationNode> list = getOrderedList ();
		return list.get (list.size () - 1);
	}

	public int indexOf (RelationNode child)
	{
		return getOrderedList ().indexOf (child);
	}

	public void resetLayout ()
	{
		m_layoutInfo.reset ();
	}

	public boolean isVisited ()
	{
		return m_layoutInfo.isVisited ();
	}

	public void visit ()
	{
		m_layoutInfo.visit ();
	}

	public void resetVisit ()
	{
		m_layoutInfo.resetVisit ();
	}

	public int getWeight ()
	{
		return m_layoutInfo.getWeight ();
	}

	public void setWeight (int weight)
	{
		m_layoutInfo.setWeight (weight);
	}

	@Override
	public int hashCode ()
	{
		return m_id;
	}

	@Override
	public int compareTo (RelationBranch o)
	{
		return m_id - o.m_id;
	}

	public LayoutInfo getLayoutInfo ()
	{
		return m_layoutInfo;
	}

	public int getId ()
	{
		return m_id;
	}

	@Override
	public String toString ()
	{
		return "[" + m_id + "]";
	}
}
