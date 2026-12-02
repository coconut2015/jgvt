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
package org.yuanheng.jgvt.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The application icon: a small version tree, white on a blue tile, so it
 * stands out on both light and dark task bars.  It is drawn in code at each
 * size; small sizes use a simpler drawing.
 *
 * @author	Heng Yuan
 */
public class AppIcon
{
	private final static int[] SIZES = { 16, 20, 24, 32, 40, 48, 64, 128, 256 };

	private final static Color TILE_TOP = new Color (0x4e8ef7);
	private final static Color TILE_BOTTOM = new Color (0x2353c4);
	private final static Color TILE_BORDER = new Color (0x1a409c);
	private final static Color LINE = Color.WHITE;
	private final static Color COMMIT = Color.WHITE;
	private final static Color BRANCH_COMMIT = new Color (0xffc53d);

	private static List<Image> s_images;

	/**
	 * @return	the icon at several sizes, for {@code Window.setIconImages}.
	 */
	public static synchronized List<Image> getImages ()
	{
		if (s_images == null)
		{
			List<Image> images = new ArrayList<Image> ();
			for (int size : SIZES)
				images.add (create (size));
			s_images = images;
		}
		return s_images;
	}

	/**
	 * Draws the icon.
	 *
	 * @param	size	the width and height in pixels.
	 * @return	the icon image.
	 */
	public static BufferedImage create (int size)
	{
		BufferedImage image = new BufferedImage (size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics ();
		try
		{
			g.setRenderingHint (RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint (RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			if (size < 32)
				paintSmall (g, size);
			else
				paintLarge (g, size);
		}
		finally
		{
			g.dispose ();
		}
		return image;
	}

	/**
	 * Draws on a 64 x 64 grid: three commits on the main line, a branch
	 * commit, and a merge arrow back to the main line.
	 */
	private static void paintLarge (Graphics2D g, int size)
	{
		double s = size / 64.0;
		g.scale (s, s);

		paintTile (g, new RoundRectangle2D.Double (2, 2, 60, 60, 16, 16), 2, 62, 1.5f);

		g.setColor (LINE);
		g.setStroke (new BasicStroke (3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		Path2D.Double edges = new Path2D.Double ();
		edges.moveTo (20, 9);
		edges.lineTo (20, 55);
		// branch out
		edges.moveTo (20, 17);
		edges.curveTo (20, 24, 43, 20, 43, 27);
		// merge back
		edges.moveTo (43, 33);
		edges.curveTo (43, 42, 37, 46, 32.5, 47.6);
		g.draw (edges);

		// arrow head at the end of the merge, pointing left and a bit down
		Path2D.Double head = new Path2D.Double ();
		head.moveTo (28.5, 49);
		head.lineTo (33.6, 44.3);
		head.lineTo (35.3, 49.9);
		head.closePath ();
		g.fill (head);
		g.draw (head);

		g.setColor (COMMIT);
		g.fill (pill (20, 14, 15, 8));
		g.fill (pill (20, 32, 15, 8));
		g.fill (pill (20, 50, 15, 8));
		g.setColor (BRANCH_COMMIT);
		g.fill (pill (43, 30, 15, 8));
	}

	/**
	 * Draws on a 16 x 16 grid: two commits on the main line and a branch
	 * commit, with lines thick enough to stay visible.
	 */
	private static void paintSmall (Graphics2D g, int size)
	{
		double s = size / 16.0;
		g.scale (s, s);

		paintTile (g, new RoundRectangle2D.Double (0.5, 0.5, 15, 15, 5, 5), 0.5, 15.5, 0.6f);

		g.setColor (LINE);
		g.setStroke (new BasicStroke (1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		Path2D.Double edges = new Path2D.Double ();
		edges.moveTo (5, 2.5);
		edges.lineTo (5, 13.5);
		edges.moveTo (5, 5);
		edges.curveTo (5, 7.5, 10.5, 6.5, 10.5, 9);
		g.draw (edges);

		g.setColor (COMMIT);
		g.fill (pill (5, 4.25, 5.5, 3.5));
		g.fill (pill (5, 11.75, 5.5, 3.5));
		g.setColor (BRANCH_COMMIT);
		g.fill (pill (10.5, 9.25, 5.5, 3.5));
	}

	private static void paintTile (Graphics2D g, RoundRectangle2D tile, double top, double bottom, float border)
	{
		g.setPaint (new GradientPaint (0, (float) top, TILE_TOP, 0, (float) bottom, TILE_BOTTOM));
		g.fill (tile);
		// a dark edge keeps the tile apart from a blue background
		g.setColor (TILE_BORDER);
		g.setStroke (new BasicStroke (border));
		double inset = border / 2.0;
		g.draw (new RoundRectangle2D.Double (tile.getX () + inset, tile.getY () + inset,
			tile.getWidth () - border, tile.getHeight () - border,
			tile.getArcWidth () - border, tile.getArcHeight () - border));
	}

	/**
	 * @return	a commit shape like the ones in the graph, centered at cx, cy.
	 */
	private static RoundRectangle2D pill (double cx, double cy, double w, double h)
	{
		return new RoundRectangle2D.Double (cx - w / 2, cy - h / 2, w, h, h, h);
	}
}
