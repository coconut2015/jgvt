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
import java.util.List;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;

import org.yuanheng.jgvt.Controller;

import com.jgoodies.forms.factories.Paddings;

/**
 * @author	Heng Yuan
 */
class ListDialog extends JDialog
{
	private static final long serialVersionUID = -6734047153939444788L;

	private final ListPane m_pane;

	public ListDialog (JFrame parent, String title, Controller controller, List<ListInfo> listInfos)
	{
		super (parent);
		setTitle (title);
		setDefaultCloseOperation (JDialog.HIDE_ON_CLOSE);

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		m_pane = new ListPane (controller, listInfos);
		contentPane.add (m_pane, BorderLayout.CENTER);

		// never narrower than the filter fields, so none of them gets clipped
		int width = m_pane.getPreferredSize ().width + 40;
		setMinimumSize (new Dimension (width, 300));
		setSize (Math.max (480, width), 400);
	}

	/**
	 * Clears the filter, e.g. after another repository is opened.
	 */
	public void reset ()
	{
		m_pane.reset ();
	}
}
