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
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;

import javax.swing.*;

import org.yuanheng.jgvt.CommitFilter;
import org.yuanheng.jgvt.Controller;

/**
 * Sets the commit filter, with the same fields as gitk's view options.
 *
 * @author	Heng Yuan
 */
class FilterDialog extends JDialog
{
	private static final long serialVersionUID = 4610331462308392573L;

	private final Controller m_controller;
	private final JTextField m_author = new JTextField (30);
	private final JTextField m_committer = new JTextField (30);
	private final JTextField m_message = new JTextField (30);
	private final JCheckBox m_invert = new JCheckBox ("Matches no commit message");
	private final JTextField m_since = new JTextField (20);
	private final JTextField m_until = new JTextField (20);

	public FilterDialog (Controller controller, JFrame parent)
	{
		super (parent, "Filter commits", true);
		m_controller = controller;

		JPanel form = new JPanel (new GridBagLayout ());
		form.setBorder (BorderFactory.createEmptyBorder (12, 12, 12, 12));
		GridBagConstraints c = new GridBagConstraints ();
		c.insets = new Insets (3, 3, 3, 3);
		c.anchor = GridBagConstraints.WEST;
		addRow (form, c, 0, "Author:", m_author);
		addRow (form, c, 1, "Committer:", m_committer);
		addRow (form, c, 2, "Commit message:", m_message);
		c.gridx = 1;
		c.gridy = 3;
		c.gridwidth = 2;
		form.add (m_invert, c);
		c.gridwidth = 1;
		addRow (form, c, 4, "Since:", m_since);
		addRow (form, c, 5, "Until:", m_until);

		c.gridx = 0;
		c.gridy = 6;
		c.gridwidth = 2;
		c.fill = GridBagConstraints.HORIZONTAL;
		form.add (new JLabel ("<html>Patterns are basic regular expressions and are case sensitive, as in gitk.<br>"
				+ "Dates are yyyy-MM-dd or yyyy-MM-dd HH:mm[:ss].  Empty fields do not filter.</html>"), c);

		JPanel buttons = new JPanel (new FlowLayout (FlowLayout.RIGHT));
		JButton apply = new JButton (new AbstractAction ("Apply")
		{
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed (ActionEvent e)
			{
				applyFilter ();
			}
		});
		JButton clear = new JButton (new AbstractAction ("Clear")
		{
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed (ActionEvent e)
			{
				m_controller.setFilter (null);
				dispose ();
			}
		});
		JButton cancel = new JButton (new AbstractAction ("Cancel")
		{
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed (ActionEvent e)
			{
				dispose ();
			}
		});
		buttons.add (clear);
		buttons.add (cancel);
		buttons.add (apply);
		getRootPane ().setDefaultButton (apply);

		setLayout (new BorderLayout ());
		add (form, BorderLayout.CENTER);
		add (buttons, BorderLayout.SOUTH);

		populate (controller.getFilter ());
		pack ();
		setResizable (false);
	}

	private static void addRow (JPanel form, GridBagConstraints c, int row, String label, JTextField field)
	{
		c.gridx = 0;
		c.gridy = row;
		c.gridwidth = 1;
		c.fill = GridBagConstraints.NONE;
		c.weightx = 0;
		form.add (new JLabel (label), c);
		c.gridx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		form.add (field, c);
	}

	private void populate (CommitFilter filter)
	{
		if (filter == null)
			return;
		m_author.setText (nonNull (filter.getAuthor ()));
		m_committer.setText (nonNull (filter.getCommitter ()));
		m_message.setText (nonNull (filter.getMessage ()));
		m_invert.setSelected (filter.isInvertMessage ());
		m_since.setText (nonNull (filter.getSince ()));
		m_until.setText (nonNull (filter.getUntil ()));
	}

	private static String nonNull (String text)
	{
		return text == null ? "" : text;
	}

	private void applyFilter ()
	{
		CommitFilter filter;
		try
		{
			filter = new CommitFilter (m_author.getText (), m_committer.getText (), m_message.getText (),
									   m_invert.isSelected (), m_since.getText (), m_until.getText ());
		}
		catch (IllegalArgumentException ex)
		{
			JOptionPane.showMessageDialog (this, ex.getMessage (), "Error", JOptionPane.ERROR_MESSAGE);
			return;
		}
		m_controller.setFilter (filter.isEmpty () ? null : filter);
		dispose ();
	}
}
