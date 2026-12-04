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

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTLabel;
import org.yuanheng.jgvt.gui.graph.IntList;

/**
 * Exports the graph as an SVG file.
 *
 * @author Heng Yuan
 */
class SvgExporter
{
	private final GVTGraph m_graph;
	/** the most commits the file may have. */
	private final int m_maxNodes;
	/** the part of the graph to export, in graph coordinates, or null for all of it. */
	private final Rectangle2D m_region;

	public SvgExporter (GVTGraph graph)
	{
		this (graph, Defaults.EXPORT_NODES, null);
	}

	/**
	 * @param	maxNodes
	 *			the most commits the file may have.  {@link #save (File)} refuses a
	 *			larger graph.
	 */
	public SvgExporter (GVTGraph graph, int maxNodes)
	{
		this (graph, maxNodes, null);
	}

	/**
	 * @param	maxNodes
	 *			the most commits the file may have.  {@link #save (File)} refuses a
	 *			larger graph.
	 * @param	region
	 *			the part of the graph to export, in graph coordinates, or null for
	 *			the whole graph.  Only the commits and edges in the region are written.
	 */
	public SvgExporter (GVTGraph graph, int maxNodes, Rectangle2D region)
	{
		m_graph = graph;
		m_maxNodes = maxNodes;
		m_region = region;
	}

	/**
	 * @return	the indexes of the commits to export.
	 */
	private int[] selectNodes ()
	{
		if (m_region == null)
		{
			int[] all = new int[m_graph.getNodeCount ()];
			for (int i = 0; i < all.length; ++i)
				all[i] = i;
			return all;
		}
		IntList list = new IntList ();
		m_graph.findNodes (m_region.getMinX (), m_region.getMinY (), m_region.getMaxX (), m_region.getMaxY (), list);
		return Arrays.copyOf (list.data (), list.size ());
	}

	/**
	 * @return	the indexes of the edges to export.
	 */
	private int[] selectEdges ()
	{
		int numEdges = m_graph.getEdgeCount ();
		if (m_region == null)
		{
			int[] all = new int[numEdges];
			for (int e = 0; e < numEdges; ++e)
				all[e] = e;
			return all;
		}
		IntList list = new IntList ();
		for (int e = 0; e < numEdges; ++e)
		{
			if (m_graph.edgeIntersects (e, m_region.getMinX (), m_region.getMinY (), m_region.getMaxX (), m_region.getMaxY ()))
				list.add (e);
		}
		return Arrays.copyOf (list.data (), list.size ());
	}

	public void save (File file) throws IOException
	{
		ExportLimit.check (selectNodes ().length, m_maxNodes);
		try (Writer writer = new BufferedWriter (new OutputStreamWriter (new FileOutputStream (file), StandardCharsets.UTF_8)))
		{
			write (writer);
		}
	}

	private static String fmt (double v)
	{
		if (v == Math.rint (v))
			return Long.toString ((long)v);
		return String.format (Locale.ROOT, "%.2f", v);
	}

	private static String color (Color c)
	{
		return String.format (Locale.ROOT, "#%02x%02x%02x", c.getRed (), c.getGreen (), c.getBlue ());
	}

	private static String escape (String s)
	{
		StringBuilder builder = new StringBuilder (s.length ());
		for (int i = 0; i < s.length (); ++i)
		{
			char c = s.charAt (i);
			switch (c)
			{
				case '&':
					builder.append ("&amp;");
					break;
				case '<':
					builder.append ("&lt;");
					break;
				case '>':
					builder.append ("&gt;");
					break;
				case '"':
					builder.append ("&quot;");
					break;
				default:
					builder.append (c);
			}
		}
		return builder.toString ();
	}

