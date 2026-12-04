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
import java.awt.Window;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.yuanheng.jgvt.Debug;
import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.SyntaxHighlighter;

import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;

/**
 * The look and feel themes (FlatLaf), and the colors of jgvt's own
 * components that depend on whether the theme is light or dark.
 *
 * @author Heng Yuan
 */
public final class Theme
{
	public enum Choice
	{
		LIGHT ("Light", false),
		DARK ("Dark", true),
		INTELLIJ ("IntelliJ", false),
		DARCULA ("Darcula", true),
		MAC_LIGHT ("macOS Light", false),
		MAC_DARK ("macOS Dark", true);

		private final String m_name;
		private final boolean m_dark;

		Choice (String name, boolean dark)
		{
			m_name = name;
			m_dark = dark;
		}

		/**
		 * @return	the name shown to the user and saved in the preferences.
		 */
		public String getName ()
		{
			return m_name;
		}

		public boolean isDark ()
		{
			return m_dark;
		}

		LookAndFeel createLookAndFeel ()
		{
			switch (this)
			{
				case DARK:
					return new FlatDarkLaf ();
				case INTELLIJ:
					return new FlatIntelliJLaf ();
				case DARCULA:
					return new FlatDarculaLaf ();
				case MAC_LIGHT:
					return new FlatMacLightLaf ();
				case MAC_DARK:
					return new FlatMacDarkLaf ();
				default:
					return new FlatLightLaf ();
			}
		}

		/**
		 * @param	name
		 *			a theme name.
		 * @return	the theme with the name, or LIGHT if there is none.
		 */
		public static Choice find (String name)
		{
			for (Choice choice : values ())
			{
				if (choice.m_name.equalsIgnoreCase (name))
					return choice;
			}
			return LIGHT;
		}

		@Override
		public String toString ()
		{
			return m_name;
		}
	}

	private static volatile Choice s_current = Choice.LIGHT;

	private Theme ()
	{
	}

	/**
	 * Sets the look and feel.  Use this before creating the GUI.
	 *
	 * @param	name
	 *			the theme name.
	 */
	public static void apply (String name)
	{
		Choice choice = Choice.find (name);
		try
		{
			UIManager.setLookAndFeel (choice.createLookAndFeel ());
			s_current = choice;
		}
		catch (UnsupportedLookAndFeelException ex)
		{
			Debug.printStackTrace (ex);
		}
	}

	/**
	 * Switches the theme of a running application: all windows are updated.
	 *
	 * @param	name
	 *			the theme name.
	 */
	public static void change (String name)
	{
		apply (name);
		refresh ();
	}

	/**
	 * Updates all windows, so that the components pick up the colors that are
	 * read in updateUI (), and repaints them, so that the graph and the other
	 * painted colors are updated.
	 */
	public static void refresh ()
	{
		FlatLaf.updateUI ();
		for (Window window : Window.getWindows ())
		{
			window.repaint ();
		}
	}

	public static Choice getCurrent ()
	{
		return s_current;
	}

	/**
	 * @return	true if the current theme is dark.
	 */
	public static boolean isDark ()
	{
		return s_current.isDark ();
	}

	//////////////////////////////////////////////////////////////////////
	//
	// Colors of jgvt's own components
	//
	//////////////////////////////////////////////////////////////////////

	/** Background of the lines added count. */
	public static Color getAddedBackground ()
	{
		return isDark () ? new Color (0x2b4433) : Defaults.BG_COLOR_LINE_ADDED;
	}

	/** Background of the lines deleted count. */
	public static Color getDeletedBackground ()
	{
		return isDark () ? new Color (0x4d2f33) : Defaults.BG_COLOR_LINE_DELETED;
	}

	/** Text of an added file. */
	public static Color getAddedForeground ()
	{
		return isDark () ? new Color (0x62c370) : Defaults.COLOR_ADDED;
	}

	/** Text of a renamed file. */
	public static Color getRenamedForeground ()
	{
		return isDark () ? new Color (0x5fd36b) : Defaults.COLOR_RENAMED;
	}

	/** Text of a deleted file. */
	public static Color getDeletedForeground ()
	{
		return isDark () ? new Color (0xff6b6b) : Defaults.COLOR_DELETED;
	}

	/**
	 * @return	the text color of a syntax token, or null for the default text color.
	 */
	public static Color getSyntaxColor (SyntaxHighlighter.TokenType type)
	{
		boolean dark = isDark ();
		switch (type)
		{
			case KEYWORD:
				return dark ? new Color (0xcc7832) : new Color (0x0033b3);
			case STRING:
				return dark ? new Color (0x6a8759) : new Color (0x067d17);
			case COMMENT:
				return new Color (0x808080);
			case NUMBER:
				return dark ? new Color (0x6897bb) : new Color (0x1750eb);
			default:
				return null;
		}
	}

	/** Text of an error message. */
	public static Color getErrorForeground ()
	{
		return isDark () ? new Color (0xff6b68) : Color.RED.darker ();
	}
}
