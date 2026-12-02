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

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.*;

import javax.swing.JComponent;
import javax.swing.JToolTip;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;

import org.yuanheng.jgvt.gui.WrappingToolTip;

/**
 * The component that paints the graph.
 * <p>
 * Only the nodes and edges that intersect with the clip region are painted.
 * Selection changes and node moves only repaint the affected regions.
 * When zoomed out far enough, details such as labels and arrow heads are
 * skipped since they would not be legible anyways.
 *
 * @author Heng Yuan
 */
class GVTGraphCanvas extends JComponent
{
	private static final long serialVersionUID = -4013337606271620848L;

	/** Below this font size (in pixels), labels are not drawn. */
	private final static double MIN_FONT_PIXELS = 4;
	/** Below this node height (in pixels), nodes are drawn as rectangles. */
	private final static double MIN_ROUND_PIXELS = 5;
	/** Mouse movement needed before a drag starts. */
	private final static int DRAG_THRESHOLD = 3;

	private final static Color RUBBERBAND_BORDER = new Color (51, 153, 255);
	private final static Color RUBBERBAND_FILL = new Color (51, 153, 255, 80);

	private final GVTGraphComponent m_graphComp;
	private final GVTGraph m_graph;

	private double m_scale = 1.0;

	// reusable objects for painting
	private final IntList m_visibleNodes = new IntList ();
	private final double[] m_pts = new double[8];
	private final Line2D.Double m_line = new Line2D.Double ();
	private final CubicCurve2D.Double m_curve = new CubicCurve2D.Double ();
	private final RoundRectangle2D.Double m_roundRect = new RoundRectangle2D.Double ();
	private final Rectangle2D.Double m_rect = new Rectangle2D.Double ();
	private final Path2D.Double m_arrow = new Path2D.Double ();

	// mouse interaction states
	private Point m_pressPoint;
	private int m_dragNode = -1;
	private boolean m_dragging;
	private double m_dragOffsetX;
	private double m_dragOffsetY;
	private Rectangle m_rubberband;
	private boolean m_overNode;

