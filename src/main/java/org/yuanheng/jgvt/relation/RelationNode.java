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
import java.util.Comparator;
import java.util.HashMap;

import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Utils;

/**
 * @author	Heng Yuan
 */
public class RelationNode implements Comparable<RelationNode>
{
	private final static RelationNode[] s_emptyArray = new RelationNode[0];
	private final static Ref[] s_emptyRefArray = new Ref[0];

	private final RevCommit m_commit;
	private Ref[] m_tags = s_emptyRefArray;
	private Ref[] m_branches = s_emptyRefArray;
	private String m_annotation;
	private String m_toolTip;

	private RelationNode[] m_parents = s_emptyArray;
	private RelationNode[] m_children = s_emptyArray;

	private final LayoutInfo m_layoutInfo = new LayoutInfo ();
	private RelationBranch m_relationBranch;
	/** The parent on the main line according to the merge message, or null. */
	private RelationNode m_mainParent;
	/** true while a file is shown and this commit did not change the file. */
	private boolean m_fileUnchanged;
	/** true while a file is shown and this commit is its first change in a connected part. */
	private boolean m_fileFirst;
	private final HashMap<RelationNode, RelationType> m_relationMap;

	RelationNode (RevCommit commit)
	{
		m_commit = commit;
		m_relationMap = new HashMap<RelationNode, RelationType> ();
	}

	public RevCommit getCommit ()
	{
		return m_commit;
	}

	public void addTag (Ref tag)
	{
		if (tag == null)
			return;
		m_tags = Utils.arrayAdd (Ref.class, m_tags, tag);
	}

	public void addBranch (Ref branch)
	{
		if (branch == null)
			return;
		m_branches = Utils.arrayAdd (Ref.class, m_branches, branch);
	}

	public String getAnnotation ()
	{
		if (m_annotation == null)
		{
			if (m_tags.length == 0 && m_branches.length == 0)
				return null;
			m_annotation = CommitUtils.getAnnotation (m_tags, m_branches);
		}
		return m_annotation;
	}

	public String getTooltip (int flag)
	{
		if (m_toolTip == null)
		{
			m_toolTip = CommitUtils.getToolTipString (m_commit, flag);
		}
		return m_toolTip;
	}

	/**
	 * Adds a parent.  A commit usually has at most two parents, but an
	 * octopus merge (or a commit created with plumbing commands) can have
	 * more.  Parent 0 is the one that may continue this node's branch; the
	 * other parents are drawn as merge arrows.
	 */
	public void addParent (RelationNode parent)
	{
		m_parents = Utils.arrayAdd (RelationNode.class, m_parents, parent);
		parent.addChild (this);
	}

	private void addChild (RelationNode child)
	{
		m_children = Utils.arrayAdd (RelationNode.class, m_children, child);
	}

	public RelationNode[] getParents ()
	{
		return m_parents;
	}

	public RelationNode[] getChildren ()
	{
		return m_children;
	}

	public void setNthChild (RelationNode child, int n)
	{
		if (m_children[n] == child)
			return;
		int i;
		for (i = 0; i < m_children.length; ++i)
		{
			if (m_children[i] == child)
				break;
		}

		if (n < i)
		{
			for (int j = i; j > n; --j)
			{
				m_children[j] = m_children[j - 1];
			}
			m_children[n] = child;
		}
		else if (n > i)
		{
			for (int j = i; j < n; ++j)
			{
				m_children[j] = m_children[j + 1];
			}
			m_children[n] = child;
		}
	}

	public void setRelation (RelationNode parent, RelationType type)
	{
		m_relationMap.put (parent, type);
	}

	public RelationType getRelation (RelationNode parent)
	{
		RelationType type = m_relationMap.get (parent);
		if (type != null)
		{
			return type;
		}
		if (m_parents[0] == parent)
		{
			return RelationType.CHILD;
		}
		return RelationType.MERGE;
	}

	public LayoutInfo getLayoutInfo ()
	{
		return m_layoutInfo;
	}

	public RelationBranch getRelationBranch ()
	{
		return m_relationBranch;
	}

	public void setRelationBranch (RelationBranch relationBranch)
	{
		m_relationBranch = relationBranch;
	}

	public Ref[] getBranches ()
	{
		return m_branches;
	}

