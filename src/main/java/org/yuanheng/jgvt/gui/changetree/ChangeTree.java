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
package org.yuanheng.jgvt.gui.changetree;

import java.awt.Component;
import java.awt.Font;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;

import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.yuanheng.jgvt.ChangeInfo;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.gui.Theme;
import org.yuanheng.jgvt.gui.treetable.JTreeTable;
import org.yuanheng.jgvt.gui.treetable.TreeTableModel;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * @author	Heng Yuan
 */
public class ChangeTree extends JTreeTable
{
	private static final long serialVersionUID = -4267180235096815912L;

	private TableCellRenderer m_addedCellRenderer = new DefaultTableCellRenderer.UIResource ()
	{
		private static final long serialVersionUID = 1286185083801051075L;

		{
			setHorizontalAlignment (JLabel.RIGHT);
		}

		@Override
		public Component getTableCellRendererComponent (JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
		{
			// set the colors each time: a theme change resets the renderer
			super.getTableCellRendererComponent (table, value, isSelected, hasFocus, row, column);
			if (!isSelected)
				setBackground (Theme.getAddedBackground ());
			setFont (table.getFont ().deriveFont (Font.BOLD));
			return this;
		}
	};

	private TableCellRenderer m_deletedCellRenderer = new DefaultTableCellRenderer.UIResource ()
	{
		private static final long serialVersionUID = -2822845514556118452L;

		{
			setHorizontalAlignment (JLabel.RIGHT);
		}

		@Override
		public Component getTableCellRendererComponent (JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
		{
			super.getTableCellRendererComponent (table, value, isSelected, hasFocus, row, column);
			if (!isSelected)
				setBackground (Theme.getDeletedBackground ());
			setFont (table.getFont ().deriveFont (Font.BOLD));
			return this;
		}
	};

	private TreeCellRenderer m_changeTreeCellRenderer = new DefaultTreeCellRenderer ()
	{
		private static final long serialVersionUID = 7735958871205684849L;

		@Override
		public Component getTreeCellRendererComponent (JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean hasFocus)
		{
			Component comp = super.getTreeCellRendererComponent (tree, value, selected, expanded, leaf, row, hasFocus);

			if (!selected && value instanceof ChangeTreeFile)
			{
				ChangeTreeFile n = (ChangeTreeFile) value;
				switch (n.getChangeType ())
				{
					case ADD:
					case COPY:
						comp.setForeground (Theme.getAddedForeground ());
						break;
					case RENAME:
						comp.setForeground (Theme.getRenamedForeground ());
						break;
					case DELETE:
						comp.setForeground (Theme.getDeletedForeground ());
						break;
					default:
						break;
				}
			}
			return comp;
		}
	};

	public ChangeTree (ChangeTreeNode root)
	{
		super (new ChangeTreeTableModel (root));
		getColumnModel ().getColumn (ChangeTreeTableModel.COL_ADDED).setCellRenderer (m_addedCellRenderer);
		getColumnModel ().getColumn (ChangeTreeTableModel.COL_DELETED).setCellRenderer (m_deletedCellRenderer);
		setSelectionMode (ListSelectionModel.SINGLE_SELECTION);
		getTree ().setCellRenderer (m_changeTreeCellRenderer);
		updateRowHeight ();
		autoFitColumn (ChangeTreeTableModel.COL_ADDED, 1);
		autoFitColumn (ChangeTreeTableModel.COL_DELETED, 1);
	}

	@Override
	public TreeTableModel getTreeTableModel ()
	{
		return (TreeTableModel) getTree ().getModel ();
	}

	private void autoFitColumn (int column, int rowCount)
	{
		int maxWidth = 8;
		TableColumn tableColumn = getColumnModel ().getColumn (column);
		{
			TableCellRenderer renderer = tableColumn.getHeaderRenderer ();
			if (renderer == null)
			{
				renderer = getTableHeader ().getDefaultRenderer ();
		    }
			Component comp = renderer.getTableCellRendererComponent (this, tableColumn.getHeaderValue (), false, false, -1, column);
			maxWidth = comp.getPreferredSize ().width;
		}
		for (int row = 0; row < rowCount; ++row)
		{
			TableCellRenderer renderer = getCellRenderer (row, column);
			Component comp = prepareRenderer (renderer, row, column);
			maxWidth = Math.max (comp.getPreferredSize ().width + 1 , maxWidth);
		}
		maxWidth += 20;	// add some margin
		tableColumn.setPreferredWidth (maxWidth);
		tableColumn.setMinWidth (maxWidth);
		tableColumn.setMaxWidth (maxWidth);
	}

	public void updateCommitRoot (RelationNode node)
	{
		ChangeTreeCommit root = (ChangeTreeCommit) getTreeTableModel ().getRoot ();
		root.setNode (node);
	}

	public void setChanges (List<ChangeInfo> list)
	{
		ChangeTreeNode root = (ChangeTreeNode) getTreeTableModel ().getRoot ();
		root.clear ();

		HashMap<String, ChangeTreeDirectory> dirMap = new HashMap<String, ChangeTreeDirectory> ();

		int maxAdded = 0;
		int maxDeleted = 0;
		for (ChangeInfo info : list)
		{
			maxAdded = Math.max (maxAdded, info.getAdded ());
			maxDeleted = Math.max (maxDeleted, info.getDeleted ());
			ChangeTreeFile file = new ChangeTreeFile (root, info);
			String dir = file.getDirectory ();
			if (dir.length () > 0)
			{
				ChangeTreeDirectory dirNode = dirMap.get (dir);
				if (dirNode == null)
				{
					dirNode = new ChangeTreeDirectory (root, dir);
					root.add (dirNode);
					dirMap.put (dir, dirNode);
				}
				dirNode.add (file);
			}
			else
			{
				root.add (file);
			}
		}

		((ChangeTreeTableModel)getTreeTableModel ()).fireTreeStructureChanged (root);

		for (int i = 0; i < tree.getRowCount (); ++i)
		{
		    tree.expandRow (i);
		}
		autoFitColumn (ChangeTreeTableModel.COL_ADDED, tree.getRowCount ());
		autoFitColumn (ChangeTreeTableModel.COL_DELETED, tree.getRowCount ());
		doLayout ();
	}

	/**
	 * Lists every file of a commit tree, as gitk's file browser does.  The top
	 * level directories are expanded and the first file is selected.  A file
	 * changed by the commit shows its added and deleted lines.
	 *
	 * @param	repo
	 * 			the repository of the commit.
	 * @param	commit
	 * 			the commit whose files are listed.
	 * @param	changes
	 * 			the changes made by the commit.
	 */
	public void setTree (Repository repo, RevCommit commit, List<ChangeInfo> changes)
	{
		ChangeTreeFiles root = (ChangeTreeFiles) getTreeTableModel ().getRoot ();
		root.clear ();
		root.setLabel (CommitUtils.getName (commit));

		HashMap<String, ChangeInfo> changeMap = new HashMap<String, ChangeInfo> ();
		for (ChangeInfo info : changes)
		{
			DiffEntry entry = info.getDiffEntry ();
			if (entry.getChangeType () != DiffEntry.ChangeType.DELETE)
			{
				changeMap.put (entry.getNewPath (), info);
			}
		}

		HashMap<String, ChangeTreeDirectory> dirMap = new HashMap<String, ChangeTreeDirectory> ();
		try (TreeWalk walk = new TreeWalk (repo))
		{
			walk.addTree (commit.getTree ());
			walk.setRecursive (true);
			while (walk.next ())
			{
				String path = walk.getPathString ();
				int index = path.lastIndexOf ('/');
				ChangeTreeNode parent = getDirectory (root, dirMap, index >= 0 ? path.substring (0, index) : "");
				String name = index >= 0 ? path.substring (index + 1) : path;
				ChangeInfo info = changeMap.get (path);
				Integer added = info != null ? info.getAdded () : null;
				Integer deleted = info != null ? -info.getDeleted () : null;
				parent.add (new ChangeTreeBlob (parent, name, path, walk.getObjectId (0), walk.getRawMode (0), added, deleted));
			}
		}
		catch (IOException ex)
		{
			// a file that cannot be read is left out; the files read so far stay listed
		}

		((ChangeTreeTableModel)getTreeTableModel ()).fireTreeStructureChanged (root);

		tree.expandRow (0);
		for (int row = 1; row < tree.getRowCount (); ++row)
		{
			TreePath path = tree.getPathForRow (row);
			if (path.getPathCount () == 2 && path.getLastPathComponent () instanceof ChangeTreeDirectory)
			{
				tree.expandRow (row);
			}
		}
		for (int row = 0; row < tree.getRowCount (); ++row)
		{
			if (tree.getPathForRow (row).getLastPathComponent () instanceof ChangeTreeBlob)
			{
				getSelectionModel ().setSelectionInterval (row, row);
				break;
			}
		}
		autoFitColumn (ChangeTreeTableModel.COL_ADDED, tree.getRowCount ());
		autoFitColumn (ChangeTreeTableModel.COL_DELETED, tree.getRowCount ());
		doLayout ();
	}

	/**
	 * @return	the directory node of a directory path, created with its parents.
	 */
	private static ChangeTreeNode getDirectory (ChangeTreeNode root, HashMap<String, ChangeTreeDirectory> dirMap, String dir)
	{
		if (dir.isEmpty ())
			return root;
		ChangeTreeDirectory node = dirMap.get (dir);
		if (node == null)
		{
			int index = dir.lastIndexOf ('/');
			String name = index >= 0 ? dir.substring (index + 1) : dir;
			ChangeTreeNode parent = getDirectory (root, dirMap, index >= 0 ? dir.substring (0, index) : "");
			node = new ChangeTreeDirectory (parent, name);
			parent.add (node);
			dirMap.put (dir, node);
		}
		return node;
	}

	/**
	 * @return	the selected node, or null.
	 */
	public ChangeTreeNode getSelectedNode ()
	{
		int row = getSelectedRow ();
		if (row < 0)
			return null;
		return (ChangeTreeNode)getModel ().getValueAt (row, 0);
	}

	public String getSelectedNodeHtml (Controller controller)
	{
		int row = getSelectedRow ();
		if (row < 0)
			return null;
		ChangeTreeNode cn = (ChangeTreeNode)getModel ().getValueAt (row, 0);
		return cn.getHtml (controller);
	}
}
