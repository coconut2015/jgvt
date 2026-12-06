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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.yuanheng.jgvt.CommitFilter;
import org.yuanheng.jgvt.Messages;
import org.yuanheng.jgvt.UiState;

import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

/**
 * The filter controls shared by the search dialogs: a text, the fields it is
 * matched against, match case, invert, and the date range.  A change is
 * reported to the listener after a short delay.
 *
 * @author	Heng Yuan
 */
class CommitFilterPanel extends JPanel
{
	private static final long serialVersionUID = 6538294719228201503L;

	/** the delay before the listener is told about an input change. */
	private static final int DELAY = 300;

	/**
	 * Receives the filter.
	 */
	public interface Listener
	{
		/**
		 * @param	filter
		 *			the filter, or null if no condition is set.
		 */
		void filterChanged (CommitFilter filter);
	}

	private final Listener m_listener;
	private final JTextField m_input = new JTextField (30);
	private final JCheckBox m_name;
	private final JCheckBox m_author = new JCheckBox (Messages.get ("column.author"), true);
	private final JCheckBox m_committer = new JCheckBox (Messages.get ("column.committer"), true);
	private final JCheckBox m_message = new JCheckBox (Messages.get ("column.message"), true);
	private final JCheckBox m_hash = new JCheckBox (Messages.get ("column.commit"), true);
	private final JCheckBox m_matchCase = new JCheckBox (Messages.get ("filter.matchCase"));
	private final JCheckBox m_invert = new JCheckBox (Messages.get ("filter.invert"));
	private final JTextField m_since = new JTextField (16);
	private final JTextField m_until = new JTextField (16);
	private final JLabel m_status = new JLabel (" ");
	private final JLabel m_rowCountLabel = new JLabel ("0");
	private final Timer m_timer;

	private final DocumentListener m_documentListener = new DocumentListener ()
	{
		@Override
		public void insertUpdate (DocumentEvent e)
		{
			changed ();
		}

		@Override
		public void removeUpdate (DocumentEvent e)
		{
			changed ();
		}

		@Override
		public void changedUpdate (DocumentEvent e)
		{
			changed ();
		}
	};

	private final ActionListener m_actionListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			changed ();
		}
	};

	/**
	 * @param	names
	 *			true to offer the name of a branch or a tag as a field.
	 * @param	listener
	 *			receives the filter.
	 */
	public CommitFilterPanel (boolean names, Listener listener)
	{
		m_listener = listener;
		m_name = names ? new JCheckBox (Messages.get ("column.name"), true) : null;

		m_timer = new Timer (DELAY, new ActionListener ()
		{
			@Override
			public void actionPerformed (ActionEvent e)
			{
				apply ();
			}
		});
		m_timer.setRepeats (false);

		m_input.getDocument ().addDocumentListener (m_documentListener);
		m_since.getDocument ().addDocumentListener (m_documentListener);
		m_until.getDocument ().addDocumentListener (m_documentListener);
		// the options are remembered, so they are the same the next time
		restore (m_author, "search.author", true);
		restore (m_committer, "search.committer", true);
		restore (m_message, "search.message", true);
		restore (m_hash, "search.hash", true);
		restore (m_matchCase, "search.matchCase", false);
		restore (m_invert, "search.invert", false);
		JCheckBox[] boxes = { m_author, m_committer, m_message, m_hash, m_matchCase, m_invert };
		for (JCheckBox box : boxes)
			box.addActionListener (m_actionListener);
		if (m_name != null)
		{
			restore (m_name, "search.name", true);
			m_name.addActionListener (m_actionListener);
		}

		JPanel fields = new JPanel (new FlowLayout (FlowLayout.LEFT, 0, 0));
		if (m_name != null)
			fields.add (m_name);
		fields.add (m_hash);
		fields.add (m_author);
		fields.add (m_committer);
		fields.add (m_message);

		JPanel options = new JPanel (new FlowLayout (FlowLayout.LEFT, 0, 0));
		options.add (m_matchCase);
		options.add (Box.createHorizontalStrut (12));
		options.add (m_invert);

		// Since and Until share one line.  Each field takes half of the spare
		// width, and never less than 60dlu so a date stays readable.
		CellConstraints cc = new CellConstraints ();
		JPanel dates = new JPanel (new FormLayout (
				"pref, 4dlu, max(60dlu;default):grow, 12dlu, pref, 4dlu, max(60dlu;default):grow",
				"pref"));
		dates.add (new JLabel (Messages.get ("filter.since")), cc.xy (1, 1));
		dates.add (m_since, cc.xy (3, 1));
		dates.add (new JLabel (Messages.get ("filter.until")), cc.xy (5, 1));
		dates.add (m_until, cc.xy (7, 1));

		Color red = UIManager.getColor ("Actions.Red");
		if (red != null)
			m_status.setForeground (red);

		setLayout (new FormLayout (
				"right:pref, 4dlu, default:grow",
				"pref, 4dlu, pref, 4dlu, pref, 4dlu, pref, 4dlu, pref, 4dlu, pref"));
		add (new JLabel (Messages.get ("label.filter")), cc.xy (1, 1));
		add (m_input, cc.xy (3, 1));
		add (new JLabel (Messages.get ("filter.fields")), cc.xy (1, 3));
		add (fields, cc.xy (3, 3));
		add (options, cc.xy (3, 5));
		add (new JLabel (Messages.get ("filter.dates")), cc.xy (1, 7));
		add (dates, cc.xy (3, 7));
		add (m_status, cc.xyw (1, 9, 3));
		add (new JLabel (Messages.get ("label.rows")), cc.xy (1, 11));
		add (m_rowCountLabel, cc.xy (3, 11));
	}

	/**
	 * @return	the label that shows the number of rows.
	 */
	public JLabel getRowCountLabel ()
	{
		return m_rowCountLabel;
	}

	/**
	 * Clears the fields and reports that no filter is set.  Used when another
	 * repository is opened.
	 */
	public void reset ()
	{
		m_timer.stop ();
		m_input.setText ("");
		m_since.setText ("");
		m_until.setText ("");
		// the fields and options are kept: they are preferences
		m_status.setText (" ");
		m_listener.filterChanged (null);
	}

	/**
	 * Sets a check box from the saved option, and saves each change of it.
	 */
	private static void restore (JCheckBox box, String key, boolean defaultValue)
	{
		box.setSelected (UiState.getBoolean (key, defaultValue));
		box.addActionListener (e -> UiState.setBoolean (key, box.isSelected ()));
	}

	/** restarts the delay; the listener is told once the input is quiet. */
	private void changed ()
	{
		m_timer.restart ();
	}

	private void apply ()
	{
		CommitFilter filter;
		try
		{
			filter = new CommitFilter (m_input.getText (), m_matchCase.isSelected (),
									   m_name != null && m_name.isSelected (),
									   m_author.isSelected (), m_committer.isSelected (), m_message.isSelected (),
									   m_hash.isSelected (),
									   m_invert.isSelected (), m_since.getText (), m_until.getText ());
		}
		catch (IllegalArgumentException ex)
		{
			// keep the rows as they are until the input is valid
			m_status.setText (ex.getMessage ());
			return;
		}
		m_status.setText (" ");
		m_listener.filterChanged (filter.isEmpty () ? null : filter);
	}
}
