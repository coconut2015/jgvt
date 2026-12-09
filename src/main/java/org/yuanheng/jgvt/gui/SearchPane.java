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
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.swing.*;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.CommitFilter;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * Searches the commits.  The text and the options filter the rows of the
 * table only.  The graph is not changed.
 *
 * @author	Heng Yuan
 */
class SearchPane extends JPanel
{
	private static final long serialVersionUID = -9066552931222800698L;

	private final Controller m_controller;
	private final JTable m_table;
	private final TableRowSorter<TableModel> m_sorter;
	private final CommitFilterPanel m_filter;

	private MouseListener m_doubleClickListener = new MouseAdapter ()
	{
		@Override
		public void mouseClicked (MouseEvent e)
		{
			if (e.getClickCount () >= 2)
			{
				int row = m_table.getSelectedRow ();
				if (row != -1)
				{
					row = m_table.convertRowIndexToModel (row);
					SearchPaneModel model = (SearchPaneModel) m_table.getModel ();
					RelationNode node = model.getRow (row);
					m_controller.select (node, true);
				}
			}
		}
	};

	public SearchPane (Controller controller)
	{
		m_controller = controller;

		m_table = new JTable (new SearchPaneModel (nodesOf (controller)));
		m_table.setDefaultRenderer (Date.class, new DateTimeRenderer (DateFormat.getDateTimeInstance ()));
		m_table.setTransferHandler (new RowCopyHandler ());
		m_sorter = new TableRowSorter<TableModel> (m_table.getModel ());
		m_table.setRowSorter (m_sorter);

		m_filter = new CommitFilterPanel (false, new CommitFilterPanel.Listener ()
		{
			@Override
			public void filterChanged (CommitFilter filter)
			{
				m_sorter.setRowFilter (filter == null ? null : new CommitRowFilter (filter));
			}
		});

		setLayout (new BorderLayout ());
		add (m_filter, BorderLayout.NORTH);
		add (new JScrollPane (m_table), BorderLayout.CENTER);
		m_table.addMouseListener (m_doubleClickListener);

		RowCountListener rowCountListener = new RowCountListener (m_table, m_filter.getRowCountLabel ());
		m_table.addPropertyChangeListener (rowCountListener);
		m_sorter.addRowSorterListener (rowCountListener);

		TableColumnManager tcm = new TableColumnManager (m_table);
		for (int i = SearchPaneModel.COL_AUTHOR_EMAIL; i <= SearchPaneModel.COL_COMMITTER_TIME; ++i)
		{
			tcm.hideColumn (i);
		}

		// the rows follow the tree when it is reloaded, e.g. by a refresh
		controller.addTreeListener (new Runnable ()
		{
			@Override
			public void run ()
			{
				refresh ();
			}
		});
	}

	private static List<RelationNode> nodesOf (Controller controller)
	{
		ArrayList<RelationNode> nodes = new ArrayList<RelationNode> ();
		if (controller.getRelationTree () != null)
			nodes.addAll (controller.getRelationTree ().getNodes ());
		return nodes;
	}

	/** shows the commits of the current tree. */
	private void refresh ()
	{
		SearchPaneModel model = (SearchPaneModel) m_table.getModel ();
		model.setNodes (nodesOf (m_controller));
	}

	/**
	 * Clears the filter.  Used when another repository is opened.
	 */
	public void reset ()
	{
		m_filter.reset ();
	}

	/**
	 * Formats a commit as one line of text for copying: the abbreviated hash,
	 * the committer time, the author and the message, separated by " | ".
	 *
	 * @param	commit
	 *			the commit.
	 * @param	abbrevLength
	 *			the length of the abbreviated hash.
	 * @param	format
	 *			the format of the committer time.
	 * @return	the formatted line.
	 */
	static String formatRow (RevCommit commit, int abbrevLength, DateFormat format)
	{
		return commit.abbreviate (abbrevLength).name () + " | " +
			format.format (commit.getCommitterIdent ().getWhen ()) + " | " +
			commit.getAuthorIdent ().getName () + " | " +
			commit.getShortMessage ();
	}

	/** copies the selected rows as formatted lines, one row per line (Ctrl+C). */
	private class RowCopyHandler extends TransferHandler
	{
		private static final long serialVersionUID = 1L;

		@Override
		public int getSourceActions (JComponent c)
		{
			return COPY;
		}

		@Override
		protected Transferable createTransferable (JComponent c)
		{
			DateFormat format = DateFormat.getDateTimeInstance ();
			int abbrevLength = Main.pref.getAbbrevLength ();
			SearchPaneModel model = (SearchPaneModel) m_table.getModel ();
			StringBuilder sb = new StringBuilder ();
			for (int row : m_table.getSelectedRows ())
			{
				RelationNode node = model.getRow (m_table.convertRowIndexToModel (row));
				if (sb.length () > 0)
					sb.append ('\n');
				sb.append (formatRow (node.getCommit (), abbrevLength, format));
			}
			return new StringSelection (sb.toString ());
		}
	}

	/** keeps the table rows whose commits pass the commit filter. */
	private static class CommitRowFilter extends javax.swing.RowFilter<TableModel, Integer>
	{
		private final CommitFilter m_filter;

		CommitRowFilter (CommitFilter filter)
		{
			m_filter = filter;
		}

		@Override
		public boolean include (javax.swing.RowFilter.Entry<? extends TableModel, ? extends Integer> entry)
		{
			SearchPaneModel model = (SearchPaneModel) entry.getModel ();
			RelationNode node = model.getRow (entry.getIdentifier ());
			return m_filter.test (node.getCommit ());
		}
	}
}
