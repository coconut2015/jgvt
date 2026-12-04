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
package org.yuanheng.jgvt;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Properties;

/**
 * This class holds preferences that will need to be remembered.
 *
 * @author	Heng Yuan
 */
public class Preference
{
	public enum SaveType
	{
		UserHome,
		GitDir,
		Repo
	}

	private final static String KEY_EXPORT_DIRECTORY = "exportDirectory";
	private final static String KEY_ABBREV_LEN = "abbrevLength";
	private final static String KEY_BRANCH_SPACING = "branchSpacing";
	private final static String KEY_CHILD_SPACING = "childSpacing";
	private final static String KEY_START_X = "startX";
	private final static String KEY_START_Y = "startY";
	private final static String KEY_LEFT_ONLY = "leftOnly";
	private final static String KEY_AUTO_FETCH = "autoFetch";
	private final static String KEY_ORDERED_ROWS = "orderedRows";
	private final static String KEY_THEME = "theme";
	private final static String KEY_EXPORT_NODES = "exportNodes";

	private static boolean getBoolean (Properties properties, String key, boolean defaultValue)
	{
		Boolean b = defaultValue;
		try
		{
			String s = properties.getProperty (key);
			if (s != null)
			{
				b = Boolean.valueOf (s);
			}
		}
		catch (Exception ex)
		{
		}
		if (b == null)
		{
			b = defaultValue;
		}
		return b;
	}

	private static int getInt (Properties properties, String key, int min, int max, int defaultValue)
	{
		int value = Integer.MAX_VALUE;
		try
		{
			value = Integer.parseInt (properties.getProperty (key));
		}
		catch (Exception ex)
		{
		}
		if (value < min || value > max)
		{
			value = defaultValue;
		}
		return value;
	}

	private static double getDouble (Properties properties, String key, double min, double max, double defaultValue)
	{
		double value = Double.MAX_VALUE;
		try
		{
			value = Double.parseDouble (properties.getProperty (key));
		}
		catch (Exception ex)
		{
		}
		if (value < min || value > max)
		{
			value = defaultValue;
		}
		return value;
	}

	public static Preference getPreference (GitRepo gitRepo)
	{
		return new Preference (gitRepo);
	}

	private final GitRepo m_gitRepo;
	private Properties m_settings;
	private String m_exportDirectory;
	private int m_abbrevLength;
	private double m_branchSpacing = Defaults.BRANCH_SPACING;
	private double m_childSpacing = Defaults.CHILD_SPACING;
	private double m_startX = Defaults.START_X;
	private double m_startY = Defaults.START_Y;
	private boolean m_leftOnly = Defaults.LEFT_ONLY;
	private boolean m_autoFetch = Defaults.AUTO_FETCH;
	private boolean m_orderedRows = Defaults.ORDERED_ROWS;
	private String m_theme = Defaults.THEME;
	private int m_exportNodes = Defaults.EXPORT_NODES;

	private Preference (GitRepo gitRepo)
	{
		m_gitRepo = gitRepo;
		File gitRoot = null;
		File gitDir = null;

		if (gitRepo != null)
		{
			gitRoot = gitRepo.getRoot ();
			gitDir = gitRepo.getGitDir ();
		}

		Properties userProperties = new Properties ();
		Properties inGitProperties = userProperties;
		Properties gitDirProperties = inGitProperties;

		File userConfig = new File (new File (Utils.getUserDirectory ()), Defaults.FILE_PREFERENCE);
		if (userConfig.isFile ())
		{
			try (FileReader reader = new FileReader (userConfig))
			{
				userProperties.load (reader);
			}
			catch (Exception ex)
			{
			}
		}

		if (gitRoot != null && gitRoot.isDirectory ())
		{
			File inGitConfig = new File (gitRoot, Defaults.FILE_PREFERENCE);
			if (inGitConfig.isFile ())
			{
				try (FileReader reader = new FileReader (inGitConfig))
				{
					inGitProperties = new Properties (userProperties);
					inGitProperties.load (reader);
				}
				catch (Exception ex)
				{
				}
			}
		}

		File jgvtDir = new File (gitDir, Defaults.GIT_DIR_JGVT_DIR);
		File gitDirJgvtDirConfig = new File (jgvtDir, Defaults.FILE_PREFERENCE);
		if (gitDirJgvtDirConfig.isFile ())
		{
			try (FileReader reader = new FileReader (gitDirJgvtDirConfig))
			{
				gitDirProperties = new Properties (inGitProperties);
				inGitProperties.load (reader);
			}
			catch (Exception ex)
			{
			}
		}
		gitDirProperties = inGitProperties;
		m_settings = gitDirProperties;

		loadProperties ();
	}

