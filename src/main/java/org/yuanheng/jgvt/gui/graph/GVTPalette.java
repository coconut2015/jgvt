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

import java.awt.Color;

import org.yuanheng.jgvt.UiState;
import org.yuanheng.jgvt.gui.Theme;

/**
 * The colors used to draw the graph on screen, for light and dark themes.
 * Branch and tag labels keep gitk's colors in both.  Exports always use the
 * light colors.
 * <p>
 * The colors named in {@link #NAMES} can be changed in the Preferences dialog.
 * They are saved in the file jgvt-ui.properties in the user's directory, with
 * keys such as "graph.light.fileFirst" or "graph.dark.vertexFill", given as
 * "#rrggbb".  The commit fill (vertexFill) is also the fill of the hash in the
 * blame view.
 *
 * @author Heng Yuan
 */
public final class GVTPalette
{
	/** the names of the configurable colors, in the order of the dialog. */
	public final static String[] NAMES = { "vertexFill", "vertexFont", "fileFirst", "fileUnchanged" };

	public final static GVTPalette LIGHT = new GVTPalette ("light",
		GVTGraph.COLOR_BACKGROUND, GVTGraph.COLOR_VERTEX_FILL, GVTGraph.COLOR_VERTEX_SELECTED_FILL,
		GVTGraph.COLOR_VERTEX_FONT, GVTGraph.COLOR_SELECTION_BORDER, GVTGraph.EDGE_COLORS,
		new Color (0x59a869), new Color (0xb4b4b4));

	public final static GVTPalette DARK = new GVTPalette ("dark",
		new Color (0x2b2b2b), new Color (0x4a6f94), new Color (0xc0392b),
		new Color (0xf0f0f0), new Color (0x00ff00),
		new Color[] { new Color (0xa9b7c6), new Color (0x5cb85c), new Color (0xff6b6b) },
		new Color (0x5cb85c), new Color (0x6e6e6e));

	public final Color background;
	/** the fill of a commit: blue by default. */
	public Color vertexFill;
	public final Color vertexSelectedFill;
	/** the text of the hash of a commit. */
	public Color vertexFont;
	public final Color selectionBorder;
	/** the fill of the first change of a file that is shown: green by default. */
	public Color fileFirst;
	/** the fill of a commit that did not change a file that is shown: gray by default. */
	public Color fileUnchanged;
	/** Indexed by edge type. */
	private final Color[] m_edgeColors;
	private final String m_theme;
	/** the defaults of the configurable colors, indexed as {@link #NAMES}. */
	private final Color[] m_defaults;

	private GVTPalette (String theme, Color background, Color vertexFill, Color vertexSelectedFill, Color vertexFont,
						Color selectionBorder, Color[] edgeColors, Color fileFirst, Color fileUnchanged)
	{
		m_theme = theme;
		this.background = background;
		this.vertexSelectedFill = vertexSelectedFill;
		this.selectionBorder = selectionBorder;
		m_edgeColors = edgeColors.clone ();
		m_defaults = new Color[] { vertexFill, vertexFont, fileFirst, fileUnchanged };
		reload ();
	}

	/**
	 * Reads the configurable colors again, after they were changed.  Must be
	 * called on the event dispatch thread.
	 */
	public void reload ()
	{
		vertexFill = configured (NAMES[0]);
		vertexFont = configured (NAMES[1]);
		fileFirst = configured (NAMES[2]);
		fileUnchanged = configured (NAMES[3]);
	}

	/** Reloads the palettes of both themes. */
	public static void reloadAll ()
	{
		LIGHT.reload ();
		DARK.reload ();
	}

	private Color configured (String name)
	{
		return UiState.getColor (key (m_theme, name), getDefault (name));
	}

	/**
	 * @return	the key of a configurable color in jgvt-ui.properties.
	 */
	public static String key (String theme, String name)
	{
		return "graph." + theme + "." + name;
	}

	/**
	 * @return	the palette of the theme named "light" or "dark".
	 */
	public static GVTPalette get (String theme)
	{
		return "dark".equalsIgnoreCase (theme) ? DARK : LIGHT;
	}

	/**
	 * @return	the default of a configurable color.
	 */
	public Color getDefault (String name)
	{
		return m_defaults[indexOf (name)];
	}

	/**
	 * @return	the color in use for a configurable color.
	 */
	public Color getColor (String name)
	{
		switch (indexOf (name))
		{
			case 0:
				return vertexFill;
			case 1:
				return vertexFont;
			case 2:
				return fileFirst;
			default:
				return fileUnchanged;
		}
	}

	private static int indexOf (String name)
	{
		for (int i = 0; i < NAMES.length; ++i)
		{
			if (NAMES[i].equals (name))
				return i;
		}
		throw new IllegalArgumentException ("Unknown graph color: " + name);
	}

	public Color getEdgeColor (byte edgeType)
	{
		return m_edgeColors[edgeType];
	}

	/**
	 * @return	the palette of the current theme.
	 */
	public static GVTPalette current ()
	{
		return Theme.isDark () ? DARK : LIGHT;
	}
}
