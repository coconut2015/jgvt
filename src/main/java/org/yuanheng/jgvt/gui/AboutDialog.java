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
import java.awt.event.ActionEvent;
import java.net.URL;
import java.util.ArrayDeque;

import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;

import org.yuanheng.jgvt.Controller;

import com.jgoodies.forms.builder.ButtonBarBuilder;
import com.jgoodies.forms.factories.Paddings;

/**
 * Shows the about page, and the bundled license pages it links to.  Links
 * to bundled pages open in the dialog; other links open in the browser.
 *
 * @author	Heng Yuan
 */
class AboutDialog extends JDialog
{
	private static final long serialVersionUID = -7348843726431478709L;

	private final JEditorPane m_htmlPane;
	/** The pages shown before the current one. */
	private final ArrayDeque<URL> m_history = new ArrayDeque<URL> ();

	private final Action m_backAction = new AbstractAction ("Back")
	{
		private static final long serialVersionUID = -2459062394711357021L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (!m_history.isEmpty ())
				showPage (m_history.pop ());
			updateBack ();
		}
	};

	private final Action m_okAction = new AbstractAction ("OK")
	{
		private static final long serialVersionUID = 7743178620912963719L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			AboutDialog.this.dispose ();
		}
	};

	private final HyperlinkListener m_linkHandler = new HyperlinkListener ()
	{
		@Override
		public void hyperlinkUpdate (HyperlinkEvent e)
		{
			URL url = e.getURL ();
			if (url == null || !isBundled (url))
			{
				Controller.getBrowserUrlHandler ().hyperlinkUpdate (e);
				return;
			}
			if (e.getEventType () == HyperlinkEvent.EventType.ACTIVATED)
			{
				URL current = m_htmlPane.getPage ();
				if (showPage (url) && current != null)
					m_history.push (current);
				updateBack ();
			}
		}
	};

	public AboutDialog (JFrame parent)
	{
		super (parent);

		setTitle ("About");
		setModal (true);
		setDefaultCloseOperation (JDialog.DISPOSE_ON_CLOSE);

		m_htmlPane = new JEditorPane ();
		m_htmlPane.addHyperlinkListener (m_linkHandler);
		m_htmlPane.setEditable (false);
		showPage (ClassLoader.getSystemResource ("META-INF/jgvt/about.html"));
		updateBack ();

		JPanel buttomPanel = ButtonBarBuilder.create ().addButton (m_backAction).addGlue ().addButton (m_okAction).build ();
		buttomPanel.setBorder (Paddings.BUTTON_BAR_PAD);

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		contentPane.add (new JScrollPane (m_htmlPane), BorderLayout.CENTER);
		contentPane.add (buttomPanel, BorderLayout.SOUTH);

		setMinimumSize (new Dimension (300, 300));
		setSize (640, 520);
	}

	/**
	 * @return	true if the URL is a page bundled with jgvt, which is shown in
	 *			the dialog rather than in the browser.
	 */
	private static boolean isBundled (URL url)
	{
		String protocol = url.getProtocol ();
		return "jar".equals (protocol) || "file".equals (protocol);
	}

	private boolean showPage (URL url)
	{
		if (url == null)
			return false;
		try
		{
			m_htmlPane.setPage (url);
			return true;
		}
		catch (Exception ex)
		{
			return false;
		}
	}

	private void updateBack ()
	{
		m_backAction.setEnabled (!m_history.isEmpty ());
	}
}
