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
package org.yuanheng.jgvt.gui.graph;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.GitRepo;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * @author Heng Yuan
 */
public class TestGVTGraph
{
	/**
	 * Builds a graph from the commits of this repository with random node
	 * locations and random edges.
	 */
	public static GVTGraph createGraph (int maxNodes, long seed) throws Exception
	{
		GitRepo gitRepo = new GitRepo ();
		RelationTree tree = new RelationTree ();
		tree.addNodes (gitRepo.getGit ().log ().all ().call (), gitRepo);
		gitRepo.close ();

		RelationNode[] nodes = tree.getNodes ().toArray (new RelationNode[0]);
		if (nodes.length > maxNodes)
			nodes = Arrays.copyOf (nodes, maxNodes);
		int n = nodes.length;

		Random rand = new Random (seed);
		double[] xs = new double[n];
		double[] ys = new double[n];
		for (int i = 0; i < n; ++i)
		{
			xs[i] = rand.nextInt (20) * 140 + 100;
			ys[i] = i * 50 + 50;
		}
		int numEdges = Math.max (0, n - 1) * 2;
		int[] src = new int[numEdges];
		int[] dst = new int[numEdges];
		byte[] type = new byte[numEdges];
		for (int e = 0; e < numEdges; ++e)
		{
			int t = e / 2 + 1;
			src[e] = (e % 2 == 0) ? t - 1 : rand.nextInt (t);
			dst[e] = t;
			type[e] = (byte)(e % 3);
		}

		GVTGraph graph = new GVTGraph ();
		graph.setGraph (nodes, xs, ys, 60, 19.4, src, dst, type);
		return graph;
	}

	private static int[] bruteForce (GVTGraph graph, double minX, double minY, double maxX, double maxY)
	{
		ArrayList<Integer> list = new ArrayList<Integer> ();
		Rectangle2D r = new Rectangle2D.Double ();
		for (int i = 0; i < graph.getNodeCount (); ++i)
		{
			graph.getNodePaintBounds (i, r);
			if (r.getMinX () <= maxX && r.getMaxX () >= minX && r.getMinY () <= maxY && r.getMaxY () >= minY)
				list.add (i);
		}
		int[] result = new int[list.size ()];
		for (int i = 0; i < result.length; ++i)
			result[i] = list.get (i);
		return result;
	}

	private static int[] sorted (IntList list)
	{
		int[] result = Arrays.copyOf (list.data (), list.size ());
		Arrays.sort (result);
		return result;
	}

	private static abstract class ListenerAdapter implements GVTGraphListener
	{
		@Override
		public void graphChanged (GVTGraph graph)
		{
		}

		@Override
		public void regionChanged (GVTGraph graph, Rectangle2D region, boolean boundsChanged)
		{
		}

		@Override
		public void selectionChanged (GVTGraph graph, int oldIndex, int newIndex)
		{
		}
	}

	@Test
	public void testFindNodes () throws Exception
	{
		GVTGraph graph = createGraph (500, 1);
		Assert.assertTrue (graph.getNodeCount () > 10);
		Random rand = new Random (2);
		IntList result = new IntList ();
		for (int k = 0; k < 200; ++k)
		{
			double x = rand.nextDouble () * 3000 - 100;
			double y = rand.nextDouble () * graph.getMaxY ();
			double w = rand.nextDouble () * (k % 10 == 0 ? 100000 : 800);
			double h = rand.nextDouble () * (k % 10 == 0 ? 100000 : 800);
			graph.findNodes (x, y, x + w, y + h, result);
			Assert.assertArrayEquals (bruteForce (graph, x, y, x + w, y + h), sorted (result));
		}
	}

	@Test
	public void testGetNodeAt () throws Exception
	{
		GVTGraph graph = createGraph (500, 3);
		for (int i = 0; i < graph.getNodeCount (); ++i)
		{
			Assert.assertEquals (i, graph.getNodeAt (graph.getCenterX (i), graph.getCenterY (i)));
			Assert.assertEquals (i, graph.getNodeAt (graph.getX (i) + 1, graph.getY (i) + 1));
		}
		// nodes are 50 apart vertically, so the gap between them is empty.
		Assert.assertEquals (-1, graph.getNodeAt (graph.getCenterX (0), graph.getY (0) + graph.getNodeHeight () + 5));
		Assert.assertEquals (-1, graph.getNodeAt (-1000, -1000));
	}

