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

import org.yuanheng.jgvt.gui.Theme;

/**
 * The colors used to draw the graph on screen, for light and dark themes.
 * Branch and tag labels keep gitk's colors in both.  Exports always use the
 * light colors.
 *
 * @author Heng Yuan
 */
public final class GVTPalette
{
	public final static GVTPalette LIGHT = new GVTPalette (
		GVTGraph.COLOR_BACKGROUND, GVTGraph.COLOR_VERTEX_FILL, GVTGraph.COLOR_VERTEX_SELECTED_FILL,
		GVTGraph.COLOR_VERTEX_FONT, GVTGraph.COLOR_SELECTION_BORDER, GVTGraph.EDGE_COLORS);

	public final static GVTPalette DARK = new GVTPalette (
		new Color (0x2b2b2b), new Color (0x4a6f94), new Color (0xc0392b),
		new Color (0xf0f0f0), new Color (0x00ff00),
		new Color[] { new Color (0xa9b7c6), new Color (0x5cb85c), new Color (0xff6b6b) });

	public final Color background;
	public final Color vertexFill;
	public final Color vertexSelectedFill;
	public final Color vertexFont;
	public final Color selectionBorder;
	/** Indexed by edge type. */
	private final Color[] m_edgeColors;

	private GVTPalette (Color background, Color vertexFill, Color vertexSelectedFill, Color vertexFont, Color selectionBorder, Color[] edgeColors)
	{
		this.background = background;
		this.vertexFill = vertexFill;
		this.vertexSelectedFill = vertexSelectedFill;
		this.vertexFont = vertexFont;
		this.selectionBorder = selectionBorder;
		m_edgeColors = edgeColors.clone ();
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
