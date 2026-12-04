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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * The text shown to the user, in the language chosen in the preferences.  The
 * English text is the base: a key that has no translation shows the English
 * text.
 * <p>
 * The text is in the files messages.properties (English) and
 * messages_zh_CN.properties (Simplified Chinese), both in UTF-8.  Text with
 * arguments uses {@link MessageFormat} syntax, such as "{0}".
 *
 * @author	Heng Yuan
 */
public final class Messages
{
	/** the key of the language in jgvt-ui.properties. */
	public final static String SETTING_KEY = "language";
	/** the language that follows the system language. */
	public final static String SYSTEM = "";
	/** the language code of Simplified Chinese, as saved in the settings. */
	public final static String ZH_CN = "zh_CN";
	public final static String EN = "en";

	private final static String DIR = "/org/yuanheng/jgvt/";
	private final static String ENGLISH_FILE = DIR + "messages.properties";
	private final static String CHINESE_FILE = DIR + "messages_zh_CN.properties";

	private static Map<String, String> s_english = load (ENGLISH_FILE);
	/** the translation in use, or an empty map for English. */
	private static Map<String, String> s_translation = new HashMap<String, String> ();
	private static String s_language = EN;

	private Messages ()
	{
	}

	private static Map<String, String> load (String name)
	{
		Map<String, String> map = new HashMap<String, String> ();
		try (InputStream in = Messages.class.getResourceAsStream (name))
		{
			if (in == null)
				return map;
			Properties properties = new Properties ();
			try (Reader reader = new InputStreamReader (in, StandardCharsets.UTF_8))
			{
				properties.load (reader);
			}
			for (String key : properties.stringPropertyNames ())
			{
				map.put (key, properties.getProperty (key));
			}
		}
		catch (IOException ex)
		{
			Debug.printStackTrace (ex);
		}
		return map;
	}

	/**
	 * Chooses the language of the text.  Call it before the windows are created.
	 *
	 * @param	language
	 *			{@link #SYSTEM} to follow the system language, {@link #EN}, or
	 *			{@link #ZH_CN}.
	 */
	public static synchronized void setLanguage (String language)
	{
		String choice = language == null ? SYSTEM : language.trim ();
		if (choice.length () == 0)
		{
			// Simplified Chinese for any Chinese system language; English otherwise
			choice = Locale.getDefault ().getLanguage ().equals ("zh") ? ZH_CN : EN;
		}
		s_language = choice;
		s_translation = ZH_CN.equals (choice) ? load (CHINESE_FILE) : new HashMap<String, String> ();
	}

	/**
	 * @return	the language in use: {@link #EN} or {@link #ZH_CN}.
	 */
	public static synchronized String getLanguage ()
	{
		return s_language;
	}

	/**
	 * @return	the text for a key, with the arguments put in its placeholders.
	 */
	public static synchronized String get (String key, Object... args)
	{
		String text = s_translation.get (key);
		if (text == null)
			text = s_english.get (key);
		if (text == null)
			return key;
		if (args.length == 0)
			return text;
		return new MessageFormat (text, Locale.getDefault ()).format (args);
	}
}
