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
package org.yuanheng.jgvt.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.util.HashMap;
import java.util.Map;

import javax.swing.*;

import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Defaults;
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.Messages;
import org.yuanheng.jgvt.Preference;
import org.yuanheng.jgvt.UiState;
import org.yuanheng.jgvt.gui.graph.GVTPalette;

import com.jgoodies.forms.builder.ButtonBarBuilder;
import com.jgoodies.forms.builder.FormBuilder;
import com.jgoodies.forms.factories.Paddings;

/**
 * @author	Heng Yuan
 */
class PreferenceDialog extends JDialog
{
	private static final long serialVersionUID = -8240860562153506462L;

	public static String[] SAVE_STRINGS = { Messages.get ("save.userHome"), "GIT_DIR", "Repo" };

	/** the languages that can be chosen: the codes are saved, the labels are shown. */
	private static final String[] LANGUAGE_CODES = { Messages.SYSTEM, Messages.EN, Messages.ZH_CN };
	private static final String[] LANGUAGE_LABELS = { Messages.get ("language.system"), Messages.get ("language.en"), Messages.get ("language.zh") };

	/** the palettes that can be edited: "light" and "dark". */
	private static final String[] PALETTE_THEMES = { "light", "dark" };
	/** the labels of the colors named in GVTPalette.NAMES. */
	private static final String[] COLOR_LABELS = { Messages.get ("color.commitFill"), Messages.get ("color.hashText"), Messages.get ("color.firstChange"), Messages.get ("color.noChange") };

	private final Controller m_controller;
	private JSpinner m_abbrevLenInput;
	private JSpinner m_branchSpacingInput;
	private JSpinner m_childSpacingInput;
	private JSpinner m_startXInput;
	private JSpinner m_startYInput;
	private JCheckBox m_leftOnlyInput;
	private JCheckBox m_autoFetchInput;
	private JCheckBox m_orderedRowsInput;
	private JSpinner m_exportNodesInput;
	private JComboBox<Theme.Choice> m_themeInput;
	private boolean m_themeChanged;
	private JComboBox<String> m_paletteInput;
	/** the colors being edited, keyed by GVTPalette.key. */
	private final Map<String, Color> m_colors = new HashMap<String, Color> ();
	/** the colors in use when the dialog was opened, keyed by GVTPalette.key. */
	private final Map<String, Color> m_savedColors = new HashMap<String, Color> ();
	private final JButton[] m_colorButtons = new JButton[GVTPalette.NAMES.length];
	private JComboBox<String> m_saveToInput;
	private JComboBox<String> m_languageInput;
	/** the language saved when the dialog was opened: a code of LANGUAGE_CODES. */
	private String m_savedLanguage = Messages.SYSTEM;