	private void loadProperties ()
	{
		m_exportDirectory = m_settings.getProperty (KEY_EXPORT_DIRECTORY);
		if (m_exportDirectory == null || !(new File (m_exportDirectory)).isDirectory ())
		{
			m_exportDirectory = Utils.getUserDirectory ();
		}

		m_abbrevLength = getInt (m_settings, KEY_ABBREV_LEN, 1, 48, Defaults.DEFAULT_ABBREV_LEN);
		m_branchSpacing = getDouble (m_settings, KEY_BRANCH_SPACING,  Defaults.MIN_BRANCH_SPACING,  Defaults.MAX_BRANCH_SPACING, Defaults.BRANCH_SPACING);
		m_childSpacing = getDouble (m_settings, KEY_CHILD_SPACING, Defaults.MIN_CHILD_SPACING, Defaults.MAX_CHILD_SPACING, Defaults.CHILD_SPACING);
		m_startX = getDouble (m_settings, KEY_START_X, Defaults.MIN_START_X, Defaults.MAX_START_X, Defaults.START_X);
		m_startY = getDouble (m_settings, KEY_START_Y, Defaults.MIN_START_Y, Defaults.MAX_START_Y, Defaults.START_Y);
		m_leftOnly = getBoolean (m_settings, KEY_LEFT_ONLY, Defaults.LEFT_ONLY);
		m_autoFetch = getBoolean (m_settings, KEY_AUTO_FETCH, Defaults.AUTO_FETCH);
		m_orderedRows = getBoolean (m_settings, KEY_ORDERED_ROWS, Defaults.ORDERED_ROWS);
		m_theme = m_settings.getProperty (KEY_THEME, Defaults.THEME).trim ();
		m_exportNodes = getInt (m_settings, KEY_EXPORT_NODES, Defaults.MIN_EXPORT_NODES, Defaults.MAX_EXPORT_NODES, Defaults.EXPORT_NODES);
	}

	public boolean save (SaveType saveType)
	{
		File dir = null;
		switch (saveType)
		{
			case UserHome:
			{
				dir = new File (Utils.getUserDirectory ());
				if (!dir.isDirectory ())
				{
					return false;
				}
				break;
			}
			case GitDir:
			{
				File gitDir = m_gitRepo.getGitDir ();
				if (gitDir == null ||
					!gitDir.isDirectory ())
					return false;
				dir = new File (gitDir, Defaults.GIT_DIR_JGVT_DIR);
				if (!dir.isDirectory ())
				{
					try
					{
						if (!dir.mkdir ())
						{
							return false;
						}
					}
					catch (Exception ex)
					{
						return false;
					}
				}
				break;
			}
			case Repo:
			{
				File gitDir = m_gitRepo.getGitDir ();
				if (gitDir == null ||
					!gitDir.isDirectory ())
					return false;
				dir = gitDir;
			}
			default:
			{
				return false;
			}
		}
		return save (dir);
	}

	public boolean save (File dir)
	{
		storeProperties ();
		try
		{
			File file = new File (dir, Defaults.FILE_PREFERENCE);
			try (FileWriter writer = new FileWriter (file))
			{
				m_settings.store (writer, "jgvt configuration");
			}
			return true;
		}
		catch (IOException ex)
		{
			return false;
		}
	}

