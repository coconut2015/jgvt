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
package org.yuanheng.jgvt.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;

import javax.swing.Icon;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.util.UIScale;

/**
 * The toolbar and menu icons.  They are vector drawings on a 16 x 16 grid,
 * scaled to the icon size and the UI scale, and they take their colors from
 * the current theme when painted, so a theme change needs no reload.
 *
 * @author	Heng Yuan
 */
public class Icons
{
	/** Toolbar icon size before UI scaling. */
	private final static int LARGE = 20;
	/** Menu icon size before UI scaling. */
	private final static int SMALL = 16;

	private final static Icons s_icons = new Icons ();

	public static Icons getInstance ()
	{
		return s_icons;
	}

	public final Icon SAVE;
	public final Icon SAVE_SMALL;
	public final Icon SEARCH;
	public final Icon SEARCH_SMALL;
	public final Icon SEARCHBRANCH;
	public final Icon SEARCHBRANCH_SMALL;
	public final Icon SEARCHTAG;
	public final Icon SEARCHTAG_SMALL;
	public final Icon ZOOMIN;
	public final Icon ZOOMIN_SMALL;
	public final Icon ZOOMOUT;
	public final Icon ZOOMOUT_SMALL;
	public final Icon ZOOMRESET;
	public final Icon ZOOMRESET_SMALL;
	public final Icon ABOUT;
	public final Icon ABOUT_SMALL;
	public final Icon BACK;
	public final Icon BACK_SMALL;

	private Icons ()
	{
		Glyph save = new Glyph ()
			.stroke (Tint.FOREGROUND, 1.5f, path (2, 9.5, 2, 14, 14, 14, 14, 9.5))
			.stroke (Tint.BLUE, 1.75f, new Line2D.Double (8, 11, 8, 2.25))
			.stroke (Tint.BLUE, 1.75f, path (4.5, 5.5, 8, 2, 11.5, 5.5));
		SAVE = save.icon (LARGE);
		SAVE_SMALL = save.icon (SMALL);

		// a commit seen through a magnifying glass
		Glyph search = magnifier ()
			.fill (Tint.BLUE, new RoundRectangle2D.Double (3.5, 5.1, 6.5, 3.3, 3.3, 3.3));
		SEARCH = search.icon (LARGE);
		SEARCH_SMALL = search.icon (SMALL);

		// a branch forking off a line
		Glyph searchBranch = new Glyph ()
			.stroke (Tint.GREEN, 1.5f, new Line2D.Double (4, 3, 4, 12.5))
			.stroke (Tint.GREEN, 1.5f, curve (11.5, 4.5, 11.5, 8.5, 4, 7.5, 4, 11))
			.fill (Tint.GREEN, circle (4, 3, 2))
			.fill (Tint.GREEN, circle (4, 12.5, 2))
			.fill (Tint.GREEN, circle (11.5, 3.5, 2))
			.magnifierBadge ();
		SEARCHBRANCH = searchBranch.icon (LARGE);
		SEARCHBRANCH_SMALL = searchBranch.icon (SMALL);

		// a tag with a hole
		Path2D tag = path (1.25, 1.25, 7.5, 1.25, 13.25, 7, 7, 13.25, 1.25, 7.5);
		tag.closePath ();
		Area tagArea = new Area (tag);
		tagArea.add (new Area (roundStroke (1.5f).createStrokedShape (tag)));
		tagArea.subtract (new Area (circle (4.75, 4.75, 1.4)));
		Glyph searchTag = new Glyph ()
			.fill (Tint.YELLOW, tagArea)
			.magnifierBadge ();
		SEARCHTAG = searchTag.icon (LARGE);
		SEARCHTAG_SMALL = searchTag.icon (SMALL);

		Glyph zoomIn = magnifier ()
			.stroke (Tint.FOREGROUND, 1.5f, new Line2D.Double (4.5, 6.75, 9, 6.75))
			.stroke (Tint.FOREGROUND, 1.5f, new Line2D.Double (6.75, 4.5, 6.75, 9));
		ZOOMIN = zoomIn.icon (LARGE);
		ZOOMIN_SMALL = zoomIn.icon (SMALL);

		Glyph zoomOut = magnifier ()
			.stroke (Tint.FOREGROUND, 1.5f, new Line2D.Double (4.5, 6.75, 9, 6.75));
		ZOOMOUT = zoomOut.icon (LARGE);
		ZOOMOUT_SMALL = zoomOut.icon (SMALL);

		// "1" for the actual size
		Glyph zoomReset = magnifier ()
			.stroke (Tint.FOREGROUND, 1.4f, path (5.6, 5.25, 7, 4.25, 7, 9.25));
		ZOOMRESET = zoomReset.icon (LARGE);
		ZOOMRESET_SMALL = zoomReset.icon (SMALL);

		// a circled "i", the letter cut out of the circle
		Area about = new Area (circle (8, 8, 7));
		about.subtract (new Area (circle (8, 4.6, 1.15)));
		about.subtract (new Area (roundStroke (2f).createStrokedShape (new Line2D.Double (8, 7.4, 8, 11.6))));
		Glyph aboutGlyph = new Glyph ().fill (Tint.BLUE, about);
		ABOUT = aboutGlyph.icon (LARGE);
		ABOUT_SMALL = aboutGlyph.icon (SMALL);

		// a left arrow, the mirror of the arrow that opens a line's commit in the blame view
		Glyph back = new Glyph ()
			.stroke (Tint.FOREGROUND, 1.5f, new Line2D.Double (3, 8, 13, 8))
			.stroke (Tint.FOREGROUND, 1.5f, path (7, 4, 3, 8, 7, 12));
		BACK = back.icon (LARGE);
		BACK_SMALL = back.icon (SMALL);
	}