	private final MouseAdapter m_mouseHandler = new MouseAdapter ()
	{
		@Override
		public void mousePressed (MouseEvent e)
		{
			if (!isActive (e))
				return;
			m_pressPoint = e.getPoint ();
			m_dragNode = -1;
			m_dragging = false;

			if (!SwingUtilities.isLeftMouseButton (e))
				return;

			if (e.isControlDown () && !e.isShiftDown () && !e.isAltDown ())
			{
				// rubberband zooming
				m_rubberband = new Rectangle (e.getX (), e.getY (), 0, 0);
				return;
			}

			int index = getNodeAt (e.getX (), e.getY ());
			m_graphComp.selectByUser (index);
			if (index >= 0)
			{
				m_dragNode = index;
				m_dragOffsetX = e.getX () / m_scale - m_graph.getX (index);
				m_dragOffsetY = e.getY () / m_scale - m_graph.getY (index);
			}
		}

		@Override
		public void mouseDragged (MouseEvent e)
		{
			if (!isActive (e))
				return;
			if (m_pressPoint == null)
				return;

			if (m_rubberband != null)
			{
				Rectangle old = new Rectangle (m_rubberband);
				int x0 = Math.min (m_pressPoint.x, e.getX ());
				int y0 = Math.min (m_pressPoint.y, e.getY ());
				int x1 = Math.max (m_pressPoint.x, e.getX ());
				int y1 = Math.max (m_pressPoint.y, e.getY ());
				m_rubberband.setBounds (x0, y0, x1 - x0, y1 - y0);
				Rectangle dirty = old.union (m_rubberband);
				dirty.grow (2, 2);
				repaint (dirty);
				scrollRectToVisible (new Rectangle (e.getX (), e.getY (), 1, 1));
				return;
			}

			if (m_dragNode < 0)
				return;

			if (!m_dragging)
			{
				if (Math.abs (e.getX () - m_pressPoint.x) < DRAG_THRESHOLD &&
					Math.abs (e.getY () - m_pressPoint.y) < DRAG_THRESHOLD)
					return;
				m_dragging = true;
			}

			double x = Math.max (0, e.getX () / m_scale - m_dragOffsetX);
			double y = Math.max (0, e.getY () / m_scale - m_dragOffsetY);
			m_graph.moveNode (m_dragNode, x, y);
			scrollRectToVisible (new Rectangle (e.getX (), e.getY (), 1, 1));
		}

		@Override
		public void mouseReleased (MouseEvent e)
		{
			if (m_rubberband != null)
			{
				Rectangle rect = m_rubberband;
				m_rubberband = null;
				Rectangle dirty = new Rectangle (rect);
				dirty.grow (2, 2);
				repaint (dirty);
				if (rect.width > 0 && rect.height > 0)
				{
					m_graphComp.zoomToRect (rect);
				}
			}
			m_pressPoint = null;
			m_dragNode = -1;
			m_dragging = false;
		}

		@Override
		public void mouseClicked (MouseEvent e)
		{
			if (!isActive (e))
				return;
			if (e.getClickCount () == 1 &&
				SwingUtilities.isRightMouseButton (e) &&
				!e.isControlDown () && !e.isShiftDown () && !e.isAltDown ())
			{
				int index = getNodeAt (e.getX (), e.getY ());
				if (index >= 0)
				{
					m_graphComp.showPopup (m_graph.getNode (index), e.getX (), e.getY ());
				}
			}
		}

		@Override
		public void mouseMoved (MouseEvent e)
		{
			if (!isActive (e))
				return;
			boolean overNode = getNodeAt (e.getX (), e.getY ()) >= 0;
			if (overNode != m_overNode)
			{
				m_overNode = overNode;
				setCursor (overNode ? Cursor.getPredefinedCursor (Cursor.HAND_CURSOR) : null);
			}
		}
	};

	public GVTGraphCanvas (GVTGraphComponent graphComp, GVTGraph graph)
	{
		m_graphComp = graphComp;
		m_graph = graph;
		setOpaque (true);
		setBackground (GVTPalette.current ().background);
		addMouseListener (m_mouseHandler);
		addMouseMotionListener (m_mouseHandler);
		ToolTipManager.sharedInstance ().registerComponent (this);
	}

	/**
	 * @return	false if the graph does not take input right now (e.g. while
	 *			a repository is loading).
	 */
	private boolean isActive (MouseEvent e)
	{
		return m_graphComp.isEnabled () && !e.isConsumed ();
	}

	/**
	 * Picks up the colors of a new theme.
	 */
	@Override
	public void updateUI ()
	{
		super.updateUI ();
		setBackground (GVTPalette.current ().background);
	}

	public double getScale ()
	{
		return m_scale;
	}

	void setScale (double scale)
	{
		m_scale = scale;
	}

	/**
	 * @return	the preferred size of the canvas at the current scale.
	 */
	Dimension computeSize ()
	{
		// leave some margin to the right / bottom of the graph
		final double margin = 50;
		double width = m_graph.getMaxX () + margin;
		double height = m_graph.getMaxY () + margin;
		return new Dimension ((int)Math.ceil (width * m_scale), (int)Math.ceil (height * m_scale));
	}

	/**
	 * Gets the node at the specified component location.
	 */
	int getNodeAt (int x, int y)
	{
		return m_graph.getNodeAt (x / m_scale, y / m_scale);
	}

	/**
	 * Converts a rectangle in graph coordinates to component coordinates.
	 */
	Rectangle toComponent (Rectangle2D rect)
	{
		int x0 = (int)Math.floor (rect.getMinX () * m_scale) - 2;
		int y0 = (int)Math.floor (rect.getMinY () * m_scale) - 2;
		int x1 = (int)Math.ceil (rect.getMaxX () * m_scale) + 2;
		int y1 = (int)Math.ceil (rect.getMaxY () * m_scale) + 2;
		return new Rectangle (x0, y0, x1 - x0, y1 - y0);
	}