	private void storeProperties ()
	{
		m_settings.setProperty (KEY_EXPORT_DIRECTORY, m_exportDirectory);
		m_settings.setProperty (KEY_ABBREV_LEN, "" + m_abbrevLength);
		m_settings.setProperty (KEY_BRANCH_SPACING, "" + m_branchSpacing);
		m_settings.setProperty (KEY_CHILD_SPACING, "" + m_childSpacing);
		m_settings.setProperty (KEY_START_X, "" + m_startX);
		m_settings.setProperty (KEY_START_Y, "" + m_startY);
		m_settings.setProperty (KEY_LEFT_ONLY, "" + m_leftOnly);
		m_settings.setProperty (KEY_AUTO_FETCH, "" + m_autoFetch);
		m_settings.setProperty (KEY_ORDERED_ROWS, "" + m_orderedRows);
		m_settings.setProperty (KEY_THEME, m_theme);
		m_settings.setProperty (KEY_EXPORT_NODES, "" + m_exportNodes);
	}

	public String getExportDirectory ()
	{
		return m_exportDirectory;
	}

	public void setExportDirectory (String dir)
	{
		m_exportDirectory = dir;
	}

	public int getAbbrevLength ()
	{
		return m_abbrevLength;
	}

	public boolean setAbbrevLength (int abbrevLength)
	{
		boolean changed = (m_abbrevLength != abbrevLength);
		m_abbrevLength = abbrevLength;
		return changed;
	}

	public double getBranchSpacing ()
	{
		return m_branchSpacing;
	}

	public boolean setBranchSpacing (double branchSpacing)
	{
		boolean changed = (m_branchSpacing != branchSpacing);
		m_branchSpacing = branchSpacing;
		return changed;
	}

	public double getChildSpacing ()
	{
		return m_childSpacing;
	}

	public boolean setChildSpacing (double childSpacing)
	{
		boolean changed = (m_childSpacing != childSpacing);
		m_childSpacing = childSpacing;
		return changed;
	}

	public double getStartX ()
	{
		return m_startX;
	}

	public boolean setStartX (double startX)
	{
		boolean changed = (m_startX != startX);
		m_startX = startX;
		return changed;
	}

	public double getStartY ()
	{
		return m_startY;
	}

	public boolean setStartY (double startY)
	{
		boolean changed = (m_startY != startY);
		m_startY = startY;
		return changed;
	}

	public boolean getLeftOnly ()
	{
		return m_leftOnly;
	}

	public boolean setLeftOnly (boolean b)
	{
		boolean changed = (m_leftOnly != b);
		m_leftOnly = b;
		return changed;
	}

	/**
	 * @return	true to fetch from the remotes in the background when the
	 *			repository is opened or refreshed.
	 */
	public boolean getAutoFetch ()
	{
		return m_autoFetch;
	}

	public boolean setAutoFetch (boolean b)
	{
		boolean changed = (m_autoFetch != b);
		m_autoFetch = b;
		return changed;
	}

	/**
	 * @return	true to place each commit below all of its parents (every
	 *			arrow points downward).  false for compact rows.
	 */
	public boolean getOrderedRows ()
	{
		return m_orderedRows;
	}

	public boolean setOrderedRows (boolean b)
	{
		boolean changed = (m_orderedRows != b);
		m_orderedRows = b;
		return changed;
	}

	/**
	 * @return	the name of the look and feel theme.
	 */
	public String getTheme ()
	{
		return m_theme;
	}

	public boolean setTheme (String theme)
	{
		boolean changed = !m_theme.equals (theme);
		m_theme = theme;
		return changed;
	}

	/**
	 * @return	the most commits a graph export (SVG or DOT) may have.
	 */
	public int getExportNodes ()
	{
		return m_exportNodes;
	}

	public boolean setExportNodes (int exportNodes)
	{
		boolean changed = (m_exportNodes != exportNodes);
		m_exportNodes = exportNodes;
		return changed;
	}
}
