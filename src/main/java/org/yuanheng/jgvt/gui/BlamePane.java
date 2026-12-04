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
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Collections;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.Blame;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTPalette;

/**
 * Shows a file with its blame.  The first line of each run of lines from one
 * commit shows the commit as a hash, drawn like the commits in the graph, and
 * an arrow that opens the file at that commit.  Clicking a line highlights
 * every line of its commit.
 *
 * @author	Heng Yuan
 */
class BlamePane extends JComponent
{
	private static final long serialVersionUID = -4208742210776354819L;

	private static final int MARGIN = 2;
	private static final int PAD_X = 4;
	private static final int GAP = 6;
	private static final int ARROW_W = 12;
	private static final int TEXT_PAD = 8;
	private static final Font TEXT_FONT = new Font (Font.MONOSPACED, Font.PLAIN, 12);

	private static final int AREA_NONE = 0;
	private static final int AREA_HASH = 1;
	private static final int AREA_ARROW = 2;
	private static final int AREA_TEXT = 3;

	/** receives the clicks on the hash, the arrow and the lines. */
	interface Listener
	{
		/** the hash was clicked: the graph centers the commit. */
		void hashClicked (RevCommit commit);

		/** a line was double clicked: the graph selects the commit. */
		void lineDoubleClicked (RevCommit commit);

		/**
		 * The arrow was clicked.
		 *
		 * @param	line
		 * 			the line, whose commit is the one to open.
		 * @param	row
		 * 			the row of the arrow, in this view.
		 */
		void arrowClicked (Blame.Line line, int row);
	}

	private final Listener m_listener;
	private List<Blame.Line> m_lines = Collections.emptyList ();
	private ObjectId m_selectedCommit;
	private int m_rowHeight;
	private int m_ascent;
	/** the width of the widest hash. */
	private int m_hashWidth;
	private int m_textX;
	private int m_arrowX;
	private int m_maxTextWidth;
	private boolean m_showLineNumbers;
	/** the left edge of the line numbers, and the width of the widest one. */
	private int m_numberX;
	private int m_numberWidth;

