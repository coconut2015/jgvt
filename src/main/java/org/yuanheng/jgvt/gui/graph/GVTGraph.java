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

import java.awt.Color;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;

import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * A light-weight graph model for the version tree.
 * <p>
 * All the data are stored in flat arrays indexed by the node / edge index
 * so that painting and hit testing do not need to allocate objects or walk
 * through generic cell structures.  A uniform grid is used as the spatial
 * index for the nodes so that finding the nodes in a region (painting) or
 * at a point (clicking) does not depend on the total number of nodes.
 * <p>
 * The model is meant to be accessed from the Swing event dispatch thread
 * only.
 *
 * @author Heng Yuan
 */
public class GVTGraph
{
	public final static int DEFAULT_TOOLTIP_FLAG = CommitUtils.TOOLTIP_AUTHOR | CommitUtils.TOOLTIP_AUTHOR_TS | CommitUtils.TOOLTIP_COMMITTER | CommitUtils.TOOLTIP_COMMITTER_TS | CommitUtils.TOOLTIP_MESSAGE;

	public final static byte EDGE_COMMIT = 0;
	public final static byte EDGE_BRANCH = 1;
	public final static byte EDGE_MERGE = 2;

	/** Font used to draw the vertex label and annotation (at scale 1). */
	public final static Font VERTEX_FONT = new Font ("Verdana", Font.PLAIN, 11);
	/** Font render context used to measure text at scale 1. */
	public final static FontRenderContext FRC = new FontRenderContext (null, true, true);
	/** Padding between the label text and the vertex border. */
	public final static double LABEL_INSET = 3;

	public final static Color COLOR_BACKGROUND = Color.WHITE;
	public final static Color COLOR_VERTEX_FILL = new Color (0xa0c8f0);
	public final static Color COLOR_VERTEX_SELECTED_FILL = new Color (0xc80000);
	public final static Color COLOR_VERTEX_FONT = Color.BLACK;
	public final static Color COLOR_SELECTION_BORDER = new Color (0x00ff00);
	public final static Color[] EDGE_COLORS = { Color.BLACK, new Color (0x007f00), new Color (0xff0000) };

	/** The length of an arrow head. */
	public final static double ARROW_SIZE = 7;

	/** Size of a spatial index bucket. */
	private final static double BUCKET_SIZE = 256;

	private final ArrayList<GVTGraphListener> m_listeners = new ArrayList<GVTGraphListener> ();

	private int m_toolTipFlag = DEFAULT_TOOLTIP_FLAG;

	// node data
	private int m_numNodes;
	private RelationNode[] m_nodes = new RelationNode[0];
	private IdentityHashMap<RelationNode, Integer> m_nodeIndex = new IdentityHashMap<RelationNode, Integer> ();
	private double[] m_x = new double[0];
	private double[] m_y = new double[0];
	private String[] m_labels = new String[0];
	private GVTLabel[][] m_refLabels = new GVTLabel[0][];
	private double[] m_annotationWidths = new double[0];
	private double m_nodeWidth;
	private double m_nodeHeight;
	private double m_maxAnnotationWidth;
	/** the horizontal distance between two adjacent branch columns. */
	private double m_columnSpacing = Defaults.BRANCH_SPACING;

	// edge data
	private int m_numEdges;
	private int[] m_edgeSource = new int[0];
	private int[] m_edgeTarget = new int[0];
	private byte[] m_edgeType = new byte[0];
	/** Edge bounding boxes: minX, minY, maxX, maxY for each edge. */
	private double[] m_edgeBounds = new double[0];
	/** Node to edge adjacency in compressed form. */
	private int[] m_adjStart = new int[1];
	private int[] m_adjEdges = new int[0];

	// graph bounds
	private double m_maxX;
	private double m_maxY;

	// spatial index
	private final HashMap<Long, IntList> m_grid = new HashMap<Long, IntList> ();

	// selection
	private int m_selected = -1;