	void repaintNode (int index)
	{
		if (index < 0 || index >= m_graph.getNodeCount ())
			return;
		repaint (toComponent (m_graph.getNodePaintBounds (index, null)));
	}

	@Override
	public String getToolTipText (MouseEvent e)
	{
		if (!m_graphComp.isEnabled ())
			return null;
		int index = getNodeAt (e.getX (), e.getY ());
		if (index < 0)
			return null;
		return m_graph.getToolTip (index);
	}

	@Override
	public JToolTip createToolTip ()
	{
		return new WrappingToolTip (this);
	}

	@Override
	public Point getToolTipLocation (MouseEvent e)
	{
		return null;
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Painting
	//
	//////////////////////////////////////////////////////////////////////

	@Override
	protected void paintComponent (Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create ();
		try
		{
			Rectangle clip = g.getClipBounds ();
			if (clip == null)
				clip = new Rectangle (0, 0, getWidth (), getHeight ());

			g.setColor (getBackground ());
			g.fillRect (clip.x, clip.y, clip.width, clip.height);

			paintGraph (g, clip);

			if (m_rubberband != null)
			{
				g.setColor (RUBBERBAND_FILL);
				g.fillRect (m_rubberband.x, m_rubberband.y, m_rubberband.width, m_rubberband.height);
				g.setColor (RUBBERBAND_BORDER);
				g.drawRect (m_rubberband.x, m_rubberband.y, m_rubberband.width, m_rubberband.height);
			}
		}
		finally
		{
			g.dispose ();
		}
	}

	private void paintGraph (Graphics2D g, Rectangle clip)
	{
		GVTGraph graph = m_graph;
		if (graph.getNodeCount () == 0)
			return;

		final double scale = m_scale;
		final GVTPalette palette = GVTPalette.current ();
		final double nodeW = graph.getNodeWidth ();
		final double nodeH = graph.getNodeHeight ();

		// the visible region in graph coordinates
		double minX = clip.x / scale;
		double minY = clip.y / scale;
		double maxX = (clip.x + clip.width) / scale;
		double maxY = (clip.y + clip.height) / scale;

		boolean detailed = nodeH * scale >= MIN_ROUND_PIXELS;
		boolean drawText = GVTGraph.VERTEX_FONT.getSize2D () * scale >= MIN_FONT_PIXELS;
		boolean drawArrows = GVTGraph.ARROW_SIZE * scale >= 2;

		g.setRenderingHint (RenderingHints.KEY_ANTIALIASING, detailed ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
		g.setRenderingHint (RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_NORMALIZE);
		g.setRenderingHint (RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint (RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint (RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);

		g.scale (scale, scale);

		// lines are at least 1 pixel wide
		float lineWidth = (float)(Math.max (1.0, scale) / scale);
		g.setStroke (new BasicStroke (lineWidth));

		//
		// edges
		//
		double[] pts = m_pts;
		int numEdges = graph.getEdgeCount ();
		byte currentType = -1;
		for (int e = 0; e < numEdges; ++e)
		{
			if (!graph.edgeIntersects (e, minX, minY, maxX, maxY))
				continue;
			byte type = graph.getEdgeType (e);
			if (type != currentType)
			{
				currentType = type;
				g.setColor (palette.getEdgeColor (type));
			}
			boolean curve = graph.getEdgeGeometry (e, pts);
			double dirX, dirY;
			if (curve && detailed)
			{
				m_curve.setCurve (pts[0], pts[1], pts[2], pts[3], pts[4], pts[5], pts[6], pts[7]);
				g.draw (m_curve);
				// the curve arrives along its last control segment
				dirX = pts[6] - pts[4];
				dirY = pts[7] - pts[5];
			}
			else
			{
				m_line.setLine (pts[0], pts[1], pts[6], pts[7]);
				g.draw (m_line);
				dirX = pts[6] - pts[0];
				dirY = pts[7] - pts[1];
			}
			if (drawArrows && type != GVTGraph.EDGE_COMMIT)
			{
				paintArrow (g, pts[6], pts[7], dirX, dirY);
			}
		}

		//
		// nodes
		//
		IntList visible = m_visibleNodes;
		graph.findNodes (minX, minY, maxX, maxY, visible);
		int numVisible = visible.size ();
		int[] nodes = visible.data ();
		int selected = graph.getSelected ();

		// Branch and tag labels go below the nodes: a long label may reach
		// the nodes to its right, and the nodes must stay visible.  They are
		// above the edges so that they remain readable.
		if (drawText)
		{
			for (int k = 0; k < numVisible; ++k)
			{
				int i = nodes[k];
				GVTLabel[] labels = graph.getRefLabels (i);
				if (labels.length > 0)
					GVTLabel.paint (g, labels, graph.getX (i) + nodeW, graph.getCenterY (i));
			}
		}

		g.setColor (palette.vertexFill);
		for (int k = 0; k < numVisible; ++k)
		{
			int i = nodes[k];
			if (i == selected)
				continue;
			fillNode (g, graph.getX (i), graph.getY (i), nodeW, nodeH, detailed);
		}
		boolean selectedVisible = false;
		if (selected >= 0)
		{
			for (int k = 0; k < numVisible; ++k)
			{
				if (nodes[k] == selected)
				{
					selectedVisible = true;
					break;
				}
			}
			if (selectedVisible)
			{
				g.setColor (palette.vertexSelectedFill);
				fillNode (g, graph.getX (selected), graph.getY (selected), nodeW, nodeH, detailed);
			}
		}

		if (drawText)
		{
			g.setFont (GVTGraph.VERTEX_FONT);
			FontMetrics fm = g.getFontMetrics ();
			float ascent = fm.getAscent ();
			float textH = fm.getAscent () + fm.getDescent ();

			g.setColor (palette.vertexFont);
			for (int k = 0; k < numVisible; ++k)
			{
				int i = nodes[k];
				String label = graph.getLabel (i);
				double textW = fm.getStringBounds (label, g).getWidth ();
				float tx = (float)(graph.getX (i) + (nodeW - textW) / 2);
				float ty = (float)(graph.getY (i) + (nodeH - textH) / 2 + ascent);
				g.drawString (label, tx, ty);
			}
		}

		// selection border
		if (selectedVisible)
		{
			float px = (float)(1 / scale);
			g.setRenderingHint (RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
			g.setStroke (new BasicStroke (px, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { 3 * px, 3 * px }, 0f));
			g.setColor (palette.selectionBorder);
			m_rect.setRect (graph.getX (selected), graph.getY (selected), nodeW, nodeH);
			g.draw (m_rect);
		}
	}

	private void fillNode (Graphics2D g, double x, double y, double w, double h, boolean detailed)
	{
		if (detailed)
		{
			m_roundRect.setRoundRect (x, y, w, h, h, h);
			g.fill (m_roundRect);
		}
		else
		{
			m_rect.setRect (x, y, w, h);
			g.fill (m_rect);
		}
	}

	/**
	 * Paints a classic arrow head with the tip at (x, y).
	 */
	private void paintArrow (Graphics2D g, double x, double y, double dirX, double dirY)
	{
		double len = Math.sqrt (dirX * dirX + dirY * dirY);
		if (len < 1e-9)
			return;
		double size = GVTGraph.ARROW_SIZE;
		double ux = dirX / len;
		double uy = dirY / len;
		double nx = ux * size;
		double ny = uy * size;
		Path2D.Double p = m_arrow;
		p.reset ();
		p.moveTo (x, y);
		p.lineTo (x - nx - ny / 2, y - ny + nx / 2);
		p.lineTo (x - nx * 3 / 4, y - ny * 3 / 4);
		p.lineTo (x - nx + ny / 2, y - ny - nx / 2);
		p.closePath ();
		g.fill (p);
	}
}