	public Ref[] getTags ()
	{
		return m_tags;
	}

	/**
	 * Gets the index of a parent in the commit's original parent order.
	 * Unlike {@link #getParents()}, this order is never changed by the branch
	 * discovery algorithms, so it is the order the edit list refers to.
	 *
	 * @param	parent
	 *			a parent node
	 * @return	the index of the parent, or -1 if it is not a parent.
	 */
	public int getCommitParentIndex (RelationNode parent)
	{
		int count = m_commit.getParentCount ();
		for (int i = 0; i < count; ++i)
		{
			if (m_commit.getParent (i).equals (parent.getCommit ()))
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * Makes the specified parent parent 0 by swapping it with the current
	 * parent 0.  This works for any number of parents.
	 *
	 * @param	parent
	 *			a parent node
	 * @return	true if the parent is now parent 0.  false if it is not a
	 *			parent of this node.
	 */
	/**
	 * @return	the parent that the merge message names as the main line,
	 *			or null if the message gives no hint.  See {@link MergeHint}.
	 */
	public RelationNode getMainParent ()
	{
		return m_mainParent;
	}

	void setMainParent (RelationNode parent)
	{
		m_mainParent = parent;
	}

	/**
	 * @return	true if this commit is kept in a file history without changing
	 *			the file.  It is drawn in gray.
	 */
	public boolean isFileUnchanged ()
	{
		return m_fileUnchanged;
	}

	public void setFileUnchanged (boolean b)
	{
		m_fileUnchanged = b;
	}

	/**
	 * @return	true while a file is shown and this commit is the first change of
	 *			the file in its connected part of the graph.  It is drawn in green.
	 */
	public boolean isFileFirst ()
	{
		return m_fileFirst;
	}

	public void setFileFirst (boolean b)
	{
		m_fileFirst = b;
	}

	public boolean moveParentToFront (RelationNode parent)
	{
		for (int i = 0; i < m_parents.length; ++i)
		{
			if (m_parents[i] == parent)
			{
				if (i > 0)
				{
					m_parents[i] = m_parents[0];
					m_parents[0] = parent;
				}
				return true;
			}
		}
		return false;
	}

	public void swapParentOrder ()
	{
		if (m_parents.length == 2)
		{
			RelationNode tmp = m_parents[0];
			m_parents[0] = m_parents[1];
			m_parents[1] = tmp;
		}
	}

	public void resetLayout ()
	{
		m_layoutInfo.reset ();
		m_relationMap.clear ();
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

	public RelationNode[] canJoinParentBranch ()
	{
		if (getRelationBranch () == null ||
			getParents ().length == 0 ||
			this != getRelationBranch ().getFirst ())
		{
			return null;
		}

		// any parent that ends its branch can be joined
		ArrayList<RelationNode> nodes = new ArrayList<RelationNode> ();
		for (RelationNode parent : getParents ())
		{
			if (parent == parent.getRelationBranch ().getLast ())
			{
				nodes.add (parent);
			}
		}
		if (nodes.size () == 0)
			return null;
		return nodes.toArray (new RelationNode[nodes.size ()]);
	}

	@Override
	public int compareTo (RelationNode o)
	{
		return m_commit.compareTo (o.m_commit);
	}

	@Override
	public int hashCode ()
	{
		return m_commit.hashCode ();
	}

	public static Comparator<RelationNode> sortByWeightComparator = new Comparator<RelationNode> ()
	{
		@Override
		public int compare (RelationNode n1, RelationNode n2)
		{
			if (n1 == n2)
			{
				return 0;
			}
			if (n1.getWeight () != n2.getWeight ())
			{
				return n1.getWeight () - n2.getWeight ();
			}
			if (n1.getCommit ().getCommitTime () != n2.getCommit ().getCommitTime ())
			{
				return - (n1.getCommit ().getCommitTime () - n2.getCommit ().getCommitTime ());
			}
			return n1.getCommit ().compareTo (n2.getCommit ());
		}
	};

	public static Comparator<RelationNode> sortByDateComparator = new Comparator<RelationNode> ()
	{
		@Override
		public int compare (RelationNode o1, RelationNode o2)
		{
			return o1.getCommit ().getCommitTime () - o2.getCommit ().getCommitTime ();
		}
	};
}
