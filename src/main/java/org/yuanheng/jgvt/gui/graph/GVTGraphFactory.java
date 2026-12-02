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
package org.yuanheng.jgvt.gui.graph;

import java.awt.font.LineMetrics;
import java.awt.geom.Dimension2D;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.relation.LayoutInfo;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * @author Heng Yuan
 */
public class GVTGraphFactory
{
	private final GVTGraph m_graph;

	public GVTGraphFactory (GVTGraph graph)
	{
		m_graph = graph;
	}

	/**
	 * Computes the size of a vertex that can hold the specified number of
	 * characters.
	 */
	public static Dimension2D computeBounds (int charLen)
	{
		char[] chars = new char[charLen];
		Arrays.fill (chars, 'M');
		String str = new String (chars);
		double width = Math.ceil (GVTGraph.VERTEX_FONT.getStringBounds (str, GVTGraph.FRC).getWidth ());
		LineMetrics lm = GVTGraph.VERTEX_FONT.getLineMetrics (str, GVTGraph.FRC);
		double height = lm.getAscent () + lm.getDescent ();
		final double w = width + 2 * GVTGraph.LABEL_INSET;
		final double h = height + 2 * GVTGraph.LABEL_INSET;
		return new Dimension2D ()
		{
			@Override
			public double getWidth ()
			{
				return w;
			}

			@Override
			public double getHeight ()
			{
				return h;
			}

			@Override
			public void setSize (double width, double height)
			{
				throw new UnsupportedOperationException ();
			}
		};
	}

	/**
	 * Computes the graph content for a tree.  This is the expensive part and
	 * can run on any thread.  The returned step installs the content into a
	 * graph and must run on the event dispatch thread.
	 *
	 * @param	relTree
	 *			the relation tree.
	 * @return	the step that installs the content into a graph.
	 */
	public static Consumer<GVTGraph> prepareGraphModel (RelationTree relTree)
	{
		Dimension2D vertexBound = computeBounds (Main.pref.getAbbrevLength ());
		double branchSpacing = Main.pref.getBranchSpacing ();
		double childSpacing = Main.pref.getChildSpacing ();
		double startX = Main.pref.getStartX ();
		double startY = Main.pref.getStartY ();

		int numNodes = relTree.size ();
		final RelationNode[] nodes = new RelationNode[numNodes];
		final double[] xs = new double[numNodes];
		final double[] ys = new double[numNodes];
		IdentityHashMap<RelationNode, Integer> indexMap = new IdentityHashMap<RelationNode, Integer> (numNodes * 2);

		// 1st create all the vertices
		int numEdges = 0;
		int id = 0;
		for (RelationNode node : relTree.getNodes ())
		{
			if (id == nodes.length)
				break;
			LayoutInfo layoutInfo = node.getLayoutInfo ();
			nodes[id] = node;
			xs[id] = layoutInfo.getX () * branchSpacing + startX;
			ys[id] = layoutInfo.getY () * childSpacing + startY;
			indexMap.put (node, id);
			numEdges += node.getParents ().length;
			++id;
		}
		final int finalNumNodes = id;

		// 2nd add edges
		int[] edgeSource = new int[numEdges];
		int[] edgeTarget = new int[numEdges];
		byte[] edgeType = new byte[numEdges];
		int e = 0;
		for (int i = 0; i < finalNumNodes; ++i)
		{
			RelationNode node = nodes[i];
			for (RelationNode parentNode : node.getParents ())
			{
				Integer parentId = indexMap.get (parentNode);
				if (parentId == null)
					continue;

				byte type = GVTGraph.EDGE_COMMIT;
				switch (node.getRelation (parentNode))
				{
					case MERGE:
						type = GVTGraph.EDGE_MERGE;
						break;
					case BRANCH:
						type = GVTGraph.EDGE_BRANCH;
						break;
					default:
						type = GVTGraph.EDGE_COMMIT;
						break;
				}
				edgeSource[e] = parentId;
				edgeTarget[e] = i;
				edgeType[e] = type;
				++e;
			}
		}

		final RelationNode[] finalNodes = finalNumNodes == nodes.length ? nodes : Arrays.copyOf (nodes, finalNumNodes);
		final double[] finalXs = finalNumNodes == nodes.length ? xs : Arrays.copyOf (xs, finalNumNodes);
		final double[] finalYs = finalNumNodes == nodes.length ? ys : Arrays.copyOf (ys, finalNumNodes);
		final int[] finalSource = e == numEdges ? edgeSource : Arrays.copyOf (edgeSource, e);
		final int[] finalTarget = e == numEdges ? edgeTarget : Arrays.copyOf (edgeTarget, e);
		final byte[] finalType = e == numEdges ? edgeType : Arrays.copyOf (edgeType, e);
		final double w = vertexBound.getWidth ();
		final double h = vertexBound.getHeight ();

		final String currentBranch = relTree.getCurrentBranch ();
		return graph -> graph.setGraph (finalNodes, finalXs, finalYs, w, h, finalSource, finalTarget, finalType, branchSpacing, currentBranch);
	}

	public void updateGraphModel (RelationTree relTree, int toolTipFlag)
	{
		final Consumer<GVTGraph> apply = prepareGraphModel (relTree);
		Runnable update = () ->
		{
			m_graph.setToolTipFlag (toolTipFlag);
			apply.accept (m_graph);
		};

		// The graph is only accessed in the event dispatch thread.
		if (SwingUtilities.isEventDispatchThread ())
		{
			update.run ();
		}
		else
		{
			try
			{
				SwingUtilities.invokeAndWait (update);
			}
			catch (InterruptedException ex)
			{
				Thread.currentThread ().interrupt ();
			}
			catch (java.lang.reflect.InvocationTargetException ex)
			{
				Throwable cause = ex.getCause ();
				if (cause instanceof RuntimeException)
					throw (RuntimeException)cause;
				if (cause instanceof Error)
					throw (Error)cause;
				throw new RuntimeException (cause);
			}
		}
	}
}
