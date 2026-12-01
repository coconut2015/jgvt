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
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.yuanheng.jgvt.gui.graph.GVTGraph;

/**
 * Exports the graph as an SVG file.
 *
 * @author Heng Yuan
 */
class SvgExporter
{
	private final GVTGraph m_graph;

	public SvgExporter (GVTGraph graph)
	{
		m_graph = graph;
	}

	public void save (File file) throws IOException
	{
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

	void write (Writer w) throws IOException
	{
		GVTGraph graph = m_graph;
		int numNodes = graph.getNodeCount ();
		int numEdges = graph.getEdgeCount ();

		// compute the bounding box of the graph to crop the image
		double minX = Double.MAX_VALUE;
		double minY = Double.MAX_VALUE;
		for (int i = 0; i < numNodes; ++i)
		{
			minX = Math.min (minX, graph.getX (i));
			minY = Math.min (minY, graph.getY (i));
		}
		if (numNodes == 0)
		{
			minX = 0;
			minY = 0;
		}
		final double margin = 10;
		minX -= margin;
		minY -= margin;
		double width = Math.max (1, graph.getMaxX () + margin - minX);
		double height = Math.max (1, graph.getMaxY () + margin - minY);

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
		double[] pts = new double[6];
		w.write ("<g fill=\"none\" stroke-width=\"1\">\n");
		for (int e = 0; e < numEdges; ++e)
		{
			byte type = graph.getEdgeType (e);
			boolean curve = graph.getEdgeGeometry (e, pts);
			StringBuilder d = new StringBuilder ();
			d.append ("M ").append (fmt (pts[0])).append (' ').append (fmt (pts[1]));
			if (curve)
				d.append (" Q ").append (fmt (pts[2])).append (' ').append (fmt (pts[3]));
			else
				d.append (" L");
			d.append (' ').append (fmt (pts[4])).append (' ').append (fmt (pts[5]));
			w.write ("<path d=\"" + d + "\" stroke=\"" + color (GVTGraph.EDGE_COLORS[type]) + "\"");
			if (type != GVTGraph.EDGE_COMMIT)
				w.write (" marker-end=\"url(#arrow" + type + ")\"");
			w.write ("/>\n");
		}
		w.write ("</g>\n");

		// nodes
		w.write ("<g fill=\"" + color (GVTGraph.COLOR_VERTEX_FILL) + "\">\n");
		for (int i = 0; i < numNodes; ++i)
		{
			w.write ("<rect x=\"" + fmt (graph.getX (i)) + "\" y=\"" + fmt (graph.getY (i)) + "\" width=\"" + fmt (nodeW) + "\" height=\"" + fmt (nodeH) +
					 "\" rx=\"" + fmt (nodeH / 2) + "\" ry=\"" + fmt (nodeH / 2) + "\"/>\n");
		}
		w.write ("</g>\n");

		// labels
		String fontAttrs = "font-family=\"" + GVTGraph.VERTEX_FONT.getFamily () + "\" font-size=\"" + fmt (fontSize) + "\" dominant-baseline=\"central\"";
		w.write ("<g " + fontAttrs + " text-anchor=\"middle\" fill=\"" + color (GVTGraph.COLOR_VERTEX_FONT) + "\">\n");
		for (int i = 0; i < numNodes; ++i)
		{
			w.write ("<text x=\"" + fmt (graph.getCenterX (i)) + "\" y=\"" + fmt (graph.getCenterY (i)) + "\">" + escape (graph.getLabel (i)) + "</text>\n");
		}
		w.write ("</g>\n");

		// annotations
		w.write ("<g " + fontAttrs + " text-anchor=\"start\" fill=\"" + color (GVTGraph.COLOR_TAG_FONT) + "\">\n");
		for (int i = 0; i < numNodes; ++i)
		{
			String annot = graph.getAnnotation (i);
			if (annot == null)
				continue;
			w.write ("<text x=\"" + fmt (graph.getX (i) + nodeW) + "\" y=\"" + fmt (graph.getCenterY (i)) + "\">" + escape (annot) + "</text>\n");
		}
		w.write ("</g>\n");

		w.write ("</svg>\n");
	}
}