	@Test
	public void testMoveNode () throws Exception
	{
		GVTGraph graph = createGraph (100, 4);
		final int[] events = new int[1];
		graph.addListener (new ListenerAdapter ()
		{
			@Override
			public void regionChanged (GVTGraph graph, Rectangle2D region, boolean boundsChanged)
			{
				++events[0];
				Assert.assertTrue (boundsChanged);
			}
		});
		double newX = 10000;
		double newY = graph.getMaxY () + 1000;
		graph.moveNode (5, newX, newY);
		Assert.assertEquals (1, events[0]);
		Assert.assertEquals (5, graph.getNodeAt (newX + 1, newY + 1));
		Assert.assertTrue (graph.getMaxX () >= newX + graph.getNodeWidth ());
		Assert.assertTrue (graph.getMaxY () >= newY + graph.getNodeHeight ());

		// edges connected to the moved node must be found in its region
		for (int e = 0; e < graph.getEdgeCount (); ++e)
		{
			if (graph.getEdgeSource (e) == 5 || graph.getEdgeTarget (e) == 5)
			{
				Assert.assertTrue (graph.edgeIntersects (e, newX, newY, newX + 1, newY + 1));
			}
		}

		IntList result = new IntList ();
		graph.findNodes (newX, newY, newX + 1, newY + 1, result);
		Assert.assertArrayEquals (new int[] { 5 }, sorted (result));
	}

	@Test
	public void testSelection () throws Exception
	{
		GVTGraph graph = createGraph (100, 5);
		final ArrayList<int[]> events = new ArrayList<int[]> ();
		graph.addListener (new ListenerAdapter ()
		{
			@Override
			public void selectionChanged (GVTGraph graph, int oldIndex, int newIndex)
			{
				events.add (new int[] { oldIndex, newIndex });
			}
		});
		Assert.assertTrue (graph.setSelected (3));
		Assert.assertFalse (graph.setSelected (3));
		Assert.assertTrue (graph.setSelected (7));
		Assert.assertTrue (graph.setSelected (-1));
		Assert.assertEquals (3, events.size ());
		Assert.assertArrayEquals (new int[] { -1, 3 }, events.get (0));
		Assert.assertArrayEquals (new int[] { 3, 7 }, events.get (1));
		Assert.assertArrayEquals (new int[] { 7, -1 }, events.get (2));

		// selection is preserved by node identity when the graph is rebuilt
		graph.setSelected (4);
		RelationNode node = graph.getNode (4);
		int n = graph.getNodeCount ();
		RelationNode[] nodes = new RelationNode[n];
		double[] xs = new double[n];
		double[] ys = new double[n];
		for (int i = 0; i < n; ++i)
		{
			nodes[i] = graph.getNode (n - 1 - i);
			xs[i] = 0;
			ys[i] = i * 50;
		}
		graph.setGraph (nodes, xs, ys, 60, 19.4, new int[0], new int[0], new byte[0]);
		Assert.assertSame (node, graph.getSelectedNode ());
		Assert.assertEquals (n - 1 - 4, graph.getSelected ());
	}

	@Test
	public void testEdgeGeometry () throws Exception
	{
		GVTGraph graph = createGraph (100, 6);
		double[] pts = new double[8];
		for (int e = 0; e < graph.getEdgeCount (); ++e)
		{
			boolean curve = graph.getEdgeGeometry (e, pts);
			Assert.assertEquals (graph.getEdgeType (e) == GVTGraph.EDGE_MERGE, curve);
			// end points are on the node boundaries
			Assert.assertTrue (onBoundary (graph, graph.getEdgeSource (e), pts[0], pts[1]));
			Assert.assertTrue (onBoundary (graph, graph.getEdgeTarget (e), pts[6], pts[7]));
			// the edge bounds must contain all the control points
			for (int k = 0; k < 8; k += 2)
				Assert.assertTrue (graph.edgeIntersects (e, pts[k], pts[k + 1], pts[k], pts[k + 1]));
		}
	}

	/**
	 * Creates a graph of two nodes connected by a merge edge.
	 */
	private static GVTGraph createMerge (double x0, double y0, double x1, double y1) throws Exception
	{
		GVTGraph source = createGraph (2, 9);
		RelationNode[] nodes = { source.getNode (0), source.getNode (1) };
		GVTGraph graph = new GVTGraph ();
		graph.setGraph (nodes, new double[] { x0, x1 }, new double[] { y0, y1 }, 60, 19.4,
						new int[] { 0 }, new int[] { 1 }, new byte[] { GVTGraph.EDGE_MERGE }, 140);
		return graph;
	}

