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

import org.yuanheng.jgvt.Controller;

import com.jgoodies.forms.factories.Paddings;

/**
 * @author	Heng Yuan
 */
class SearchDialog extends JDialog
{
	private static final long serialVersionUID = 8102886513932458834L;

	private final SearchPane m_pane;

	public SearchDialog (JFrame parent, String title, Controller controller)
	{
		super (parent);
		setTitle (title);
		setDefaultCloseOperation (JDialog.HIDE_ON_CLOSE);

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		m_pane = new SearchPane (controller);
		contentPane.add (m_pane, BorderLayout.CENTER);
		// never narrower than the filter fields, so none of them gets clipped
		// the dialog padding is about 12 pixels on each side
		int width = m_pane.getPreferredSize ().width + 40;

		setMinimumSize (new Dimension (width, 300));
		setSize (Math.max (560, width), 400);
	}

	/**
	 * Clears the filter fields, e.g. after another repository is opened.
	 */
	public void reset ()
	{
		m_pane.reset ();
	}
}
