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

import org.eclipse.jgit.api.errors.GitAPIException;

import org.yuanheng.jgvt.CommitFilter;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Debug;

/**
 * Searches the branches or the tags.  The text and the options filter the rows
 * of the table only.  A row is matched by the name of its branch or tag and by
 * the commit it points to.  The graph is not changed.
 *
 * @author	Heng Yuan
 */
class ListPane extends JPanel
{
	private static final long serialVersionUID = -9066552931222800698L;

	private final Controller m_controller;
	private final JTable m_table;
	private final TableRowSorter<TableModel> m_sorter;
	private final CommitFilterPanel m_filter;
	/** true for the tags, false for the branches. */
	private final boolean m_tagList;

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
					ListPaneModel model = (ListPaneModel) m_table.getModel ();
					ListInfo listInfo = model.getRow (row);
					if (listInfo.node != null)
					{
						m_controller.select (listInfo.node, true);
					}
				}
			}
		}
	};

	public ListPane (Controller controller, boolean tags)
	{
		m_controller = controller;
		m_tagList = tags;

		m_table = new JTable (new ListPaneModel (new ArrayList<ListInfo> ()));
		m_table.setDefaultRenderer (Date.class, new DateTimeRenderer (DateFormat.getDateTimeInstance ()));
		m_sorter = new TableRowSorter<TableModel> (m_table.getModel ());
		m_table.setRowSorter (m_sorter);

		m_filter = new CommitFilterPanel (true, new CommitFilterPanel.Listener ()
		{
			@Override
			public void filterChanged (CommitFilter filter)
			{
				m_sorter.setRowFilter (filter == null ? null : new ListRowFilter (filter));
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
		for (int i = ListPaneModel.COL_AUTHOR; i <= ListPaneModel.COL_COMMITTER_TIME; ++i)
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
		refresh ();
	}

	/** shows the branches or the tags of the current tree. */
	private void refresh ()
	{
		List<ListInfo> listInfos;
		try
		{
			listInfos = m_tagList ? m_controller.getTagList () : m_controller.getBranchList ();
		}
		catch (GitAPIException ex)
		{
			Debug.printStackTrace (ex);
			listInfos = new ArrayList<ListInfo> ();
		}
		((ListPaneModel) m_table.getModel ()).setRows (listInfos);
	}

	/**
	 * Clears the filter.  Used when another repository is opened.
	 */
	public void reset ()
	{
		m_filter.reset ();
	}

	/** keeps the rows whose branch or tag and commit pass the commit filter. */
	private static class ListRowFilter extends javax.swing.RowFilter<TableModel, Integer>
	{
		private final CommitFilter m_filter;

		ListRowFilter (CommitFilter filter)
		{
			m_filter = filter;
		}

		@Override
		public boolean include (javax.swing.RowFilter.Entry<? extends TableModel, ? extends Integer> entry)
		{
			ListPaneModel model = (ListPaneModel) entry.getModel ();
			ListInfo info = model.getRow (entry.getIdentifier ());
			return m_filter.test (info.ref.getName (), info.node == null ? null : info.node.getCommit ());
		}
	}
}
