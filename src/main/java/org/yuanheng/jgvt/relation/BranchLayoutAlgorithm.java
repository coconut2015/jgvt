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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;

import org.yuanheng.jgvt.Main;

/**
 * Assigns a row (y) and a column (x) to every node.  Each branch is drawn in
 * a single column, and the main branch is always column 0.
 * <p>
 * Rows are assigned in one of two ways:
 * <ul>
 * <li><b>Compact</b> (ClearCase style): the nodes of a branch take
 * consecutive rows, starting right below the node it branches off from.
 * The graph is short, but rows do not follow the history, so a merge arrow
 * may point upward.</li>
 * <li><b>Ordered</b>: each node is placed one row below the lowest of its
 * parents (longest path layering).  Every arrow points downward; branches
 * have gaps where they wait for merged-in work, and the graph is taller.</li>
 * </ul>
 * Columns are then assigned by sweeping the branches in the order of their
 * first row and giving each the lowest free column (interval graph
 * coloring).  This uses the fewest columns possible for the rows: the
 * maximum number of branches that overlap in rows.  With few columns,
 * branches also stay close to the branch they start from.  A branch may be
 * placed left of its parent; requiring it to be on the right made graphs of
 * large repositories tens of times wider.
 *
 * @author	Heng Yuan
 */
public class BranchLayoutAlgorithm
{
	public static void layoutBranches (RelationTree tree)
	{
		layoutBranches (tree, ProgressListener.NONE);
	}

	/**
	 * Lays out the tree using the row style of the preference.
	 */
	public static void layoutBranches (RelationTree tree, ProgressListener listener)
	{
		layoutBranches (tree, Main.pref.getOrderedRows (), listener);
	}