	BlamePane (Listener listener)
	{
		m_listener = listener;
		setFont (TEXT_FONT);
		ToolTipManager.sharedInstance ().registerComponent (this);
		addMouseListener (new MouseAdapter ()
		{
			@Override
			public void mouseClicked (MouseEvent e)
			{
				handleClick (e);
			}
		});
		addMouseMotionListener (new MouseMotionAdapter ()
		{
			@Override
			public void mouseMoved (MouseEvent e)
			{
				int row = rowAt (e.getY ());
				boolean hand = false;
				if (row >= 0)
				{
					Blame.Line line = m_lines.get (row);
					int area = hitArea (e.getX (), line);
					hand = line.isFirstOfRun () && (area == AREA_HASH || area == AREA_ARROW);
				}
				setCursor (Cursor.getPredefinedCursor (hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
			}
		});
	}

	/**
	 * Shows the lines of a blame.  An empty list shows nothing.
	 */
	void setLines (List<Blame.Line> lines)
	{
		m_lines = lines;
		m_selectedCommit = null;
		computeMetrics ();
		revalidate ();
		repaint ();
	}

	/**
	 * Highlights the lines of a commit.
	 *
	 * @param	commit
	 * 			the commit, or null for none.
	 */
	void setSelectedCommit (ObjectId commit)
	{
		m_selectedCommit = commit;
		repaint ();
	}

	/**
	 * Scrolls the view so that the row is in the middle of the viewport.
	 */
	void scrollToRow (int row)
	{
		if (m_rowHeight <= 0)
			return;
		int y = row * m_rowHeight;
		Rectangle rect = new Rectangle (0, y, 1, m_rowHeight);
		Container parent = getParent ();
		if (parent instanceof JViewport)
		{
			int height = ((JViewport) parent).getExtentSize ().height;
			rect = new Rectangle (0, y + m_rowHeight / 2 - height / 2, 1, height);
		}
		scrollRectToVisible (rect);
	}

	/**
	 * Shows or hides the line numbers, between the arrow and the text.
	 *
	 * @param	show
	 * 			true to show the line numbers.
	 */
	void setShowLineNumbers (boolean show)
	{
		m_showLineNumbers = show;
		computeMetrics ();
		revalidate ();
		repaint ();
	}

	private void computeMetrics ()
	{
		FontMetrics textMetrics = getFontMetrics (TEXT_FONT);
		FontMetrics hashMetrics = getFontMetrics (GVTGraph.VERTEX_FONT);
		m_rowHeight = textMetrics.getHeight () + 2;
		m_ascent = textMetrics.getAscent ();
		m_hashWidth = 0;
		m_maxTextWidth = 0;
		for (Blame.Line line : m_lines)
		{
			if (line.isFirstOfRun ())
			{
				m_hashWidth = Math.max (m_hashWidth, hashMetrics.stringWidth (hash (line)));
			}
			m_maxTextWidth = Math.max (m_maxTextWidth, textMetrics.stringWidth (line.getText ()));
		}
		// the arrow sits at the same x for every run, right of the widest hash
		m_arrowX = MARGIN + m_hashWidth + 2 * PAD_X + GAP;
		m_numberX = m_arrowX + ARROW_W + GAP;
		// the numbers are as wide as the largest line number
		m_numberWidth = m_showLineNumbers ? textMetrics.stringWidth (String.valueOf (m_lines.size ())) : 0;
		m_textX = m_arrowX + ARROW_W + 2 * GAP + (m_showLineNumbers ? m_numberWidth + 2 * GAP : 0);
	}

	private static String hash (Blame.Line line)
	{
		return CommitUtils.getName (line.getCommit ().getId ());
	}

	@Override
	public Dimension getPreferredSize ()
	{
		return new Dimension (m_textX + m_maxTextWidth + TEXT_PAD * 2, m_lines.size () * m_rowHeight);
	}

	@Override
	public String getToolTipText (MouseEvent e)
	{
		int row = rowAt (e.getY ());
		if (row < 0)
			return null;
		Blame.Line line = m_lines.get (row);
		if (line.isFirstOfRun () && hitArea (e.getX (), line) == AREA_HASH)
		{
			return CommitUtils.getToolTipString (line.getCommit (), CommitUtils.TOOLTIP_ALL);
		}
		return null;
	}

	private int rowAt (int y)
	{
		if (y < 0 || m_rowHeight <= 0)
			return -1;
		int row = y / m_rowHeight;
		return row < m_lines.size () ? row : -1;
	}

	/**
	 * @return	the part of a row under x: the hash, the arrow or the text.
	 */
	private int hitArea (int x, Blame.Line line)
	{
		if (line.isFirstOfRun ())
		{
			int hashRight = MARGIN + m_hashWidth + 2 * PAD_X;
			if (x >= MARGIN && x < hashRight)
				return AREA_HASH;
			if (x >= m_arrowX - GAP / 2 && x < m_arrowX + ARROW_W + GAP / 2)
				return AREA_ARROW;
		}
		return x < m_arrowX - GAP / 2 ? AREA_NONE : AREA_TEXT;
	}

	private void handleClick (MouseEvent e)
	{
		int row = rowAt (e.getY ());
		if (row < 0)
			return;
		Blame.Line line = m_lines.get (row);
		int area = hitArea (e.getX (), line);
		if (area == AREA_HASH)
		{
			if (e.getClickCount () == 1)
				m_listener.hashClicked (line.getCommit ());
		}
		else if (area == AREA_ARROW)
		{
			if (e.getClickCount () == 1)
				m_listener.arrowClicked (line, row);
		}
		else
		{
			setSelectedCommit (line.getCommit ().getId ());
			if (e.getClickCount () == 2)
				m_listener.lineDoubleClicked (line.getCommit ());
		}
	}

	@Override
	protected void paintComponent (Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create ();
		try
		{
			g.setRenderingHint (RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			Rectangle clip = g.getClipBounds ();
			if (clip == null)
				clip = new Rectangle (0, 0, getWidth (), getHeight ());
			g.setColor (getBackground ());
			g.fill (clip);
			// nothing to draw before the lines are set (the row height is still zero then)
			if (m_lines.isEmpty () || m_rowHeight <= 0)
				return;

			Color text = UIManager.getColor ("TextArea.foreground");
			if (text == null)
				text = Color.BLACK;
			GVTPalette palette = GVTPalette.current ();
			FontMetrics hashMetrics = g.getFontMetrics (GVTGraph.VERTEX_FONT);

			int first = Math.max (0, clip.y / m_rowHeight);
			int last = Math.min (m_lines.size () - 1, (clip.y + clip.height) / m_rowHeight);
			for (int row = first; row <= last; ++row)
			{
				Blame.Line line = m_lines.get (row);
				int y = row * m_rowHeight;
				if (m_selectedCommit != null && m_selectedCommit.equals (line.getCommit ().getId ()))
				{
					g.setColor (Theme.getAddedBackground ());
					g.fillRect (0, y, getWidth (), m_rowHeight);
				}
				if (line.isFirstOfRun ())
				{
					String hash = hash (line);
					// every pill has the width of the widest hash, and the hash is centred in it
					int pillWidth = m_hashWidth + 2 * PAD_X;
					int pillHeight = m_rowHeight - 2;
					// the same shape as a commit in the graph
					g.setColor (palette.vertexFill);
					g.fill (new RoundRectangle2D.Double (MARGIN, y + 1, pillWidth, pillHeight, pillHeight, pillHeight));
					g.setFont (GVTGraph.VERTEX_FONT);
					g.setColor (palette.vertexFont);
					int textX = MARGIN + (pillWidth - hashMetrics.stringWidth (hash)) / 2;
					float centerY = y + 1 + pillHeight / 2f;
					float baseline = centerY + (hashMetrics.getAscent () - hashMetrics.getDescent ()) / 2f;
					g.drawString (hash, textX, baseline);

					g.setColor (text);
					float cy = y + m_rowHeight / 2f;
					float x0 = m_arrowX;
					float x1 = m_arrowX + ARROW_W;
					g.draw (new Line2D.Float (x0, cy, x1, cy));
					g.draw (new Line2D.Float (x1 - 4, cy - 4, x1, cy));
					g.draw (new Line2D.Float (x1 - 4, cy + 4, x1, cy));
				}
				g.setFont (TEXT_FONT);
				g.setColor (text);
				if (m_showLineNumbers)
				{
					// right aligned, so that the numbers line up
					String number = String.valueOf (row + 1);
					g.drawString (number, m_numberX + m_numberWidth - g.getFontMetrics (TEXT_FONT).stringWidth (number), y + m_ascent + 1);
				}
				g.drawString (line.getText (), m_textX, y + m_ascent + 1);
			}

			// separates the gutter from the text
			g.setColor (text);
			int sx = m_textX - GAP;
			g.drawLine (sx, clip.y, sx, clip.y + clip.height);
		}
		finally
		{
			g.dispose ();
		}
	}
}
