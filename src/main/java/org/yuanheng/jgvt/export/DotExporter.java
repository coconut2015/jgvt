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
package org.yuanheng.jgvt.export;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * @author	Heng Yuan
 */
public class DotExporter
{
	private final DotOptions m_options;
	/** the most commits the file may have. */
	private final int m_maxNodes;

	/**
	 * @param	maxNodes
	 *			the most commits the file may have.  {@link #save} refuses a
	 *			larger graph.
	 */
	public DotExporter (DotOptions options, int maxNodes)
	{
		m_options = options;
		m_maxNodes = maxNodes;
	}

	private String getName (RelationNode node)
	{
		return "Node" + node.getCommit ().abbreviate (m_options.abbrevLength).name ();
	}

	/** writes a chain of commits, such as "A -> B -> C", on one line.  An empty run writes nothing. */
	private void writeChain (PrintWriter pw, List<RelationNode> run)
	{
		if (run.isEmpty ())
			return;
		StringBuilder sb = new StringBuilder ("    ");
		for (int i = 0; i < run.size (); ++i)
		{
			if (i > 0)
				sb.append (" -> ");
			sb.append (getName (run.get (i)));
		}
		pw.println (sb);
	}

	public void save (File file, String graphName, RelationTree tree) throws IOException
	{
		save (file, graphName, tree, null);
	}

	/**
	 * @param	included
	 *			the commits to write, or null for all of them.  Edges to commits
	 *			that are not in the set are left out.
	 */
	public void save (File file, String graphName, RelationTree tree, Set<RelationNode> included) throws IOException
	{
		List<RelationNode> nodes = new ArrayList<RelationNode> ();
		for (RelationNode node : tree.getNodes ())
		{
			if (included == null || included.contains (node))
				nodes.add (node);
		}
		// checked before the file is opened, so that a refused export leaves no file
		ExportLimit.check (nodes.size (), m_maxNodes);

		PrintWriter pw = new PrintWriter (new FileWriter (file));
		pw.println ("digraph " + graphName + " {");

		IdentityHashMap<RelationBranch, Object> branchSet = new IdentityHashMap<RelationBranch, Object> ();
		for (RelationNode node : nodes)
		{
			RelationBranch branch = node.getRelationBranch ();
			if (branchSet.containsKey (branch))
				continue;
			branchSet.put (branch, "");
			List<RelationNode> list = branch.getOrderedList ();
			if (m_options.groupNodes)
			{
				pw.println ("  subgraph cluster_" + branch.hashCode () + " {");
			}
			else
			{
				pw.println ("  subgraph branch_" + branch.hashCode () + " {");
			}
			// a run of consecutive commits is one chain, so that no edge is
			// drawn across a commit that is left out
			List<RelationNode> run = new ArrayList<RelationNode> ();
			for (RelationNode n : list)
			{
				if (included != null && !included.contains (n))
				{
					writeChain (pw, run);
					run.clear ();
				}
				else
				{
					run.add (n);
				}
			}
			writeChain (pw, run);
			pw.println ("  }");
		}

		for (RelationNode node : nodes)
		{
			RelationBranch branch = node.getRelationBranch ();
			for (RelationNode parent : node.getParents ())
			{
				if (included != null && !included.contains (parent))
					continue;
				RelationBranch parentBranch = parent.getRelationBranch ();
				if (branch == parentBranch)
					continue;

				pw.println ("  " + getName (parent) + " -> " + getName (node));
			}
		}

		for (RelationNode node : nodes)
		{
			String annot = node.getAnnotation ();

			if (annot == null)
			{
				pw.println ("  " + getName (node) + " [ label = \"" + node.getCommit ().abbreviate (m_options.abbrevLength).name () + "\" ]");
			}
			else
			{
				pw.println ("  " + getName (node) + " [ label = \"" + annot + "\" ]");
			}
		}
		pw.println ("}");
		pw.close ();
	}
}
