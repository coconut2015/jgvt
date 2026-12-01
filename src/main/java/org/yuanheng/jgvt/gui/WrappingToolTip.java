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

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.Toolkit;

import javax.swing.JComponent;
import javax.swing.JToolTip;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/**
 * A tool tip that wraps long HTML text instead of growing arbitrarily wide.
 * <p>
 * The width is capped at a fraction of the width of the screen that the
 * component is on.  Tool tips narrower than the cap keep their natural size.
 * Plain (non-HTML) text is not wrapped.
 *
 * @author Heng Yuan
 */
public class WrappingToolTip extends JToolTip
{
	private static final long serialVersionUID = -2702924442467950305L;

	/** The maximum width as a fraction of the screen width. */
	public final static double DEFAULT_SCREEN_FRACTION = 0.5;
	/** The cap is never made narrower than this. */
	private final static int MIN_MAX_WIDTH = 300;

	private final double m_screenFraction;

	public WrappingToolTip (JComponent component)
	{
		this (component, DEFAULT_SCREEN_FRACTION);
	}

	public WrappingToolTip (JComponent component, double screenFraction)
	{
		m_screenFraction = screenFraction;
		setComponent (component);
	}

	/**
	 * @return	the maximum width of the tool tip in pixels.
	 */
	public int getMaxWidth ()
	{
		JComponent comp = getComponent ();
		GraphicsConfiguration gc = comp != null ? comp.getGraphicsConfiguration () : getGraphicsConfiguration ();
		Rectangle screen = gc != null ? gc.getBounds () : new Rectangle (Toolkit.getDefaultToolkit ().getScreenSize ());
		return Math.max (MIN_MAX_WIDTH, (int)(screen.width * m_screenFraction));
	}

	@Override
	public Dimension getPreferredSize ()
	{
		Dimension size = super.getPreferredSize ();
		View view = (View) getClientProperty (BasicHTML.propertyKey);
		if (view == null || isPreferredSizeSet ())
			return size;

		int maxWidth = getMaxWidth ();
		if (size.width <= maxWidth)
			return size;

		// The space the look and feel adds around the text (insets, padding).
		float textWidth = view.getPreferredSpan (View.X_AXIS);
		float textHeight = view.getPreferredSpan (View.Y_AXIS);
		int extraWidth = size.width - (int)textWidth;
		int extraHeight = size.height - (int)textHeight;

		// Lay out the HTML at the capped width to find the wrapped height.
		int wrapWidth = Math.max (1, maxWidth - extraWidth);
		view.setSize (wrapWidth, 0);
		int wrappedHeight = (int)Math.ceil (view.getPreferredSpan (View.Y_AXIS));

		return new Dimension (maxWidth, wrappedHeight + extraHeight);
	}
}
