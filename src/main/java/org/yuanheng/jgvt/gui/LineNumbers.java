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

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;

import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;

/**
 * The line numbers of a text component.  It is meant as the row header of the
 * scroll pane of the text, so that it scrolls with the text.
 *
 * @author	Heng Yuan
 */
class LineNumbers extends JComponent
{
	private static final long serialVersionUID = 3180462735129048711L;

	private static final int PAD = 6;

	private final JTextComponent m_text;

	LineNumbers (JTextComponent text)
	{
		m_text = text;
		setOpaque (true);
	}

	/**
	 * @return	the width of the widest line number, and no preferred height.
	 */
	@Override
	public Dimension getPreferredSize ()
	{
		FontMetrics fm = getFontMetrics (m_text.getFont ());
		int lines = m_text.getDocument ().getDefaultRootElement ().getElementCount ();
		int digits = String.valueOf (Math.max (1, lines)).length ();
		return new Dimension (2 * PAD + digits * fm.charWidth ('0'), 0);
	}

	@Override
	protected void paintComponent (Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create ();
		try
		{
			g.setColor (m_text.getBackground ());
			g.fillRect (0, 0, getWidth (), getHeight ());

			g.setFont (m_text.getFont ());
			FontMetrics fm = g.getFontMetrics ();
			Color color = UIManager.getColor ("Label.disabledForeground");
			g.setColor (color != null ? color : Color.GRAY);

			Rectangle clip = g.getClipBounds ();
			Element root = m_text.getDocument ().getDefaultRootElement ();
			int count = root.getElementCount ();
			// the first line that is visible
			int offset = Math.max (0, m_text.viewToModel (new Point (0, clip.y)));
			int first = Math.min (count - 1, root.getElementIndex (offset));
			for (int i = first; i < count; ++i)
			{
				Shape shape = m_text.getUI ().modelToView (m_text, root.getElement (i).getStartOffset ());
				if (shape == null)
					break;
				Rectangle2D r = shape.getBounds2D ();
				if (r.getY () > clip.y + clip.height)
					break;
				String number = String.valueOf (i + 1);
				int x = getWidth () - PAD - fm.stringWidth (number);
				g.drawString (number, x, (int) r.getY () + fm.getAscent ());
			}
		}
		catch (BadLocationException ex)
		{
			// the text changed while painting: the next paint shows the lines
		}
		finally
		{
			g.dispose ();
		}
	}
}
