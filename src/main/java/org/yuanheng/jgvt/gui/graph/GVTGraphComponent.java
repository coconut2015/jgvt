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

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JViewport;

import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * The scrollable graph view.
 *
 * @author	Heng Yuan
 */
public class GVTGraphComponent extends JScrollPane
{
	private static final long serialVersionUID = 1573837130692041836L;

	public final static double ZOOM_FACTOR = 1.2;
	public final static double MIN_SCALE = 0.01;
	public final static double MAX_SCALE = 16;

	private final GVTGraph m_graph;
	private final GVTGraphCanvas m_canvas;
	private final GVTPopupMenu m_popupMenu;
	private final ArrayList<GVTSelectionListener> m_selectionListeners = new ArrayList<GVTSelectionListener> ();

	private ComponentListener m_resizeListener = new ComponentAdapter ()
	{
		@Override
		public void componentResized (ComponentEvent e)
		{
			Dimension d = getViewport ().getExtentSize ();
			int hInc = (int)Math.max (10, d.width * 0.05);
			getHorizontalScrollBar ().setUnitIncrement (hInc);
			int vInc = (int)Math.max (10, d.height * 0.05);
			getVerticalScrollBar ().setUnitIncrement (vInc);
		}
	};

	private GVTGraphListener m_graphListener = new GVTGraphListener ()
	{
		@Override
		public void graphChanged (GVTGraph graph)
		{
			updateCanvasSize ();
			m_canvas.repaint ();
		}

		@Override
		public void regionChanged (GVTGraph graph, Rectangle2D region, boolean boundsChanged)
		{
			if (boundsChanged)
				updateCanvasSize ();
			m_canvas.repaint (m_canvas.toComponent (region));
		}

		@Override
		public void selectionChanged (GVTGraph graph, int oldIndex, int newIndex)
		{
			m_canvas.repaintNode (oldIndex);
			m_canvas.repaintNode (newIndex);
		}
	};

	/**
	 * @param	controller
	 *			the controller
	 * @param	graph
	 * 			jgvt graph
	 */
	public GVTGraphComponent (Controller controller, GVTGraph graph)
	{
		m_graph = graph;
		m_canvas = new GVTGraphCanvas (this, graph);
		setViewportView (m_canvas);
		addComponentListener (m_resizeListener);

		JViewport viewport = getViewport ();
		viewport.setOpaque (true);
		viewport.setBackground (GVTPalette.current ().background);
		// blitting is the fastest way to scroll.
		viewport.setScrollMode (JViewport.BLIT_SCROLL_MODE);

		m_popupMenu = new GVTPopupMenu (controller, this);

		graph.addListener (m_graphListener);
		updateCanvasSize ();
	}

	/**
	 * Picks up the colors of a new theme.
	 */
	@Override
	public void updateUI ()
	{
		super.updateUI ();
		// called by the JScrollPane constructor before the view port exists
		if (getViewport () != null)
			getViewport ().setBackground (GVTPalette.current ().background);
	}

	public GVTGraph getGraph ()
	{
		return m_graph;
	}

	/**
	 * @return	the part of the graph on screen, in graph coordinates.
	 */
	public Rectangle2D getVisibleRegion ()
	{
		Rectangle view = getViewport ().getViewRect ();
		double scale = m_canvas.getScale ();
		return new Rectangle2D.Double (view.x / scale, view.y / scale, view.width / scale, view.height / scale);
	}