	private void writeLabel (Writer w, GVTLabel label, double x, double cy, String clipId) throws IOException
	{
		double top = cy - GVTLabel.HEIGHT / 2;
		double h = GVTLabel.HEIGHT;
		double width = label.getWidth ();
		String outline = color (GVTLabel.COLOR_OUTLINE);
		if (label.getKind () == GVTLabel.Kind.TAG)
		{
			w.write ("<polygon class=\"ref\" points=\"" + fmt (x) + "," + fmt (cy) + " " + fmt (x + h / 2) + "," + fmt (top) + " "
					 + fmt (x + width) + "," + fmt (top) + " " + fmt (x + width) + "," + fmt (top + h) + " " + fmt (x + h / 2) + "," + fmt (top + h)
					 + "\" fill=\"" + color (label.getColor ()) + "\" stroke=\"" + outline + "\"/>\n");
		}
		else
		{
			String box = "x=\"" + fmt (x) + "\" y=\"" + fmt (top) + "\" width=\"" + fmt (width) + "\" height=\"" + fmt (h)
						 + "\" rx=\"" + fmt (GVTLabel.ARC / 2) + "\"";
			w.write ("<rect class=\"ref\" " + box + " fill=\"" + color (label.getColor ()) + "\"/>\n");
			if (label.getPrefixWidth () > 0)
			{
				w.write ("<clipPath id=\"" + clipId + "\"><rect class=\"ref\" " + box + "/></clipPath>\n");
				w.write ("<rect class=\"ref\" x=\"" + fmt (x) + "\" y=\"" + fmt (top) + "\" width=\"" + fmt (label.getTextStart () + label.getPrefixWidth ())
						 + "\" height=\"" + fmt (h) + "\" fill=\"" + color (GVTLabel.COLOR_REMOTE) + "\" clip-path=\"url(#" + clipId + ")\"/>\n");
			}
			w.write ("<rect class=\"ref\" " + box + " fill=\"none\" stroke=\"" + outline + "\"/>\n");
		}

		double textX = x + label.getTextStart ();
		String fill = " fill=\"" + color (GVTLabel.COLOR_TEXT) + "\"";
		if (label.getPrefixWidth () > 0)
		{
			w.write ("<text class=\"ref\" x=\"" + fmt (textX) + "\" y=\"" + fmt (cy) + "\"" + fill + ">" + escape (label.getPrefix ()) + "</text>\n");
			textX += label.getPrefixWidth ();
		}
		w.write ("<text class=\"ref\" x=\"" + fmt (textX) + "\" y=\"" + fmt (cy) + "\"" + fill
				 + (label.isCurrent () ? " font-weight=\"bold\"" : "") + ">" + escape (label.getName ()) + "</text>\n");
	}

