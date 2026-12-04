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
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.Blame;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Messages;
import org.yuanheng.jgvt.UiState;
import org.yuanheng.jgvt.Debug;

import com.jgoodies.forms.factories.Paddings;

/**
 * A non-modal window with the blame of a file.  The arrow of a line opens the
 * file at the commit that changed the line, and the back arrow returns to the
 * file shown before.
 *
 * @author	Heng Yuan
 */
class BlameWindow extends JFrame
{
	private static final long serialVersionUID = 2415318097418702847L;

	/** a file at a commit, and the row to show in it. */
	private static final class Location
	{
		final String m_path;
		final ObjectId m_commit;
		final int m_row;

		Location (String path, ObjectId commit, int row)
		{
			m_path = path;
			m_commit = commit;
			m_row = row;
		}
	}

	/** the saved toggle of the line numbers. */
	private static final String KEY_LINE_NUMBERS = "blame.lineNumbers";

	private final Controller m_controller;
	private final JButton m_backButton = new JButton ();
	private final JLabel m_titleLabel = new JLabel ();
	private final JLabel m_statusLabel = new JLabel (" ");
	private final BlamePane m_pane;
	/** the files shown before the current one, most recent first. */
	private final ArrayDeque<Location> m_history = new ArrayDeque<Location> ();
	private Location m_current;
	/** counts the loads, so that a slow load does not replace a newer one. */
	private int m_loadCount;

	public BlameWindow (Controller controller, String path, ObjectId commit)
	{
		m_controller = controller;
		setTitle (Messages.get ("title.blame", path));
		setDefaultCloseOperation (DISPOSE_ON_CLOSE);

		JPanel contentPane = new JPanel (new BorderLayout ());
		contentPane.setBorder (Paddings.DIALOG);
		setContentPane (contentPane);

		m_backButton.setIcon (Icons.getInstance ().BACK_SMALL);
		m_backButton.setToolTipText (Messages.get ("tip.blameBack"));
		m_backButton.setEnabled (false);
		m_backButton.addActionListener (e -> goBack ());
		JPanel top = new JPanel (new BorderLayout (8, 0));
		top.add (m_backButton, BorderLayout.WEST);
		top.add (m_titleLabel, BorderLayout.CENTER);
		contentPane.add (top, BorderLayout.NORTH);

		m_pane = new BlamePane (new BlamePane.Listener ()
		{
			@Override
			public void hashClicked (RevCommit commit)
			{
				selectInGraph (commit, true);
			}

			@Override
			public void lineDoubleClicked (RevCommit commit)
			{
				selectInGraph (commit, false);
			}

			@Override
			public void arrowClicked (Blame.Line line, int row)
			{
				openFromLine (line, row);
			}
		});
		contentPane.add (new JScrollPane (m_pane), BorderLayout.CENTER);
		contentPane.add (m_statusLabel, BorderLayout.SOUTH);

		JCheckBox numbers = new JCheckBox (Messages.get ("label.lineNumbers"));
		numbers.setToolTipText (Messages.get ("tip.lineNumbers"));
		boolean showNumbers = UiState.getBoolean (KEY_LINE_NUMBERS, false);
		numbers.setSelected (showNumbers);
		m_pane.setShowLineNumbers (showNumbers);
		numbers.addActionListener (e ->
		{
			m_pane.setShowLineNumbers (numbers.isSelected ());
			UiState.setBoolean (KEY_LINE_NUMBERS, numbers.isSelected ());
		});
		top.add (numbers, BorderLayout.EAST);

		setSize (720, 520);
		open (path, commit, -1);
	}

	/** Selects a commit in the graph, if it is there. */
	private void selectInGraph (RevCommit commit, boolean center)
	{
		if (m_controller.isInGraph (commit.getId ()))
		{
			m_controller.select (commit.getId ().name (), center);
		}
		else
		{
			m_statusLabel.setText (Messages.get ("msg.notInGraph", CommitUtils.getName (commit.getId ())));
		}
	}

	/** Opens the file at the commit that changed a line, at the same line. */
	private void openFromLine (Blame.Line line, int row)
	{
		if (m_current == null)
			return;
		m_history.push (new Location (m_current.m_path, m_current.m_commit, row));
		open (line.getSourcePath (), line.getCommit ().getId (), line.getSourceLine ());
	}

	private void goBack ()
	{
		if (m_history.isEmpty ())
			return;
		Location previous = m_history.pop ();
		open (previous.m_path, previous.m_commit, previous.m_row);
	}

	/**
	 * Shows a file at a commit.  The blame is computed in the background.
	 *
	 * @param	path
	 * 			the path of the file in the commit.
	 * @param	commit
	 * 			the commit.
	 * @param	row
	 * 			the row to show and highlight, or -1 for the top.
	 */
	private void open (String path, ObjectId commit, int row)
	{
		m_current = new Location (path, commit, row);
		String name = CommitUtils.getName (commit);
		m_titleLabel.setText (path + " @ " + name);
		m_backButton.setEnabled (!m_history.isEmpty ());
		m_statusLabel.setText (Messages.get ("msg.loadingShort"));

		final int load = ++m_loadCount;
		final Repository repo = m_controller.getGitRepo ().getRepo ();
		new SwingWorker<Blame, Void> ()
		{
			@Override
			protected Blame doInBackground () throws Exception
			{
				return Blame.load (repo, commit, path);
			}

			@Override
			protected void done ()
			{
				if (load != m_loadCount)
					return;
				try
				{
					showBlame (get (), row);
				}
				catch (InterruptedException ex)
				{
					Thread.currentThread ().interrupt ();
				}
				catch (ExecutionException ex)
				{
					showFailure (ex.getCause ());
				}
				catch (RuntimeException ex)
				{
					showFailure (ex);
				}
			}
		}.execute ();
	}

	/** Reports a failed blame in the status line and prints the cause. */
	private void showFailure (Throwable cause)
	{
		Debug.printStackTrace (cause);
		m_pane.setLines (Collections.<Blame.Line> emptyList ());
		m_statusLabel.setText (Messages.get ("msg.cannotBlame", cause));
	}

	private void showBlame (Blame blame, int row)
	{
		if (blame.getMessage () != null)
		{
			m_pane.setLines (Collections.<Blame.Line> emptyList ());
			m_statusLabel.setText (blame.getMessage ());
			return;
		}
		List<Blame.Line> lines = blame.getLines ();
		m_pane.setLines (lines);
		m_statusLabel.setText (" ");
		if (row >= 0 && row < lines.size ())
		{
			m_pane.setSelectedCommit (lines.get (row).getCommit ().getId ());
			SwingUtilities.invokeLater (() -> m_pane.scrollToRow (row));
		}
	}
}