	/**
	 * @return	an image of the part of the graph on screen, painted the way it is
	 *			shown, at the current zoom.
	 */
	public BufferedImage createVisibleImage ()
	{
		Rectangle view = getViewport ().getViewRect ();
		BufferedImage image = new BufferedImage (Math.max (1, view.width), Math.max (1, view.height), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics ();
		try
		{
			g.translate (-view.x, -view.y);
			g.setClip (view);
			m_canvas.paint (g);
		}
		finally
		{
			g.dispose ();
		}
		return image;
	}

	/**
	 * @return	the component that the graph is painted on.
	 */
	public JComponent getGraphControl ()
	{
		return m_canvas;
	}

	public void addSelectionListener (GVTSelectionListener listener)
	{
		m_selectionListeners.add (listener);
	}

	public void removeSelectionListener (GVTSelectionListener listener)
	{
		m_selectionListeners.remove (listener);
	}

	/**
	 * Called when the user clicks on a node (or on an empty space).
	 */
	void selectByUser (int index)
	{
		if (m_graph.setSelected (index) && index >= 0)
		{
			RelationNode node = m_graph.getNode (index);
			for (GVTSelectionListener listener : m_selectionListeners.toArray (new GVTSelectionListener[m_selectionListeners.size ()]))
				listener.nodeSelected (node);
		}
	}

	void showPopup (RelationNode node, int x, int y)
	{
		m_popupMenu.show (node, x, y);
	}

	private void updateCanvasSize ()
	{
		Dimension d = m_canvas.computeSize ();
		if (!d.equals (m_canvas.getPreferredSize ()) || !d.equals (m_canvas.getSize ()))
		{
			m_canvas.setPreferredSize (d);
			// set the size immediately such that scrolling can be done
			// right away without waiting for the layout.
			getViewport ().setViewSize (d);
			m_canvas.revalidate ();
		}
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Selection / scrolling
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * Selects the node without notifying the selection listeners.
	 */
	public void setSelectedNode (RelationNode node)
	{
		m_graph.setSelected (m_graph.indexOf (node));
	}

	/**
	 * Scrolls the view such that the specified node is in the center, and
	 * selects it.
	 */
	public void center (RelationNode node)
	{
		int index = m_graph.indexOf (node);
		if (index < 0)
			return;
		updateCanvasSize ();
		double scale = m_canvas.getScale ();
		scrollCenterTo (m_graph.getCenterX (index) * scale, m_graph.getCenterY (index) * scale);
		m_graph.setSelected (index);
	}

	/**
	 * Scrolls the view such that the specified canvas location is at the
	 * center of the view port.
	 */
	private void scrollCenterTo (double x, double y)
	{
		JViewport viewport = getViewport ();
		Dimension extent = viewport.getExtentSize ();
		Dimension size = m_canvas.getSize ();
		int px = (int)Math.round (x - extent.width / 2.0);
		int py = (int)Math.round (y - extent.height / 2.0);
		px = Math.max (0, Math.min (px, size.width - extent.width));
		py = Math.max (0, Math.min (py, size.height - extent.height));
		viewport.setViewPosition (new Point (px, py));
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Zooming
	//
	//////////////////////////////////////////////////////////////////////

	public double getScale ()
	{
		return m_canvas.getScale ();
	}

	public void zoomIn ()
	{
		zoomTo (m_canvas.getScale () * ZOOM_FACTOR, true);
	}

	public void zoomOut ()
	{
		zoomTo (m_canvas.getScale () / ZOOM_FACTOR, true);
	}

	/**
	 * Zooms to the specified scale.
	 *
	 * @param	newScale
	 *			the new scale.
	 * @param	center
	 *			true to keep the center of the view at the same location of
	 *			the graph.  false to keep the top left corner.
	 */
	public void zoomTo (double newScale, boolean center)
	{
		newScale = Math.max (MIN_SCALE, Math.min (MAX_SCALE, newScale));
		double oldScale = m_canvas.getScale ();
		if (newScale == oldScale)
			return;

		Rectangle view = getViewport ().getViewRect ();
		double gx, gy;
		if (center)
		{
			gx = (view.x + view.width / 2.0) / oldScale;
			gy = (view.y + view.height / 2.0) / oldScale;
		}
		else
		{
			gx = view.x / oldScale;
			gy = view.y / oldScale;
		}

		m_canvas.setScale (newScale);
		updateCanvasSize ();

		if (center)
		{
			scrollCenterTo (gx * newScale, gy * newScale);
		}
		else
		{
			scrollCenterTo (gx * newScale + view.width / 2.0, gy * newScale + view.height / 2.0);
		}
		m_canvas.repaint ();
	}

	/**
	 * Zooms such that the specified region of the canvas fills the view.
	 *
	 * @param	rect
	 *			the region in canvas coordinates (at the current scale).
	 */
	void zoomToRect (Rectangle rect)
	{
		double oldScale = m_canvas.getScale ();
		Dimension extent = getViewport ().getExtentSize ();
		double factor = Math.min (extent.getWidth () / rect.width, extent.getHeight () / rect.height);
		double gx = rect.getCenterX () / oldScale;
		double gy = rect.getCenterY () / oldScale;

		double newScale = Math.max (MIN_SCALE, Math.min (MAX_SCALE, oldScale * factor));
		m_canvas.setScale (newScale);
		updateCanvasSize ();
		scrollCenterTo (gx * newScale, gy * newScale);
		m_canvas.repaint ();
	}

	@Override
	protected void processMouseWheelEvent (MouseWheelEvent e)
	{
		if (e.isControlDown () && !e.isShiftDown () && !e.isAltDown ())
		{
			if (e.getWheelRotation () < 0)
			{
				zoomIn ();
			}
			else if (e.getWheelRotation () > 0)
			{
				zoomOut ();
			}
			e.consume ();
		}
		else
		{
			super.processMouseWheelEvent (e);
		}
	}
}
