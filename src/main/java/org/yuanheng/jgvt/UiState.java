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
package org.yuanheng.jgvt;

import java.awt.Color;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Properties;

/**
 * The toggles of the windows and the search options, such as the line numbers
 * and the fields searched.  They are kept in their own file in the user's
 * directory, not in the repository settings, so they are the same for every
 * repository.  Each change is written at once.
 *
 * @author	Heng Yuan
 */
public final class UiState
{
	private final static String FILE_NAME = "jgvt-ui.properties";

	private UiState ()
	{
	}

	private static File getFile ()
	{
		return new File (Utils.getUserDirectory (), FILE_NAME);
	}

	/**
	 * @return	the saved value of a toggle, or the default if it is not saved.
	 */
	public static synchronized boolean getBoolean (String key, boolean defaultValue)
	{
		String value = load ().getProperty (key);
		return value == null ? defaultValue : Boolean.parseBoolean (value.trim ());
	}

	/**
	 * @return	the saved color, given as "#rrggbb" or "rrggbb", or the default if
	 *			it is not saved or not valid.
	 */
	public static synchronized Color getColor (String key, Color defaultValue)
	{
		String value = load ().getProperty (key);
		if (value == null)
			return defaultValue;
		String hex = value.trim ();
		if (hex.startsWith ("#"))
			hex = hex.substring (1);
		try
		{
			return new Color (Integer.parseInt (hex, 16));
		}
		catch (NumberFormatException ex)
		{
			return defaultValue;
		}
	}

	/**
	 * @return	the saved text, or the default if it is not saved.  Line breaks
	 *			in the text are kept.
	 */
	public static synchronized String getString (String key, String defaultValue)
	{
		String value = load ().getProperty (key);
		return value == null ? defaultValue : value;
	}

	/**
	 * Saves a text.  A null value removes the key.
	 */
	public static synchronized void setString (String key, String value)
	{
		store (key, value);
	}

	/**
	 * Saves the value of a toggle.  The file is read again first, so that the
	 * other toggles are kept.
	 */
	public static synchronized void setBoolean (String key, boolean value)
	{
		store (key, String.valueOf (value));
	}

	/**
	 * Saves a color as "#rrggbb".
	 */
	public static synchronized void setColor (String key, Color color)
	{
		store (key, String.format ("#%06x", color.getRGB () & 0xffffff));
	}

	/**
	 * Removes a saved value, so that the default is used again.
	 */
	public static synchronized void removeKey (String key)
	{
		store (key, null);
	}

	/**
	 * @param	value
	 *			the value to save, or null to remove the key.
	 */
	private static void store (String key, String value)
	{
		Properties properties = load ();
		if (value == null)
			properties.remove (key);
		else
			properties.setProperty (key, value);
		File file = getFile ();
		try (FileWriter writer = new FileWriter (file))
		{
			properties.store (writer, "jgvt interface settings");
		}
		catch (IOException ex)
		{
			Debug.printStackTrace (ex);
		}
	}

	private static Properties load ()
	{
		Properties properties = new Properties ();
		File file = getFile ();
		if (file.isFile ())
		{
			try (FileReader reader = new FileReader (file))
			{
				properties.load (reader);
			}
			catch (IOException ex)
			{
				// a broken file is replaced by the next save
			}
		}
		return properties;
	}
}
