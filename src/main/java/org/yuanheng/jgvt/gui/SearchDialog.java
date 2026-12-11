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
import java.awt.Dimension;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Messages;

import com.jgoodies.forms.factories.Paddings;

/**
 * Searches the commits, the branches and the tags, one tab each.
 *
 * @author	Heng Yuan
 */
class SearchDialog extends JDialog
{
	private static final long serialVersionUID = 8102886513932458834L;

	private final SearchPane m_commits;
	private final ListPane m_branches;
	private final ListPane m_tags;

	public SearchDialog (JFrame parent, Controller controller)
	{
		super (parent);
		setTitle (Messages.get ("action.search"));
		setDefaultCloseOperation (JDialog.HIDE_ON_CLOSE);

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		m_commits = new SearchPane (controller);
		m_branches = new ListPane (controller, false);
		m_tags = new ListPane (controller, true);

		JTabbedPane tabs = new JTabbedPane ();
		tabs.addTab (Messages.get ("title.commits"), m_commits);
		tabs.addTab (Messages.get ("title.branches"), m_branches);
		tabs.addTab (Messages.get ("title.tags"), m_tags);
		contentPane.add (tabs, BorderLayout.CENTER);

		// never narrower than the filter fields, so none of them gets clipped
		// the dialog padding is about 12 pixels on each side
		int width = Math.max (m_commits.getPreferredSize ().width, m_branches.getPreferredSize ().width) + 40;
		setMinimumSize (new Dimension (width, 300));
		setSize (Math.max (560, width), 400);
	}

	/**
	 * Clears the filter fields of all the tabs, e.g. after another repository
	 * is opened.
	 */
	public void reset ()
	{
		m_commits.reset ();
		m_branches.reset ();
		m_tags.reset ();
	}
}