	/**
	 * @param	tree
	 *			the tree to lay out
	 * @param	orderedRows
	 *			true to place each node below all of its parents.  false for
	 *			compact rows where each branch takes consecutive rows.
	 * @param	listener
	 *			progress listener
	 */
	public static void layoutBranches (RelationTree tree, boolean orderedRows, ProgressListener listener)
	{
		if (tree.size () == 0)
		{
			return;
		}

		for (RelationNode node : tree.getNodes ())
		{
			node.resetLayout ();
		}
		// sort for a deterministic result
		ArrayList<RelationBranch> branches = new ArrayList<RelationBranch> (tree.getBranchSet ());
		Collections.sort (branches);
		for (RelationBranch branch : branches)
		{
			branch.resetLayout ();
		}
		RelationBranch mainBranch = tree.getStartNode ().getRelationBranch ();

		listener.progress ("Laying out branches", 0, 0);
		if (orderedRows)
		{
			assignOrderedRows (tree);
		}
		else
		{
			assignCompactRows (mainBranch, branches);
		}
		assignColumns (mainBranch, branches, listener);
		setRelations (tree);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Rows
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * Places each node one row below the lowest of its parents.
	 */
	private static void assignOrderedRows (RelationTree tree)
	{
		IdentityHashMap<RelationNode, Integer> pending = new IdentityHashMap<RelationNode, Integer> ();
		ArrayDeque<RelationNode> queue = new ArrayDeque<RelationNode> ();
		for (RelationNode node : tree.getNodes ())
		{
			node.getLayoutInfo ().setY (0);
			int count = node.getParents ().length;
			pending.put (node, count);
			if (count == 0)
			{
				queue.add (node);
			}
		}
		// Kahn's topological order: a node is processed after all of its
		// parents, so its row is final by then.
		while (!queue.isEmpty ())
		{
			RelationNode node = queue.poll ();
			int row = node.getLayoutInfo ().getY ();
			for (RelationNode child : node.getChildren ())
			{
				LayoutInfo info = child.getLayoutInfo ();
				if (info.getY () < row + 1)
				{
					info.setY (row + 1);
				}
				int count = pending.get (child) - 1;
				pending.put (child, count);
				if (count == 0)
				{
					queue.add (child);
				}
			}
		}
	}

	/**
	 * Each branch takes consecutive rows starting right below the node it
	 * branches off from.  The main branch starts at row 0.
	 */
	private static void assignCompactRows (RelationBranch mainBranch, List<RelationBranch> branches)
	{
		HashSet<RelationBranch> placed = new HashSet<RelationBranch> ();
		ArrayDeque<RelationBranch> queue = new ArrayDeque<RelationBranch> ();
		placeRows (mainBranch, 0, placed, queue);

		for (;;)
		{
			// branches that start from a node of a placed branch
			while (!queue.isEmpty ())
			{
				RelationBranch branch = queue.poll ();
				for (RelationNode node : branch.getOrderedList ())
				{
					for (RelationNode child : node.getChildren ())
					{
						RelationBranch childBranch = child.getRelationBranch ();
						if (childBranch == branch || placed.contains (childBranch))
							continue;
						if (child == childBranch.getFirst () && child.getParents ()[0] == node)
						{
							placeRows (childBranch, node.getLayoutInfo ().getY () + 1, placed, queue);
						}
					}
				}
			}

			// Anchor a remaining branch: below any placed parent of its first
			// node, or (for a branch that starts from a root commit) right
			// above the first placed child of its nodes.
			RelationBranch next = null;
			int start = 0;
			for (RelationBranch branch : branches)
			{
				if (placed.contains (branch))
					continue;
				Integer anchor = getCompactAnchor (branch, placed);
				if (anchor != null)
				{
					next = branch;
					start = anchor;
					break;
				}
			}
			if (next == null)
			{
				for (RelationBranch branch : branches)
				{
					if (!placed.contains (branch))
					{
						next = branch;
						start = 0;
						break;
					}
				}
			}
			if (next == null)
				break;
			placeRows (next, start, placed, queue);
		}
	}

	private static Integer getCompactAnchor (RelationBranch branch, HashSet<RelationBranch> placed)
	{
		List<RelationNode> nodes = branch.getOrderedList ();
		for (RelationNode parent : nodes.get (0).getParents ())
		{
			if (placed.contains (parent.getRelationBranch ()))
				return parent.getLayoutInfo ().getY () + 1;
		}
		for (int index = 0; index < nodes.size (); ++index)
		{
			for (RelationNode child : nodes.get (index).getChildren ())
			{
				RelationBranch childBranch = child.getRelationBranch ();
				if (childBranch != branch && placed.contains (childBranch))
					return Math.max (0, child.getLayoutInfo ().getY () - index - 1);
			}
		}
		return null;
	}

	private static void placeRows (RelationBranch branch, int start, HashSet<RelationBranch> placed, ArrayDeque<RelationBranch> queue)
	{
		int row = start;
		for (RelationNode node : branch.getOrderedList ())
		{
			node.getLayoutInfo ().setY (row++);
		}
		placed.add (branch);
		queue.add (branch);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Columns
	//
	//////////////////////////////////////////////////////////////////////

	private static int firstRow (RelationBranch branch)
	{
		return branch.getFirst ().getLayoutInfo ().getY ();
	}

	private static int lastRow (RelationBranch branch)
	{
		return branch.getLast ().getLayoutInfo ().getY ();
	}

	/**
	 * Sweeps the branches by their first row.  Each branch gets the lowest
	 * column that is free over its rows.  Column 0 is reserved for the main
	 * branch.
	 */
	private static void assignColumns (RelationBranch mainBranch, List<RelationBranch> branches, ProgressListener listener)
	{
		final String task = "Laying out branches";
		HashMap<RelationBranch, Integer> columns = new HashMap<RelationBranch, Integer> ();
		// the last row taken in each column.  Since branches are processed
		// by their first row, a column is free for a branch if its last
		// taken row is above the branch's first row.
		ArrayList<Integer> lastTaken = new ArrayList<Integer> ();
		lastTaken.add (lastRow (mainBranch));
		setColumn (mainBranch, 0, columns);

		ArrayList<RelationBranch> order = new ArrayList<RelationBranch> (branches);
		order.remove (mainBranch);
		Collections.sort (order, new Comparator<RelationBranch> ()
		{
			@Override
			public int compare (RelationBranch b1, RelationBranch b2)
			{
				int r1 = firstRow (b1);
				int r2 = firstRow (b2);
				if (r1 != r2)
					return r1 < r2 ? -1 : 1;
				return b1.compareTo (b2);
			}
		});

		int done = 0;
		for (RelationBranch branch : order)
		{
			int start = firstRow (branch);
			int end = lastRow (branch);
			int column = 1;
			while (column < lastTaken.size () && lastTaken.get (column) >= start)
			{
				++column;
			}
			if (column == lastTaken.size ())
				lastTaken.add (end);
			else
				lastTaken.set (column, end);
			setColumn (branch, column, columns);

			if ((++done & 0x3f) == 0)
				listener.progress (task, done, order.size ());
		}
	}

	private static void setColumn (RelationBranch branch, int column, HashMap<RelationBranch, Integer> columns)
	{
		columns.put (branch, column);
		for (RelationNode node : branch.getOrderedList ())
		{
			node.getLayoutInfo ().setX (column);
		}
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Edge types
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * Sets the type of each edge: CHILD within a branch, BRANCH from the
	 * node a branch starts from (parent 0 of its first node), and MERGE
	 * otherwise.
	 */
	private static void setRelations (RelationTree tree)
	{
		for (RelationNode node : tree.getNodes ())
		{
			RelationNode[] parents = node.getParents ();
			for (int i = 0; i < parents.length; ++i)
			{
				RelationNode parent = parents[i];
				RelationType type;
				if (parent.getRelationBranch () == node.getRelationBranch ())
					type = RelationType.CHILD;
				else if (i == 0)
					type = RelationType.BRANCH;
				else
					type = RelationType.MERGE;
				node.setRelation (parent, type);
			}
		}
	}
}