	/** Evaluates a cubic Bezier curve given as 8 values. */
	private static double[] eval (double[] p, double t)
	{
		double u = 1 - t;
		double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
		return new double[] { a * p[0] + b * p[2] + c * p[4] + d * p[6], a * p[1] + b * p[3] + c * p[5] + d * p[7] };
	}

	/** The distance of a point from the line through two points. */
	private static double distance (double[] pt, double x1, double y1, double x2, double y2)
	{
		double dx = x2 - x1, dy = y2 - y1;
		return Math.abs (dy * (pt[0] - x1) - dx * (pt[1] - y1)) / Math.sqrt (dx * dx + dy * dy);
	}

	/** A long merge arrow bends at most a third of the column spacing. */
	@Test
	public void testLongMergeBulgeIsCapped () throws Exception
	{
		GVTGraph graph = createMerge (100, 50, 240, 50 + 20000);
		double[] pts = new double[8];
		Assert.assertTrue (graph.getEdgeGeometry (0, pts));
		Assert.assertEquals (140 / 3.0, graph.getMaxMergeBulge (), 1e-9);
		double max = 0;
		for (int i = 0; i <= 100; ++i)
			max = Math.max (max, distance (eval (pts, i / 100.0), pts[0], pts[1], pts[6], pts[7]));
		Assert.assertTrue ("bulge " + max, max <= graph.getMaxMergeBulge () + 1e-6);
		Assert.assertTrue ("bulge " + max, max > graph.getMaxMergeBulge () * 0.9);
	}

	/** A short merge arrow keeps the original curve through the bend point. */
	@Test
	public void testShortMergeUnchanged () throws Exception
	{
		GVTGraph graph = createMerge (100, 50, 240, 150);
		double[] pts = new double[8];
		graph.getEdgeGeometry (0, pts);
		double x1 = graph.getCenterX (0), y1 = graph.getCenterY (0);
		double x2 = graph.getCenterX (1), y2 = graph.getCenterY (1);
		double length = Math.hypot (x2 - x1, y2 - y1);
		double expected = Math.tan (Defaults.DEFAULT_MERGE_ARROW_BEND_ANGLE) * length / 2;
		Assert.assertTrue (expected < graph.getMaxMergeBulge ());
		// the curve passes through the bend point at t = 0.5
		double[] mid = eval (pts, 0.5);
		Assert.assertEquals (expected, Math.hypot (mid[0] - (x1 + x2) / 2, mid[1] - (y1 + y2) / 2), 1e-6);
	}

	/**
	 * A merge within one column runs on the left of the column, so it does
	 * not cross the nodes in between, and stays within half of the gap to
	 * the previous column.
	 */
	@Test
	public void testSameColumnMergeAvoidsColumn () throws Exception
	{
		for (double dy : new double[] { 100, 5000 })
		{
			GVTGraph graph = createMerge (200, 50, 200, 50 + dy);
			double[] pts = new double[8];
			Assert.assertTrue (graph.getEdgeGeometry (0, pts));
			for (int i = 0; i <= 100; ++i)
			{
				double[] pt = eval (pts, i / 100.0);
				Assert.assertTrue ("x " + pt[0], pt[0] <= 200 + 1e-6);
				Assert.assertTrue ("x " + pt[0], pt[0] >= 200 + 30 - 70 - 1e-6);
			}
			// clearly away from the column in the middle
			Assert.assertTrue (eval (pts, 0.5)[0] < 200 - 10);
		}
	}

	private static boolean onBoundary (GVTGraph graph, int i, double x, double y)
	{
		final double eps = 1e-6;
		double x0 = graph.getX (i);
		double y0 = graph.getY (i);
		double x1 = x0 + graph.getNodeWidth ();
		double y1 = y0 + graph.getNodeHeight ();
		boolean inside = x >= x0 - eps && x <= x1 + eps && y >= y0 - eps && y <= y1 + eps;
		boolean edge = Math.abs (x - x0) < eps || Math.abs (x - x1) < eps || Math.abs (y - y0) < eps || Math.abs (y - y1) < eps;
		boolean center = Math.abs (x - graph.getCenterX (i)) < eps && Math.abs (y - graph.getCenterY (i)) < eps;
		return inside && (edge || center);
	}
}