	public GVTGraph ()
	{
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Listeners
	//
	//////////////////////////////////////////////////////////////////////

	public void addListener (GVTGraphListener listener)
	{
		m_listeners.add (listener);
	}

	public void removeListener (GVTGraphListener listener)
	{
		m_listeners.remove (listener);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Building the graph
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * Replaces the graph content.
	 *
	 * @param	nodes
	 *			the nodes
	 * @param	x
	 *			the left position of each node.
	 * @param	y
	 *			the top position of each node.
	 * @param	nodeWidth
	 *			the width of all nodes
	 * @param	nodeHeight
	 *			the height of all nodes
	 * @param	edgeSource
	 *			the source (parent) node index of each edge
	 * @param	edgeTarget
	 *			the target (child) node index of each edge
	 * @param	edgeType
	 *			the type of each edge
	 */
	public void setGraph (RelationNode[] nodes, double[] x, double[] y, double nodeWidth, double nodeHeight,
						  int[] edgeSource, int[] edgeTarget, byte[] edgeType)
	{
		setGraph (nodes, x, y, nodeWidth, nodeHeight, edgeSource, edgeTarget, edgeType, Defaults.BRANCH_SPACING);
	}

	/**
	 * Replaces the graph content.
	 *
	 * @param	columnSpacing
	 *			the horizontal distance between two adjacent branch columns.
	 *			It limits how far merge arrows bend sideways.
	 */
	public void setGraph (RelationNode[] nodes, double[] x, double[] y, double nodeWidth, double nodeHeight,
						  int[] edgeSource, int[] edgeTarget, byte[] edgeType, double columnSpacing)
	{
		setGraph (nodes, x, y, nodeWidth, nodeHeight, edgeSource, edgeTarget, edgeType, columnSpacing, null);
	}

	/**
	 * Replaces the graph content.
	 *
	 * @param	columnSpacing
	 *			the horizontal distance between two adjacent branch columns.
	 * @param	currentBranch
	 *			the full name of the checked-out branch, shown in bold, or
	 *			null.
	 */
	public void setGraph (RelationNode[] nodes, double[] x, double[] y, double nodeWidth, double nodeHeight,
						  int[] edgeSource, int[] edgeTarget, byte[] edgeType, double columnSpacing, String currentBranch)
	{
		RelationNode selectedNode = getSelectedNode ();
		m_columnSpacing = columnSpacing;

		int n = nodes.length;
		m_numNodes = n;
		m_nodes = nodes;
		m_x = x;
		m_y = y;
		m_nodeWidth = nodeWidth;
		m_nodeHeight = nodeHeight;
		m_labels = new String[n];
		m_refLabels = new GVTLabel[n][];
		m_annotationWidths = new double[n];
		m_nodeIndex = new IdentityHashMap<RelationNode, Integer> (n * 2);
		m_maxAnnotationWidth = 0;
		for (int i = 0; i < n; ++i)
		{
			m_nodeIndex.put (nodes[i], i);
			GVTLabel[] labels = GVTLabel.create (nodes[i], currentBranch);
			m_refLabels[i] = labels;
			double w = GVTLabel.getTotalWidth (labels);
			m_annotationWidths[i] = w;
			m_maxAnnotationWidth = Math.max (m_maxAnnotationWidth, w);
		}

		int numEdges = edgeSource.length;
		m_numEdges = numEdges;
		m_edgeSource = edgeSource;
		m_edgeTarget = edgeTarget;
		m_edgeType = edgeType;
		m_edgeBounds = new double[numEdges * 4];

		// build adjacency
		int[] adjStart = new int[n + 1];
		for (int e = 0; e < numEdges; ++e)
		{
			++adjStart[edgeSource[e] + 1];
			++adjStart[edgeTarget[e] + 1];
		}
		for (int i = 0; i < n; ++i)
			adjStart[i + 1] += adjStart[i];
		int[] fill = Arrays.copyOf (adjStart, n);
		int[] adjEdges = new int[numEdges * 2];
		for (int e = 0; e < numEdges; ++e)
		{
			adjEdges[fill[edgeSource[e]]++] = e;
			adjEdges[fill[edgeTarget[e]]++] = e;
		}
		m_adjStart = adjStart;
		m_adjEdges = adjEdges;

		for (int e = 0; e < numEdges; ++e)
			updateEdgeBounds (e);

		// spatial index and bounds
		m_grid.clear ();
		m_maxX = 0;
		m_maxY = 0;
		for (int i = 0; i < n; ++i)
		{
			gridAdd (i);
			updateMaxBounds (i);
		}

		// try to preserve the selection
		Integer sel = selectedNode == null ? null : m_nodeIndex.get (selectedNode);
		m_selected = sel == null ? -1 : sel;

		for (GVTGraphListener listener : m_listeners.toArray (new GVTGraphListener[m_listeners.size ()]))
			listener.graphChanged (this);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Node accessors
	//
	//////////////////////////////////////////////////////////////////////

	public int getNodeCount ()
	{
		return m_numNodes;
	}

	public RelationNode getNode (int index)
	{
		return m_nodes[index];
	}

	/**
	 * @param	node
	 *			the relation node
	 * @return	the index of the node, or -1 if not found.
	 */
	public int indexOf (RelationNode node)
	{
		if (node == null)
			return -1;
		Integer index = m_nodeIndex.get (node);
		return index == null ? -1 : index;
	}

	public double getX (int index)
	{
		return m_x[index];
	}

	public double getY (int index)
	{
		return m_y[index];
	}

	public double getNodeWidth ()
	{
		return m_nodeWidth;
	}

	public double getNodeHeight ()
	{
		return m_nodeHeight;
	}

	public double getCenterX (int index)
	{
		return m_x[index] + m_nodeWidth / 2;
	}

	public double getCenterY (int index)
	{
		return m_y[index] + m_nodeHeight / 2;
	}

	/**
	 * Gets the label of the node.  Labels are computed lazily since only
	 * the visible nodes need them.
	 */
	public String getLabel (int index)
	{
		String label = m_labels[index];
		if (label == null)
		{
			label = CommitUtils.getName (m_nodes[index]);
			m_labels[index] = label;
		}
		return label;
	}

	/**
	 * @return	the branch and tag labels of the node, possibly empty.
	 */
	public GVTLabel[] getRefLabels (int index)
	{
		return m_refLabels[index];
	}

	public double getAnnotationWidth (int index)
	{
		return m_annotationWidths[index];
	}

	public String getToolTip (int index)
	{
		return m_nodes[index].getTooltip (m_toolTipFlag);
	}

	/**
	 * @return	the right most coordinate of the graph, including annotations.
	 */
	public double getMaxX ()
	{
		return m_maxX;
	}

	/**
	 * @return	the bottom most coordinate of the graph.
	 */
	public double getMaxY ()
	{
		return m_maxY;
	}

	/**
	 * Gets the bounds of the node including its annotation and the room
	 * needed for the selection border.
	 */
	public Rectangle2D getNodePaintBounds (int index, Rectangle2D rect)
	{
		if (rect == null)
			rect = new Rectangle2D.Double ();
		rect.setRect (m_x[index] - 2, m_y[index] - 2, m_nodeWidth + m_annotationWidths[index] + 4, m_nodeHeight + 4);
		return rect;
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Edge accessors
	//
	//////////////////////////////////////////////////////////////////////

	public int getEdgeCount ()
	{
		return m_numEdges;
	}

	public int getEdgeSource (int e)
	{
		return m_edgeSource[e];
	}

	public int getEdgeTarget (int e)
	{
		return m_edgeTarget[e];
	}

	public byte getEdgeType (int e)
	{
		return m_edgeType[e];
	}

	/**
	 * Checks if the bounding box of an edge intersects with the specified
	 * region.
	 */
	public boolean edgeIntersects (int e, double minX, double minY, double maxX, double maxY)
	{
		int i = e << 2;
		double[] b = m_edgeBounds;
		return b[i] <= maxX && b[i + 2] >= minX && b[i + 1] <= maxY && b[i + 3] >= minY;
	}

	public Rectangle2D getEdgeBounds (int e, Rectangle2D rect)
	{
		if (rect == null)
			rect = new Rectangle2D.Double ();
		int i = e << 2;
		rect.setRect (m_edgeBounds[i], m_edgeBounds[i + 1], m_edgeBounds[i + 2] - m_edgeBounds[i], m_edgeBounds[i + 3] - m_edgeBounds[i + 1]);
		return rect;
	}

	/**
	 * Computes the geometry of an edge.
	 * <p>
	 * The result is stored in pts as a cubic Bezier curve:
	 * <ul>
	 * <li>pts[0], pts[1] : the start point (on the source node boundary)</li>
	 * <li>pts[2], pts[3] : the first control point</li>
	 * <li>pts[4], pts[5] : the second control point</li>
	 * <li>pts[6], pts[7] : the end point (on the target node boundary)</li>
	 * </ul>
	 * For straight edges, the control points lie on the line.
	 * <p>
	 * Merge arrows bend to the side so that they do not overlap the commit
	 * and branch lines.  The bend grows with the length of the arrow, but is
	 * capped at a third of the column spacing so that long arrows do not
	 * sweep across other branches.  A merge between two nodes in the same
	 * column leaves and enters the nodes from their left side and runs
	 * beside the column, so that it does not cross the nodes in between.
	 *
	 * @param	e
	 *			the edge index
	 * @param	pts
	 *			an array of at least 8 elements to store the results.
	 * @return	true if the edge is a curve.  false if it is a straight line.
	 */
	public boolean getEdgeGeometry (int e, double[] pts)
	{
		int s = m_edgeSource[e];
		int t = m_edgeTarget[e];
		double x1 = getCenterX (s);
		double y1 = getCenterY (s);
		double x2 = getCenterX (t);
		double y2 = getCenterY (t);
		double hw = m_nodeWidth / 2;
		double hh = m_nodeHeight / 2;

		if (m_edgeType[e] != EDGE_MERGE)
		{
			perimeter (x1, y1, hw, hh, x2 - x1, y2 - y1, pts, 0);
			perimeter (x2, y2, hw, hh, x1 - x2, y1 - y2, pts, 6);
			setLineControls (pts);
			return false;
		}

		double dx = x2 - x1;
		double dy = y2 - y1;
		double length = Math.sqrt (dx * dx + dy * dy);
		double bulge = Math.tan (Defaults.DEFAULT_MERGE_ARROW_BEND_ANGLE) * length * 0.5;

		if (Math.abs (dx) < m_nodeWidth)
		{
			// Same column: go around the nodes in between on the left side
			// (tags and branch names are drawn on the right).  The curve
			// reaches about 3/4 of the control offset; keep it within half
			// of the gap to the previous column.
			double minOffset = m_nodeHeight;
			double maxOffset = Math.max (minOffset, (m_columnSpacing / 2 - hw) / 0.75);
			double offset = Math.max (minOffset, Math.min (bulge, maxOffset));
			pts[0] = x1 - hw;
			pts[1] = y1;
			pts[6] = x2 - hw;
			pts[7] = y2;
			pts[2] = pts[0] - offset;
			pts[3] = y1;
			pts[4] = pts[6] - offset;
			pts[5] = y2;
			return true;
		}

		bulge = Math.min (bulge, getMaxMergeBulge ());

		// compute the bend point
		double bx, by;
		if (Math.abs (dy) < 0.001)
		{
			bx = x1 + dx / 2;
			by = y1 + bulge;
		}
		else
		{
			double angle = Math.atan (Math.abs (dy) / Math.abs (dx));
			double newX = -Math.sin (angle) * bulge;
			double newY = Math.cos (angle) * bulge;
			if ((dx < 0 && dy > 0) || (dx > 0 && dy < 0))
			{
				newX = -newX;
			}
			bx = x1 + dx / 2 + newX;
			by = y1 + dy / 2 + newY;
		}

		perimeter (x1, y1, hw, hh, bx - x1, by - y1, pts, 0);
		perimeter (x2, y2, hw, hh, bx - x2, by - y2, pts, 6);
		// The quadratic curve through the bend point, as a cubic curve.
		double qx = 2 * bx - (pts[0] + pts[6]) / 2;
		double qy = 2 * by - (pts[1] + pts[7]) / 2;
		pts[2] = pts[0] + 2.0 / 3 * (qx - pts[0]);
		pts[3] = pts[1] + 2.0 / 3 * (qy - pts[1]);
		pts[4] = pts[6] + 2.0 / 3 * (qx - pts[6]);
		pts[5] = pts[7] + 2.0 / 3 * (qy - pts[7]);
		return true;
	}

	/**
	 * @return	the maximum distance a merge arrow between two columns bends
	 *			away from the straight line.
	 */
	public double getMaxMergeBulge ()
	{
		return m_columnSpacing / 3;
	}

	/**
	 * Places the control points of a straight line at 1/3 and 2/3.
	 */
	private static void setLineControls (double[] pts)
	{
		pts[2] = pts[0] + (pts[6] - pts[0]) / 3;
		pts[3] = pts[1] + (pts[7] - pts[1]) / 3;
		pts[4] = pts[0] + (pts[6] - pts[0]) * 2 / 3;
		pts[5] = pts[1] + (pts[7] - pts[1]) * 2 / 3;
	}

	/**
	 * Computes the intersection of a ray from the center of a rectangle with
	 * the rectangle boundary.
	 */
	private static void perimeter (double cx, double cy, double hw, double hh, double dx, double dy, double[] pts, int offset)
	{
		double adx = Math.abs (dx);
		double ady = Math.abs (dy);
		if (adx < 1e-9 && ady < 1e-9)
		{
			pts[offset] = cx;
			pts[offset + 1] = cy;
			return;
		}
		double t = Math.min (adx < 1e-9 ? Double.MAX_VALUE : hw / adx, ady < 1e-9 ? Double.MAX_VALUE : hh / ady);
		pts[offset] = cx + dx * t;
		pts[offset + 1] = cy + dy * t;
	}

	private void updateEdgeBounds (int e)
	{
		int s = m_edgeSource[e];
		int t = m_edgeTarget[e];
		double minX = Math.min (m_x[s], m_x[t]);
		double minY = Math.min (m_y[s], m_y[t]);
		double maxX = Math.max (m_x[s], m_x[t]) + m_nodeWidth;
		double maxY = Math.max (m_y[s], m_y[t]) + m_nodeHeight;
		if (m_edgeType[e] == EDGE_MERGE)
		{
			// The curve is within the convex hull of its control points.
			double[] pts = new double[8];
			getEdgeGeometry (e, pts);
			for (int k = 0; k < 8; k += 2)
			{
				minX = Math.min (minX, pts[k]);
				minY = Math.min (minY, pts[k + 1]);
				maxX = Math.max (maxX, pts[k]);
				maxY = Math.max (maxY, pts[k + 1]);
			}
		}
		// leave room for arrow heads and line widths.
		double margin = ARROW_SIZE + 2;
		int i = e << 2;
		m_edgeBounds[i] = minX - margin;
		m_edgeBounds[i + 1] = minY - margin;
		m_edgeBounds[i + 2] = maxX + margin;
		m_edgeBounds[i + 3] = maxY + margin;
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Spatial queries
	//
	//////////////////////////////////////////////////////////////////////

	private static long bucketKey (int bx, int by)
	{
		return (((long)bx) << 32) | (by & 0xffffffffL);
	}

	private static int bucket (double v)
	{
		return (int)Math.floor (v / BUCKET_SIZE);
	}

	private void gridAdd (int index)
	{
		long key = bucketKey (bucket (m_x[index]), bucket (m_y[index]));
		IntList list = m_grid.get (key);
		if (list == null)
		{
			list = new IntList ();
			m_grid.put (key, list);
		}
		list.add (index);
	}

	private void gridRemove (int index)
	{
		long key = bucketKey (bucket (m_x[index]), bucket (m_y[index]));
		IntList list = m_grid.get (key);
		if (list != null)
		{
			list.remove (index);
			if (list.size () == 0)
				m_grid.remove (key);
		}
	}

	private void updateMaxBounds (int index)
	{
		m_maxX = Math.max (m_maxX, m_x[index] + m_nodeWidth + m_annotationWidths[index]);
		m_maxY = Math.max (m_maxY, m_y[index] + m_nodeHeight);
	}

	/**
	 * Finds all nodes whose paint bounds (including annotations) may
	 * intersect with the specified region.
	 *
	 * @param	result
	 *			the list to store the node indexes.  It is cleared first.
	 */
	public void findNodes (double minX, double minY, double maxX, double maxY, IntList result)
	{
		result.clear ();
		if (m_numNodes == 0)
			return;

		// a node is indexed by its top-left corner, so extend the search
		// region to the left / top by the node size (and annotations).
		double qMinX = minX - m_nodeWidth - m_maxAnnotationWidth - 4;
		double qMinY = minY - m_nodeHeight - 4;
		int bx0 = bucket (qMinX);
		int by0 = bucket (qMinY);
		int bx1 = bucket (maxX + 2);
		int by1 = bucket (maxY + 2);

		long numBuckets = ((long)bx1 - bx0 + 1) * ((long)by1 - by0 + 1);
		if (numBuckets > m_grid.size ())
		{
			// cheaper to just go through the non-empty buckets.
			for (IntList list : m_grid.values ())
				filterNodes (list, minX, minY, maxX, maxY, result);
		}
		else
		{
			for (int bx = bx0; bx <= bx1; ++bx)
			{
				for (int by = by0; by <= by1; ++by)
				{
					IntList list = m_grid.get (bucketKey (bx, by));
					if (list != null)
						filterNodes (list, minX, minY, maxX, maxY, result);
				}
			}
		}
	}

	private void filterNodes (IntList list, double minX, double minY, double maxX, double maxY, IntList result)
	{
		int size = list.size ();
		int[] data = list.data ();
		for (int k = 0; k < size; ++k)
		{
			int i = data[k];
			double x = m_x[i];
			double y = m_y[i];
			if (x - 2 <= maxX && x + m_nodeWidth + m_annotationWidths[i] + 2 >= minX &&
				y - 2 <= maxY && y + m_nodeHeight + 2 >= minY)
			{
				result.add (i);
			}
		}
	}

	/**
	 * Finds the node at the specified graph coordinate.
	 *
	 * @return	the node index or -1 if there is no node there.
	 */
	public int getNodeAt (double px, double py)
	{
		int bx0 = bucket (px - m_nodeWidth);
		int by0 = bucket (py - m_nodeHeight);
		int bx1 = bucket (px);
		int by1 = bucket (py);
		int found = -1;
		for (int bx = bx0; bx <= bx1; ++bx)
		{
			for (int by = by0; by <= by1; ++by)
			{
				IntList list = m_grid.get (bucketKey (bx, by));
				if (list == null)
					continue;
				int size = list.size ();
				int[] data = list.data ();
				for (int k = 0; k < size; ++k)
				{
					int i = data[k];
					double x = m_x[i];
					double y = m_y[i];
					if (px >= x && px <= x + m_nodeWidth && py >= y && py <= y + m_nodeHeight)
					{
						// prefer the node painted last (highest index)
						if (i > found)
							found = i;
					}
				}
			}
		}
		return found;
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Modification
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * Gets the union of the paint bounds of a node and all of its edges.
	 */
	public Rectangle2D getNodeAndEdgesBounds (int index)
	{
		Rectangle2D rect = getNodePaintBounds (index, null);
		Rectangle2D tmp = new Rectangle2D.Double ();
		for (int k = m_adjStart[index]; k < m_adjStart[index + 1]; ++k)
		{
			rect.add (getEdgeBounds (m_adjEdges[k], tmp));
		}
		return rect;
	}

	/**
	 * Moves a node to a new location.
	 */
	public void moveNode (int index, double x, double y)
	{
		Rectangle2D dirty = getNodeAndEdgesBounds (index);

		gridRemove (index);
		m_x[index] = x;
		m_y[index] = y;
		gridAdd (index);
		for (int k = m_adjStart[index]; k < m_adjStart[index + 1]; ++k)
			updateEdgeBounds (m_adjEdges[k]);
		double oldMaxX = m_maxX;
		double oldMaxY = m_maxY;
		updateMaxBounds (index);

		dirty.add (getNodeAndEdgesBounds (index));
		boolean boundsChanged = oldMaxX != m_maxX || oldMaxY != m_maxY;
		for (GVTGraphListener listener : m_listeners.toArray (new GVTGraphListener[m_listeners.size ()]))
			listener.regionChanged (this, dirty, boundsChanged);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Selection
	//
	//////////////////////////////////////////////////////////////////////

	public int getSelected ()
	{
		return m_selected;
	}

	public RelationNode getSelectedNode ()
	{
		return m_selected < 0 ? null : m_nodes[m_selected];
	}

	/**
	 * Sets the selected node.
	 *
	 * @param	index
	 *			the node index, or -1 to clear the selection.
	 * @return	true if the selection is changed.
	 */
	public boolean setSelected (int index)
	{
		if (index >= m_numNodes)
			index = -1;
		if (index == m_selected)
			return false;
		int old = m_selected;
		m_selected = index;
		for (GVTGraphListener listener : m_listeners.toArray (new GVTGraphListener[m_listeners.size ()]))
			listener.selectionChanged (this, old, index);
		return true;
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Misc
	//
	//////////////////////////////////////////////////////////////////////

	public int getToolTipFlag ()
	{
		return m_toolTipFlag;
	}

	public void setToolTipFlag (int toolTipFlag)
	{
		m_toolTipFlag = toolTipFlag;
	}
}
