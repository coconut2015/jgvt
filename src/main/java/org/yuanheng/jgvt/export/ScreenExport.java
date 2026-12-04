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
package org.yuanheng.jgvt.export;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import javax.imageio.ImageIO;

import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTGraphComponent;
import org.yuanheng.jgvt.gui.graph.IntList;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

import org.yuanheng.jgvt.Messages;

/**
 * Exports the part of the graph that is on screen, at the current zoom.  The
 * SVG export is subject to the graph limit, counted over the commits on screen.
 * The PNG export is not limited: its size is the size of the view.
 *
 * @author	Heng Yuan
 */
public final class ScreenExport
{
	private ScreenExport ()
	{
	}

	/**
	 * Saves the part of the graph on screen as SVG.
	 *
	 * @param	component
	 *			the graph view.
	 * @param	file
	 *			the file to write.
	 * @param	maxNodes
	 *			the most commits on screen that may be exported.
	 * @throws	IOException
	 *			if there are too many commits on screen, or the file cannot be written.
	 */
	public static void saveSvg (GVTGraphComponent component, File file, int maxNodes) throws IOException
	{
		new SvgExporter (component.getGraph (), maxNodes, component.getVisibleRegion ()).save (file);
	}

	/**
	 * Saves the part of the graph on screen as a Graphviz DOT file.
	 *
	 * @param	component
	 *			the graph view.
	 * @param	file
	 *			the file to write.
	 * @param	tree
	 *			the tree of the graph shown in the view.
	 * @param	options
	 *			the DOT options.
	 * @param	maxNodes
	 *			the most commits on screen that may be exported.
	 * @throws	IOException
	 *			if there are too many commits on screen, or the file cannot be written.
	 */
	public static void saveDot (GVTGraphComponent component, File file, RelationTree tree, DotOptions options, int maxNodes) throws IOException
	{
		GVTGraph graph = component.getGraph ();
		Rectangle2D region = component.getVisibleRegion ();
		IntList indexes = new IntList ();
		graph.findNodes (region.getMinX (), region.getMinY (), region.getMaxX (), region.getMaxY (), indexes);
		Set<RelationNode> included = new HashSet<RelationNode> ();
		for (int k = 0; k < indexes.size (); ++k)
		{
			included.add (graph.getNode (indexes.get (k)));
		}
		new DotExporter (options, maxNodes).save (file, "jgvt", tree, included);
	}

	/**
	 * Saves the part of the graph on screen as a PNG image, painted the way it
	 * is shown (including the colors of the current theme).  The image is the
	 * size of the view, so the graph limit does not apply.
	 *
	 * @param	component
	 *			the graph view.
	 * @param	file
	 *			the file to write.
	 * @throws	IOException
	 *			if the file cannot be written.
	 */
	public static void savePng (GVTGraphComponent component, File file) throws IOException
	{
		BufferedImage image = component.createVisibleImage ();
		if (!ImageIO.write (image, "png", file))
		{
			throw new IOException (Messages.get ("msg.noPng"));
		}
	}
}