	/**
	 * @return	a glyph with a large magnifying glass, used by the zoom icons.
	 */
	private static Glyph magnifier ()
	{
		return new Glyph ()
			.stroke (Tint.FOREGROUND, 1.5f, circle (6.75, 6.75, 4.75))
			.stroke (Tint.FOREGROUND, 2.25f, new Line2D.Double (10.4, 10.4, 14.25, 14.25));
	}

	private static BasicStroke roundStroke (float width)
	{
		return new BasicStroke (width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	}

	private static Ellipse2D circle (double cx, double cy, double r)
	{
		return new Ellipse2D.Double (cx - r, cy - r, 2 * r, 2 * r);
	}

	/**
	 * @return	a polyline through the given x, y pairs.
	 */
	private static Path2D path (double... xy)
	{
		Path2D.Double p = new Path2D.Double ();
		p.moveTo (xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2)
			p.lineTo (xy[i], xy[i + 1]);
		return p;
	}

	private static Path2D curve (double x1, double y1, double cx1, double cy1, double cx2, double cy2, double x2, double y2)
	{
		Path2D.Double p = new Path2D.Double ();
		p.moveTo (x1, y1);
		p.curveTo (cx1, cy1, cx2, cy2, x2, y2);
		return p;
	}

	/**
	 * The theme colors an icon uses.  The keys are FlatLaf's colors for
	 * action icons; the fallbacks are their light values.
	 */
	private enum Tint
	{
		FOREGROUND ("Actions.Grey", 0x6e6e6e),
		BLUE ("Actions.Blue", 0x389fd6),
		GREEN ("Actions.Green", 0x59a869),
		YELLOW ("Actions.Yellow", 0xeda200);

		private final String m_key;
		private final Color m_fallback;

		Tint (String key, int fallback)
		{
			m_key = key;
			m_fallback = new Color (fallback);
		}

		Color getColor ()
		{
			Color c = UIManager.getColor (m_key);
			return c == null ? m_fallback : c;
		}
	}

	private final static class Layer
	{
		final Tint tint;
		Area area;

		Layer (Tint tint, Area area)
		{
			this.tint = tint;
			this.area = area;
		}
	}

	/**
	 * A drawing made of filled areas, each painted in a theme color.
	 */
	private final static class Glyph
	{
		private final ArrayList<Layer> m_layers = new ArrayList<Layer> ();

		Glyph fill (Tint tint, Shape shape)
		{
			m_layers.add (new Layer (tint, new Area (shape)));
			return this;
		}

		Glyph stroke (Tint tint, float width, Shape shape)
		{
			return fill (tint, roundStroke (width).createStrokedShape (shape));
		}

		/**
		 * Adds a small magnifying glass at the bottom right, with a gap cut
		 * out of what is below it.
		 */
		Glyph magnifierBadge ()
		{
			Ellipse2D lens = circle (10.75, 10.75, 2.9);
			Line2D handle = new Line2D.Double (13, 13, 15, 15);
			Area gap = new Area (circle (10.75, 10.75, 2.9 + 0.75 + 1.25));
			gap.add (new Area (roundStroke (2f + 2.5f).createStrokedShape (handle)));
			for (Layer layer : m_layers)
				layer.area.subtract (gap);
			stroke (Tint.FOREGROUND, 1.5f, lens);
			stroke (Tint.FOREGROUND, 2f, handle);
			return this;
		}

		Icon icon (int size)
		{
			return new VectorIcon (this, size, false);
		}

		void paint (Graphics2D g, Color disabledColor)
		{
			for (Layer layer : m_layers)
			{
				g.setColor (disabledColor != null ? disabledColor : layer.tint.getColor ());
				g.fill (layer.area);
			}
		}
	}

	private final static class VectorIcon implements Icon, FlatLaf.DisabledIconProvider
	{
		private final Glyph m_glyph;
		private final int m_size;
		private final boolean m_disabled;

		VectorIcon (Glyph glyph, int size, boolean disabled)
		{
			m_glyph = glyph;
			m_size = size;
			m_disabled = disabled;
		}

		@Override
		public void paintIcon (Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create ();
			try
			{
				g2.setRenderingHint (RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setRenderingHint (RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
				g2.translate (x, y);
				double scale = getIconWidth () / 16.0;
				g2.scale (scale, scale);
				Color disabledColor = null;
				if (m_disabled)
				{
					disabledColor = UIManager.getColor ("Label.disabledForeground");
					if (disabledColor == null)
						disabledColor = Color.GRAY;
				}
				m_glyph.paint (g2, disabledColor);
			}
			finally
			{
				g2.dispose ();
			}
		}

		@Override
		public int getIconWidth ()
		{
			return UIScale.scale (m_size);
		}

		@Override
		public int getIconHeight ()
		{
			return UIScale.scale (m_size);
		}

		@Override
		public Icon getDisabledIcon ()
		{
			return new VectorIcon (m_glyph, m_size, true);
		}
	}
}