	private Action m_restoreDefaultsAction = new AbstractAction (Messages.get ("action.restoreDefaults"))
	{
		private static final long serialVersionUID = 6953681480309633648L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_abbrevLenInput.setValue (Defaults.DEFAULT_ABBREV_LEN);
			m_branchSpacingInput.setValue (Defaults.BRANCH_SPACING);
			m_childSpacingInput.setValue (Defaults.CHILD_SPACING);
			m_startXInput.setValue (Defaults.START_X);
			m_startYInput.setValue (Defaults.START_Y);
			m_leftOnlyInput.setSelected (Defaults.LEFT_ONLY);
			m_autoFetchInput.setSelected (Defaults.AUTO_FETCH);
			m_orderedRowsInput.setSelected (Defaults.ORDERED_ROWS);
			m_exportNodesInput.setValue (Defaults.EXPORT_NODES);
			m_themeInput.setSelectedItem (Theme.Choice.find (Defaults.THEME));
			for (String theme : PALETTE_THEMES)
			{
				GVTPalette palette = GVTPalette.get (theme);
				for (String name : GVTPalette.NAMES)
				{
					m_colors.put (GVTPalette.key (theme, name), palette.getDefault (name));
				}
			}
			showColors ();
		}
	};

	private Action m_saveAction = new AbstractAction (Messages.get ("action.saveClose"))
	{
		private static final long serialVersionUID = 650651225477308042L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			boolean changed = storePreference ();
			boolean colorsChanged = storeColors ();
			dispose ();
			if (colorsChanged)
			{
				// the palettes are read again before anything is repainted
				GVTPalette.reloadAll ();
			}
			if (m_themeChanged)
			{
				final String theme = Main.pref.getTheme ();
				SwingUtilities.invokeLater (() -> { Theme.change (theme); });
			}
			else if (colorsChanged)
			{
				SwingUtilities.invokeLater (() -> { Theme.refresh (); });
			}
			if (changed)
			{
				SwingUtilities.invokeLater (() -> { m_controller.refresh (); });
			}
		}
	};

	private Action m_cancelAction = new AbstractAction (Messages.get ("action.cancel"))
	{
		private static final long serialVersionUID = -1975408902527005349L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			dispose ();
		}
	};

	public PreferenceDialog (Controller controller, JFrame parent)
	{
		super (parent);
		setTitle (Messages.get ("title.preferences"));
		setModal (true);

		m_controller = controller;

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		FormBuilder builder = FormBuilder.create ()
				.columns("right:pref, 4dlu, default, 4dlu, right:pref, 4dlu, default")
				.rows(rows (29));

		{
			builder.add (Messages.get ("pref.abbrevLength")).xy (1, 1);
			SpinnerNumberModel model = new SpinnerNumberModel (1, 1, 48, 1);
			m_abbrevLenInput = new JSpinner (model);
			builder.add (m_abbrevLenInput).xy (3, 1);
		}

		{
			builder.add (Messages.get ("pref.branchSpacing")).xy (1, 3);
			SpinnerNumberModel model = new SpinnerNumberModel (Defaults.MIN_BRANCH_SPACING, Defaults.MIN_BRANCH_SPACING, Defaults.MAX_BRANCH_SPACING, 10);
			m_branchSpacingInput = new JSpinner (model);
			builder.add (m_branchSpacingInput).xy (3, 3);
		}

		{
			builder.add (Messages.get ("pref.childSpacing")).xy (5, 3);
			SpinnerNumberModel model = new SpinnerNumberModel (Defaults.MIN_CHILD_SPACING, Defaults.MIN_CHILD_SPACING, Defaults.MAX_CHILD_SPACING, 10);
			m_childSpacingInput = new JSpinner (model);
			builder.add (m_childSpacingInput).xy (7, 3);
		}

		{
			builder.add (Messages.get ("pref.startX")).xy (1, 5);
			SpinnerNumberModel model = new SpinnerNumberModel (Defaults.MIN_START_X, Defaults.MIN_START_X, Defaults.MAX_START_X, 10);
			m_startXInput = new JSpinner (model);
			builder.add (m_startXInput).xy (3, 5);
		}

		{
			builder.add (Messages.get ("pref.startY")).xy (5, 5);
			SpinnerNumberModel model = new SpinnerNumberModel (Defaults.MIN_START_Y, Defaults.MIN_START_Y, Defaults.MAX_START_Y, 10);
			m_startYInput = new JSpinner (model);
			builder.add (m_startYInput).xy (7, 5);
		}

		{
			builder.add (Messages.get ("pref.trustParent0")).xy (1, 7);
			m_leftOnlyInput = new JCheckBox ((Icon)null, Defaults.LEFT_ONLY);
			builder.add (m_leftOnlyInput).xy (3, 7);
		}

		{
			builder.add (Messages.get ("pref.fetchAuto")).xy (1, 9);
			m_autoFetchInput = new JCheckBox ((Icon)null, Defaults.AUTO_FETCH);
			m_autoFetchInput.setToolTipText (Messages.get ("tip.prefFetch"));
			builder.add (m_autoFetchInput).xy (3, 9);
		}

		{
			builder.add (Messages.get ("pref.orderedRows")).xy (1, 11);
			m_orderedRowsInput = new JCheckBox ((Icon)null, Defaults.ORDERED_ROWS);
			m_orderedRowsInput.setToolTipText (Messages.get ("tip.orderedRows1")
											   + Messages.get ("tip.orderedRows2"));
			builder.add (m_orderedRowsInput).xy (3, 11);
		}

		{
			builder.add (Messages.get ("pref.theme")).xy (1, 13);
			m_themeInput = new JComboBox<Theme.Choice> (Theme.Choice.values ());
			builder.add (m_themeInput).xy (3, 13);
		}

		{
			builder.add (Messages.get ("pref.graphColors")).xy (1, 15);
			m_paletteInput = new JComboBox<String> (PALETTE_THEMES);
			m_paletteInput.setToolTipText (Messages.get ("tip.palette"));
			m_paletteInput.addActionListener (e -> showColors ());
			builder.add (m_paletteInput).xy (3, 15);
		}

		for (int i = 0; i < GVTPalette.NAMES.length; ++i)
		{
			final String name = GVTPalette.NAMES[i];
			final String label = COLOR_LABELS[i];
			JButton button = new JButton ();
			button.setToolTipText (Messages.get ("tip.chooseColor"));
			button.addActionListener (e -> chooseColor (name, label));
			JButton reset = new JButton (Messages.get ("action.default"));
			reset.setToolTipText (Messages.get ("tip.defaultColor"));
			reset.addActionListener (e -> resetColor (name));
			JPanel panel = new JPanel (new FlowLayout (FlowLayout.LEFT, 4, 0));
			panel.add (button);
			panel.add (reset);
			m_colorButtons[i] = button;

			builder.add (label + ":").xy (1, 17 + 2 * i);
			builder.add (panel).xy (3, 17 + 2 * i);
		}

		{
			builder.add (Messages.get ("pref.exportLimit")).xy (1, 25);
			SpinnerNumberModel model = new SpinnerNumberModel (Defaults.EXPORT_NODES, Defaults.MIN_EXPORT_NODES, Defaults.MAX_EXPORT_NODES, 1000);
			m_exportNodesInput = new JSpinner (model);
			m_exportNodesInput.setToolTipText (Messages.get ("tip.exportLimit"));
			builder.add (m_exportNodesInput).xy (3, 25);
		}

		{
			builder.add (Messages.get ("pref.saveTo")).xy (1, 27);
			m_saveToInput = new JComboBox<String> (SAVE_STRINGS);
			builder.add (m_saveToInput).xy (3, 27);
		}

		{
			builder.add (Messages.get ("pref.language")).xy (1, 29);
			m_languageInput = new JComboBox<String> (LANGUAGE_LABELS);
			builder.add (m_languageInput).xy (3, 29);
		}

		contentPane.add (builder.getPanel (), BorderLayout.CENTER);

		{
			JPanel buttomPanel = ButtonBarBuilder.create ()
												 .addGlue ()
												 .addButton (m_restoreDefaultsAction)
												 .addRelatedGap ()
												 .addButton (m_saveAction)
												 .addRelatedGap ()
												 .addButton (m_cancelAction)
												 .build ();
			buttomPanel.setBorder (Paddings.BUTTON_BAR_PAD);
			contentPane.add (buttomPanel, BorderLayout.SOUTH);
		}

		loadPreference ();
		loadColors ();
		pack ();
		setResizable (false);
		setLocationRelativeTo (parent);
	}

	/**
	 * @return	the rows of the form: count rows, separated by gaps.
	 */
	private static String rows (int count)
	{
		StringBuilder sb = new StringBuilder ();
		for (int i = 0; i < count; ++i)
		{
			if (i > 0)
				sb.append (", $lg, ");
			sb.append ("pref");
		}
		return sb.toString ();
	}

	private void loadPreference ()
	{
		m_abbrevLenInput.setValue (Main.pref.getAbbrevLength ());
		m_branchSpacingInput.setValue (Main.pref.getBranchSpacing ());
		m_childSpacingInput.setValue (Main.pref.getChildSpacing ());
		m_startXInput.setValue (Main.pref.getStartX ());
		m_startYInput.setValue (Main.pref.getStartY ());
		m_leftOnlyInput.setSelected (Main.pref.getLeftOnly ());
		m_autoFetchInput.setSelected (Main.pref.getAutoFetch ());
		m_orderedRowsInput.setSelected (Main.pref.getOrderedRows ());
		m_exportNodesInput.setValue (Main.pref.getExportNodes ());
		m_themeInput.setSelectedItem (Theme.Choice.find (Main.pref.getTheme ()));
		m_savedLanguage = UiState.getString (Messages.SETTING_KEY, Messages.SYSTEM);
		m_languageInput.setSelectedIndex (languageIndex (m_savedLanguage));
	}

	/** @return	the index of a language code in LANGUAGE_CODES, or 0 (system) if it is unknown. */
	private static int languageIndex (String code)
	{
		for (int i = 0; i < LANGUAGE_CODES.length; ++i)
		{
			if (LANGUAGE_CODES[i].equals (code))
				return i;
		}
		return 0;
	}

	private void loadColors ()
	{
		for (String theme : PALETTE_THEMES)
		{
			GVTPalette palette = GVTPalette.get (theme);
			for (String name : GVTPalette.NAMES)
			{
				String key = GVTPalette.key (theme, name);
				m_savedColors.put (key, palette.getColor (name));
				m_colors.put (key, palette.getColor (name));
			}
		}
		m_paletteInput.setSelectedItem (Theme.isDark () ? "dark" : "light");
		showColors ();
	}

	/** @return	the palette being edited: "light" or "dark". */
	private String currentPalette ()
	{
		return (String) m_paletteInput.getSelectedItem ();
	}

	/** shows the colors of the palette being edited on the buttons. */
	private void showColors ()
	{
		String theme = currentPalette ();
		for (int i = 0; i < GVTPalette.NAMES.length; ++i)
		{
			Color color = m_colors.get (GVTPalette.key (theme, GVTPalette.NAMES[i]));
			JButton button = m_colorButtons[i];
			button.setText (hex (color));
			button.setBackground (color);
			button.setForeground (isDarkColor (color) ? Color.WHITE : Color.BLACK);
		}
	}

	private void chooseColor (String name, String label)
	{
		String key = GVTPalette.key (currentPalette (), name);
		Color color = JColorChooser.showDialog (this, Messages.get ("title.colorChooser", label), m_colors.get (key));
		if (color != null)
		{
			m_colors.put (key, color);
			showColors ();
		}
	}

	private void resetColor (String name)
	{
		String theme = currentPalette ();
		m_colors.put (GVTPalette.key (theme, name), GVTPalette.get (theme).getDefault (name));
		showColors ();
	}

	private static String hex (Color color)
	{
		return String.format ("#%06x", color.getRGB () & 0xffffff);
	}

	private static boolean isDarkColor (Color color)
	{
		double luma = 0.299 * color.getRed () + 0.587 * color.getGreen () + 0.114 * color.getBlue ();
		return luma < 128;
	}

	/**
	 * Saves the colors that were changed.  A color that is the default is
	 * removed, so that the default is used if it changes in a later version.
	 *
	 * @return	true if a color was changed.
	 */
	private boolean storeColors ()
	{
		boolean changed = false;
		for (String theme : PALETTE_THEMES)
		{
			GVTPalette palette = GVTPalette.get (theme);
			for (String name : GVTPalette.NAMES)
			{
				String key = GVTPalette.key (theme, name);
				Color color = m_colors.get (key);
				if (color.equals (m_savedColors.get (key)))
					continue;
				changed = true;
				if (color.equals (palette.getDefault (name)))
					UiState.removeKey (key);
				else
					UiState.setColor (key, color);
			}
		}
		return changed;
	}

	private boolean save (Preference pref, int index)
	{
		Preference.SaveType saveType;
		if (index == 0)
		{
			saveType = Preference.SaveType.UserHome;
		}
		else if (index == 1)
		{
			saveType = Preference.SaveType.GitDir;
		}
		else if (index == 2)
		{
			saveType = Preference.SaveType.Repo;
		}
		else
		{
			return false;
		}
		return Main.pref.save (saveType);
	}

	public boolean storePreference ()
	{
		boolean changed = false;
		changed |= Main.pref.setAbbrevLength (((Number)m_abbrevLenInput.getValue ()).intValue ());
		changed |= Main.pref.setBranchSpacing (((Number)m_branchSpacingInput.getValue ()).doubleValue ());
		changed |= Main.pref.setChildSpacing (((Number)m_childSpacingInput.getValue ()).doubleValue ());
		changed |= Main.pref.setStartX (((Number)m_startXInput.getValue ()).doubleValue ());
		changed |= Main.pref.setStartY (((Number)m_startYInput.getValue ()).doubleValue ());
		changed |= Main.pref.setLeftOnly (m_leftOnlyInput.isSelected ());
		changed |= Main.pref.setOrderedRows (m_orderedRowsInput.isSelected ());
		// only limits the SVG export, so it does not count as a change
		Main.pref.setExportNodes (((Number)m_exportNodesInput.getValue ()).intValue ());
		// the theme does not change the graph layout; it is applied separately
		m_themeChanged = Main.pref.setTheme (((Theme.Choice) m_themeInput.getSelectedItem ()).getName ());
		// does not change the graph, so it does not count as a change
		Main.pref.setAutoFetch (m_autoFetchInput.isSelected ());

		String language = LANGUAGE_CODES[m_languageInput.getSelectedIndex ()];
		if (!language.equals (m_savedLanguage))
		{
			UiState.setString (Messages.SETTING_KEY, language);
			// the text of the windows is chosen once, when jgvt starts
			JOptionPane.showMessageDialog (getParent (), Messages.get ("pref.languageRestart"));
		}

		boolean saved = save (Main.pref, m_saveToInput.getSelectedIndex ());
		if (!saved)
		{
			JOptionPane.showMessageDialog (getParent (), Messages.get ("msg.unableSavePref"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
		}

		return changed;
	}
}
