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

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.RoundRectangle2D;
import java.text.NumberFormat;

import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.plaf.LayerUI;

import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.gui.graph.GVTPalette;

/**
 * Covers the graph panel while a repository is being loaded: the panel is
 * dimmed, input is blocked, and the current loading task is shown with a
 * progress bar.
 * <p>
 * The progress is polled from {@link Controller.LoadProgress} by a timer,
 * so the loading thread never touches Swing.
 *
 * @author Heng Yuan
 */
class LoadingLayerUI extends LayerUI<JComponent> implements ActionListener
{
	private static final long serialVersionUID = -8436307180934226347L;

	private final static int REFRESH_INTERVAL = 100;
	private final static int BOX_WIDTH = 360;
	private final static int BOX_HEIGHT = 100;

	private final Timer m_timer = new Timer (REFRESH_INTERVAL, this);
	private JLayer<?> m_layer;
	private Controller.LoadProgress m_progress;
	private String m_title = "";
	/** true while a load is in progress. */
	private boolean m_active;
	/** true once the overlay is shown (after the delay). */
	private boolean m_shown;
	private long m_showAt;
	private int m_phase;

	@Override
	public void installUI (JComponent c)
	{
		super.installUI (c);
		m_layer = (JLayer<?>) c;
		m_layer.setLayerEventMask (AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK |
								   AWTEvent.MOUSE_WHEEL_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
	}

	@Override
	public void uninstallUI (JComponent c)
	{
		m_timer.stop ();
		m_layer.setLayerEventMask (0);
		m_layer = null;
		super.uninstallUI (c);
	}

	/**
	 * Starts showing the progress.
	 *
	 * @param	progress
	 *			the progress to show.
	 * @param	title
	 *			the title line.
	 * @param	delay
	 *			milliseconds before the overlay appears, so that quick loads
	 *			do not flicker.
	 */
	public void start (Controller.LoadProgress progress, String title, int delay)
	{
		m_progress = progress;
		m_title = title;
		m_active = true;
		m_showAt = System.currentTimeMillis () + delay;
		m_timer.start ();
		if (delay <= 0)
			actionPerformed (null);
	}

	/**
	 * Removes the overlay.
	 */
	public void stop ()
	{
		m_active = false;
		m_timer.stop ();
		if (m_shown)
		{
			m_shown = false;
			if (m_layer != null)
			{
				m_layer.setCursor (null);
				m_layer.getView ().setEnabled (true);
				m_layer.repaint ();
			}
		}
	}

	/**
	 * @return	true if the overlay is currently displayed.
	 */
	public boolean isShown ()
	{
		return m_shown;
	}

	@Override
	public void actionPerformed (ActionEvent e)
	{
		if (!m_active || m_layer == null)
			return;
		if (!m_shown)
		{
			if (System.currentTimeMillis () < m_showAt)
				return;
			m_shown = true;
			m_layer.setCursor (Cursor.getPredefinedCursor (Cursor.WAIT_CURSOR));
			m_layer.getView ().setEnabled (false);
		}
		++m_phase;
		m_layer.repaint ();
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Blocking input
	//
	//////////////////////////////////////////////////////////////////////

	private void block (InputEvent e)
	{
		if (m_shown)
			e.consume ();
	}

	@Override
	protected void processMouseEvent (MouseEvent e, JLayer<? extends JComponent> l)
	{
		block (e);
	}

	@Override
	protected void processMouseMotionEvent (MouseEvent e, JLayer<? extends JComponent> l)
	{
		block (e);
	}

	@Override
	protected void processMouseWheelEvent (MouseWheelEvent e, JLayer<? extends JComponent> l)
	{
		block (e);
	}

	@Override
	protected void processKeyEvent (KeyEvent e, JLayer<? extends JComponent> l)
	{
		block (e);
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Painting
	//
	//////////////////////////////////////////////////////////////////////

	/**
	 * @return	the text describing the current task.
	 */
	static String describe (Controller.LoadProgress.State state)
	{
		if (state == null)
			return "";
		if (state.total > 0)
		{
			int percent = (int)Math.min (100, 100L * state.done / state.total);
			return state.task + " (" + percent + "%)";
		}
		if (state.done > 0)
			return state.task + ": " + NumberFormat.getIntegerInstance ().format (state.done);
		return state.task;
	}

	@Override
	public void paint (Graphics g, JComponent c)
	{
		super.paint (g, c);
		if (!m_shown)
			return;

		Graphics2D g2 = (Graphics2D) g.create ();
		try
		{
			int w = c.getWidth ();
			int h = c.getHeight ();
			g2.setRenderingHint (RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint (RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			// dim the graph with its own background color
			Color background = GVTPalette.current ().background;
			g2.setColor (new Color (background.getRed (), background.getGreen (), background.getBlue (), 190));
			g2.fillRect (0, 0, w, h);

			int bx = (w - BOX_WIDTH) / 2;
			int by = (h - BOX_HEIGHT) / 2;
			RoundRectangle2D box = new RoundRectangle2D.Double (bx, by, BOX_WIDTH, BOX_HEIGHT, 12, 12);
			g2.setColor (uiColor ("Panel.background", Color.WHITE));
			g2.fill (box);
			g2.setColor (GVTPalette.current ().vertexFill);
			g2.draw (box);

			Font font = UIManager.getFont ("Label.font");
			if (font == null)
				font = new Font (Font.SANS_SERIF, Font.PLAIN, 12);
			Color fg = uiColor ("Label.foreground", new Color (0x333333));

			// title and task
			g2.setColor (fg);
			g2.setFont (font.deriveFont (Font.BOLD, font.getSize2D () + 1));
			drawCentered (g2, m_title, bx, by + 28);
			Controller.LoadProgress.State state = m_progress == null ? null : m_progress.getState ();
			g2.setFont (font);
			drawCentered (g2, describe (state), bx, by + 52);

			// progress bar
			int barX = bx + 24;
			int barY = by + 68;
			int barW = BOX_WIDTH - 48;
			int barH = 10;
			g2.setColor (uiColor ("ProgressBar.background", new Color (0xe8eef5)));
			g2.fillRoundRect (barX, barY, barW, barH, barH, barH);
			g2.setColor (uiColor ("ProgressBar.foreground", new Color (0x4a90d9)));
			if (state != null && state.total > 0)
			{
				int fill = (int)((long)barW * Math.min (state.done, state.total) / state.total);
				g2.fillRoundRect (barX, barY, Math.max (barH, fill), barH, barH, barH);
			}
			else
			{
				// indeterminate: a block sweeping back and forth
				int block = barW / 4;
				int range = barW - block;
				int period = 30;
				int t = m_phase % (2 * period);
				int pos = (t < period ? t : 2 * period - t) * range / period;
				g2.fillRoundRect (barX + pos, barY, block, barH, barH, barH);
			}
		}
		finally
		{
			g2.dispose ();
		}
	}

	private static Color uiColor (String key, Color fallback)
	{
		Color color = UIManager.getColor (key);
		return color == null ? fallback : color;
	}

	private static void drawCentered (Graphics2D g2, String text, int boxX, int baseline)
	{
		FontMetrics fm = g2.getFontMetrics ();
		int width = fm.stringWidth (text);
		g2.drawString (text, boxX + (BOX_WIDTH - width) / 2, baseline);
	}
}