	void write (Writer w) throws IOException
	{
		GVTGraph graph = m_graph;
		int[] nodes = selectNodes ();
		int[] edges = selectEdges ();

		double minX;
		double minY;
		double width;
		double height;
		if (m_region != null)
		{
			// the part of the graph on screen
			minX = m_region.getMinX ();
			minY = m_region.getMinY ();
			width = Math.max (1, m_region.getWidth ());
			height = Math.max (1, m_region.getHeight ());
		}
		else
		{
			// compute the bounding box of the graph to crop the image
			minX = Double.MAX_VALUE;
			minY = Double.MAX_VALUE;
			for (int i : nodes)
			{
				minX = Math.min (minX, graph.getX (i));
				minY = Math.min (minY, graph.getY (i));
			}
			if (nodes.length == 0)
			{
				minX = 0;
				minY = 0;
			}
			final double margin = 10;
			minX -= margin;
			minY -= margin;
			width = Math.max (1, graph.getMaxX () + margin - minX);
			height = Math.max (1, graph.getMaxY () + margin - minY);
		}

		double nodeW = graph.getNodeWidth ();
		double nodeH = graph.getNodeHeight ();
		double fontSize = GVTGraph.VERTEX_FONT.getSize2D ();

		w.write ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
		w.write ("<svg xmlns=\"http://www.w3.org/2000/svg\" version=\"1.1\" width=\"" + fmt (Math.ceil (width)) + "\" height=\"" + fmt (Math.ceil (height)) +
				 "\" viewBox=\"" + fmt (minX) + " " + fmt (minY) + " " + fmt (width) + " " + fmt (height) + "\">\n");
		w.write ("<rect x=\"" + fmt (minX) + "\" y=\"" + fmt (minY) + "\" width=\"" + fmt (width) + "\" height=\"" + fmt (height) + "\" fill=\"" + color (GVTGraph.COLOR_BACKGROUND) + "\"/>\n");

		// arrow head markers
		w.write ("<defs>\n");
		for (byte type = GVTGraph.EDGE_BRANCH; type <= GVTGraph.EDGE_MERGE; ++type)
		{
			double s = GVTGraph.ARROW_SIZE;
			w.write ("<marker id=\"arrow" + type + "\" markerUnits=\"userSpaceOnUse\" markerWidth=\"" + fmt (s) + "\" markerHeight=\"" + fmt (s) +
					 "\" refX=\"" + fmt (s) + "\" refY=\"" + fmt (s / 2) + "\" orient=\"auto\" overflow=\"visible\">" +
					 "<path d=\"M " + fmt (s) + " " + fmt (s / 2) + " L 0 0 L " + fmt (s / 4) + " " + fmt (s / 2) + " L 0 " + fmt (s) + " Z\" fill=\"" + color (GVTGraph.EDGE_COLORS[type]) + "\"/></marker>\n");
		}
		w.write ("</defs>\n");

		// edges
		double[] pts = new double[8];
		w.write ("<g fill=\"none\" stroke-width=\"1\">\n");
		for (int e : edges)
		{
			byte type = graph.getEdgeType (e);
			boolean curve = graph.getEdgeGeometry (e, pts);
			StringBuilder d = new StringBuilder ();
			d.append ("M ").append (fmt (pts[0])).append (' ').append (fmt (pts[1]));
			if (curve)
				d.append (" C ").append (fmt (pts[2])).append (' ').append (fmt (pts[3]))
				 .append (' ').append (fmt (pts[4])).append (' ').append (fmt (pts[5]));
			else
				d.append (" L");
			d.append (' ').append (fmt (pts[6])).append (' ').append (fmt (pts[7]));
			w.write ("<path d=\"" + d + "\" stroke=\"" + color (GVTGraph.EDGE_COLORS[type]) + "\"");
			if (type != GVTGraph.EDGE_COMMIT)
				w.write (" marker-end=\"url(#arrow" + type + ")\"");
			w.write ("/>\n");
		}
		w.write ("</g>\n");

		String fontAttrs = "font-family=\"" + GVTGraph.VERTEX_FONT.getFamily () + "\" font-size=\"" + fmt (fontSize) + "\" dominant-baseline=\"central\"";

		// branch and tag labels (gitk style), below the nodes so that long
		// labels do not hide the nodes to their right
		w.write ("<g " + fontAttrs + " text-anchor=\"start\" stroke-width=\"1\">\n");
		int clipId = 0;
		for (int i : nodes)
		{
			double x = graph.getX (i) + nodeW;
			double cy = graph.getCenterY (i);
			for (GVTLabel label : graph.getRefLabels (i))
			{
				x += GVTLabel.GAP;
				writeLabel (w, label, x, cy, "ref" + (clipId++));
				x += label.getWidth ();
			}
		}
		w.write ("</g>\n");

		// nodes
		w.write ("<g fill=\"" + color (GVTGraph.COLOR_VERTEX_FILL) + "\">\n");
		for (int i : nodes)
		{
			w.write ("<rect x=\"" + fmt (graph.getX (i)) + "\" y=\"" + fmt (graph.getY (i)) + "\" width=\"" + fmt (nodeW) + "\" height=\"" + fmt (nodeH) +
					 "\" rx=\"" + fmt (nodeH / 2) + "\" ry=\"" + fmt (nodeH / 2) + "\"/>\n");
		}
		w.write ("</g>\n");

		// commit labels
		w.write ("<g " + fontAttrs + " text-anchor=\"middle\" fill=\"" + color (GVTGraph.COLOR_VERTEX_FONT) + "\">\n");
		for (int i : nodes)
		{
			w.write ("<text x=\"" + fmt (graph.getCenterX (i)) + "\" y=\"" + fmt (graph.getCenterY (i)) + "\">" + escape (graph.getLabel (i)) + "</text>\n");
		}
		w.write ("</g>\n");

		w.write ("</svg>\n");
	}
}
