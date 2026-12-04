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
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.FlowLayout;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.*;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.eclipse.jgit.lib.ObjectId;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Debug;
import org.yuanheng.jgvt.GitRepo;
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.Messages;
import org.yuanheng.jgvt.RecentRepos;
import org.yuanheng.jgvt.export.*;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTGraphComponent;
import org.yuanheng.jgvt.gui.graph.GVTSelectionListener;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * This class handle all GUI related property settings.
 *
 * @author Heng Yuan
 */
public class GUI
{
	private final static String TITLE = Messages.get ("app.title");
	private static int TOOLTIP_DELAY = 100;

	private final Controller m_controller;
	private final JFrame m_frame;
	private JMenuBar m_menuBar;
	private JMenu m_recentMenu;
	private JToolBar m_toolBar;
	private final StatusBar m_statusBar;
	private GVTGraph m_graph;
	private GVTGraphComponent m_graphComp;
	private CommitPane m_propertyPane;
	private JSplitPane m_splitPane;
	private boolean m_splitPaneSetup;
	private JFileChooser m_exportFileChooser;
	/** the DOT export, shared by the export dialog and Export Visible Graph, so that they use the same options. */
	private final DotFileFilter m_dotFilter = new DotFileFilter ();
	private RememberButton m_rememberButton;
	private JLabel m_fetchLabel;
	private LoadingLayerUI m_loadingUI;
	private JLayer<JComponent> m_graphLayer;
	private SearchDialog m_searchDialog;
	private JDialog m_preferenceDialog;
	private JDialog m_editListDialog;
	private ListDialog m_listBranchDialog;
	private ListDialog m_listTagDialog;
	private JDialog m_branchLogDialog;

	private boolean m_filtered;
	private String m_branch;
	private String m_file;
	private String m_repo;

	private Action m_exitAction = new AbstractAction (Messages.get ("action.exit"))
	{
		private static final long serialVersionUID = 5063205298749002856L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'x');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			System.exit (0);
		}
	};

	private ActionListener m_exportListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			JFileChooser chooser = getExportFileChooser ();
			if (chooser.showSaveDialog (m_frame) == JFileChooser.APPROVE_OPTION)
			{
				ExportFileFilter filter = (ExportFileFilter) chooser.getFileFilter ();
				String ext = filter.getExtension ();
				File file = chooser.getSelectedFile ();
				if (!file.getName ().endsWith (ext))
				{
					file = new File (file.getPath () + ext);
				}

				try
				{
					filter.save (m_controller, file);
				}
				catch (Exception ex)
				{
					Debug.printStackTrace (ex);
					String msg = ex.getMessage ();
					JOptionPane.showMessageDialog (m_frame, msg, Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
				}
			}
		}
	};

	private Action m_openRepoAction = new AbstractAction (Messages.get ("action.openRepo"))
	{
		private static final long serialVersionUID = 6185236342251207433L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("tip.openRepo"));
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_O, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			openRepository ();
		}
	};

	private Action m_openUrlAction = new AbstractAction (Messages.get ("action.openUrl"))
	{
		private static final long serialVersionUID = -3390212463478852817L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("tip.openUrl"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			openUrl ();
		}
	};

	private Action m_preferenceAction = new AbstractAction (Messages.get ("action.preferences"))
	{
		private static final long serialVersionUID = -1756402293339927940L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (m_preferenceDialog == null)
			{
				m_preferenceDialog = new PreferenceDialog (m_controller, m_frame);
			}
			m_preferenceDialog.setLocationRelativeTo (m_frame);
			m_preferenceDialog.setVisible (true);
		}
	};

	private Action m_exportAction = new AbstractAction ()
	{
		private static final long serialVersionUID = -3891179358209369117L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.export"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_exportListener.actionPerformed (e);
		}
	};

	private Action m_exportAction2 = new AbstractAction (Messages.get ("action.export"))
	{
		private static final long serialVersionUID = -7051858706222087355L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'e');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_exportListener.actionPerformed (e);
		}
	};

	private Action m_exportVisibleAction = new AbstractAction (Messages.get ("action.exportVisible"))
	{
		private static final long serialVersionUID = 3412287654019833251L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("tip.exportVisible"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			exportVisible ();
		}
	};

	private Action m_fetchAction = new AbstractAction (Messages.get ("action.fetch"))
	{
		private static final long serialVersionUID = -2716390147312876143L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("tip.fetch"));
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_F5, InputEvent.SHIFT_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_controller.startFetch ();
		}
	};

	private final JLabel m_fileBarLabel = new JLabel (" ");
	private final JPanel m_fileBar = new JPanel (new FlowLayout (FlowLayout.LEFT, 8, 4));

	private Action m_cancelFileAction = new AbstractAction (Messages.get ("action.cancelFile"))
	{
		private static final long serialVersionUID = 6197630154226841913L;

		{
			setEnabled (false);
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_controller.cancelFileHistory ();
		}
	};

	private final JLabel m_basedOnLabel = new JLabel (" ");
	private final JPanel m_basedOnBar = new JPanel (new FlowLayout (FlowLayout.LEFT, 8, 4));

	private Action m_showAllCommitsAction = new AbstractAction (Messages.get ("action.exitFilter"))
	{
		private static final long serialVersionUID = -2259480343817446137L;

		{
			setEnabled (false);
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_controller.showAllCommits ();
		}
	};

	private Action m_refreshAction = new AbstractAction (Messages.get ("action.refresh"))
	{
		private static final long serialVersionUID = 3415698093054735622L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'r');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_F5, 0));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_controller.refresh ();
		}
	};

	private Action m_editListAction = new AbstractAction (Messages.get ("action.editList"))
	{
		private static final long serialVersionUID = -2363655691891537720L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'s');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (m_editListDialog == null)
			{
				m_editListDialog = new EditListDialog (m_frame, m_controller);
				m_editListDialog.setLocationRelativeTo (m_frame);
			}
			m_editListDialog.setVisible (true);
		}
	};

	private Action m_branchLogAction = new AbstractAction (Messages.get ("action.branchLog"))
	{
		private static final long serialVersionUID = 2439092079745308557L;

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (m_branchLogDialog == null)
			{
				m_branchLogDialog = new BranchLogDialog (m_frame, m_controller);
				m_branchLogDialog.setLocationRelativeTo (m_frame);
			}
			m_branchLogDialog.setVisible (true);
		}
	};

	private Action m_rememberAction = new AbstractAction (Messages.get ("action.remember"))
	{
		private static final long serialVersionUID = 3415698093054735622L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'r');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_R, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (!m_controller.remember ())
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.noSelected"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private Action m_clearRememberAction = new AbstractAction (Messages.get ("action.clearRemember"))
	{
		private static final long serialVersionUID = -1447129537275798612L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'m');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_controller.clearRemember ();
		}
	};

	private Action m_locateRememberAction = new AbstractAction (Messages.get ("action.locateRemember"))
	{
		private static final long serialVersionUID = -2363655691891537720L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'l');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (!m_controller.locateRemember ())
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.noRemembered"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private Action m_compareRememberAction = new AbstractAction (Messages.get ("action.compareRemember"))
	{
		private static final long serialVersionUID = 2439092079745308557L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'c');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_C, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			if (!m_controller.hasRememberNode ())
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.noRemembered"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
				return;
			}
			if (!m_controller.hasSelectedNode ())
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.noSelected"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
				return;
			}
			if (!m_controller.compareToRemember ())
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.unableCompare"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private ActionListener m_searchListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			try
			{
				if (m_searchDialog == null)
				{
					m_searchDialog = new SearchDialog (m_frame, Messages.get ("title.commits"), m_controller);
				}
				m_searchDialog.setLocationRelativeTo (m_frame);
				m_searchDialog.setVisible (true);
			}
			catch (Exception ex)
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.unableCommitList"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private Action m_searchCommitAction = new AbstractAction ()
	{
		private static final long serialVersionUID = 5495164556562597316L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.searchCommits"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchListener.actionPerformed (e);
		}
	};

	private Action m_searchCommitAction2 = new AbstractAction (Messages.get ("action.searchCommits"))
	{
		private static final long serialVersionUID = -3123479739031644852L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'c');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchListener.actionPerformed (e);
		}
	};

	private ActionListener m_searchBranchListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			try
			{
				if (m_listBranchDialog == null)
				{
					m_listBranchDialog = new ListDialog (m_frame, Messages.get ("title.branches"), m_controller, m_controller.getBranchList ());
				}
				m_listBranchDialog.setLocationRelativeTo (m_frame);
				m_listBranchDialog.setVisible (true);
			}
			catch (Exception ex)
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.unableBranchList"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private Action m_searchBranchAction = new AbstractAction ()
	{
		private static final long serialVersionUID = -3081431635785233383L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.searchBranches"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchBranchListener.actionPerformed (e);
		}
	};

	private Action m_searchBranchAction2 = new AbstractAction (Messages.get ("action.searchBranches"))
	{
		private static final long serialVersionUID = -1510278584367430303L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'b');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchBranchListener.actionPerformed (e);
		}
	};

	private ActionListener m_searchTagListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			try
			{
				if (m_listTagDialog == null)
				{
					m_listTagDialog = new ListDialog (m_frame, Messages.get ("title.tags"), m_controller, m_controller.getTagList ());
				}
				m_listTagDialog.setLocationRelativeTo (m_frame);
				m_listTagDialog.setVisible (true);
			}
			catch (Exception ex)
			{
				JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.unableTagList"), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			}
		}
	};

	private Action m_searchTagAction = new AbstractAction ()
	{
		private static final long serialVersionUID = -5545585336599216782L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.searchTags"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchTagListener.actionPerformed (e);
		}
	};

	private Action m_searchTagAction2 = new AbstractAction (Messages.get ("action.searchTags"))
	{
		private static final long serialVersionUID = -5229584358642625498L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'t');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_searchTagListener.actionPerformed (e);
		}
	};

	private ActionListener m_zoomInListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_graphComp.zoomIn ();
		}
	};

	private Action m_zoomInAction = new AbstractAction ()
	{
		private static final long serialVersionUID = -7620237457388167152L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.zoomIn"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomInListener.actionPerformed (e);
		}
	};

	private Action m_zoomInAction2 = new AbstractAction (Messages.get ("action.zoomIn"))
	{
		private static final long serialVersionUID = -3438718584546464839L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'i');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_PLUS, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomInListener.actionPerformed (e);
		}
	};

	private ActionListener m_zoomOutListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_graphComp.zoomOut ();
		}
	};

	private Action m_zoomOutAction = new AbstractAction ()
	{
		private static final long serialVersionUID = 1245038749655657265L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.zoomOut"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomOutListener.actionPerformed (e);
		}
	};

	private Action m_zoomOutAction2 = new AbstractAction (Messages.get ("action.zoomOut"))
	{
		private static final long serialVersionUID = -482961184150515444L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'o');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_MINUS, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomOutListener.actionPerformed (e);
		}
	};

	private ActionListener m_zoomResetListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_graphComp.zoomTo (1.0, true);
		}
	};

	private Action m_zoomResetAction = new AbstractAction ()
	{
		private static final long serialVersionUID = -5649817480346963149L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.zoomReset"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomResetListener.actionPerformed (e);
		}
	};

	private Action m_zoomResetAction2 = new AbstractAction (Messages.get ("action.zoomReset"))
	{
		private static final long serialVersionUID = 8070169564849661643L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'r');
			putValue (Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke (KeyEvent.VK_0, InputEvent.CTRL_MASK));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_zoomResetListener.actionPerformed (e);
		}
	};

	private ActionListener m_aboutListener = new ActionListener ()
	{
		@Override
		public void actionPerformed (ActionEvent e)
		{
			AboutDialog dialog = new AboutDialog (m_frame);
			dialog.setLocationRelativeTo (m_frame);
			dialog.setVisible (true);
		}
	};

	private Action m_aboutAction = new AbstractAction ()
	{
		private static final long serialVersionUID = 7089364664624793507L;

		{
			putValue (Action.SHORT_DESCRIPTION, Messages.get ("action.about"));
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_aboutListener.actionPerformed (e);
		}
	};

	private Action m_aboutAction2 = new AbstractAction (Messages.get ("action.about"))
	{
		private static final long serialVersionUID = -1495062852291512816L;

		{
			putValue (Action.MNEMONIC_KEY, (int)'a');
		}

		@Override
		public void actionPerformed (ActionEvent e)
		{
			m_aboutListener.actionPerformed (e);
		}
	};

	private GVTSelectionListener m_selectNodeListener = new GVTSelectionListener ()
	{
		@Override
		public void nodeSelected (RelationNode node)
		{
			m_controller.select (node, false);
		}
	};

	public GUI (Controller controller)
	{
		m_controller = controller;
		Theme.apply (Main.pref.getTheme ());

		m_frame = new JFrame ();
		m_frame.setTitle (TITLE);
		m_frame.setIconImages (AppIcon.getImages ());
		m_frame.setSize (1024, 768);

		setupActions ();
		createMenuBar ();
		m_frame.getRootPane ().setJMenuBar (m_menuBar);
		installCompareShortcut ();

		Container contentPane = m_frame.getContentPane ();
		contentPane.setLayout (new BorderLayout ());

		createToolBar ();
		m_fileBar.add (m_fileBarLabel);
		m_fileBar.add (new JButton (m_cancelFileAction));
		m_fileBar.setVisible (false);
		m_basedOnBar.add (m_basedOnLabel);
		m_basedOnBar.add (new JButton (m_showAllCommitsAction));
		m_basedOnBar.setVisible (false);
		JPanel bars = new JPanel ();
		bars.setLayout (new BoxLayout (bars, BoxLayout.Y_AXIS));
		bars.add (m_fileBar);
		bars.add (m_basedOnBar);
		JPanel north = new JPanel (new BorderLayout ());
		north.add (m_toolBar, BorderLayout.NORTH);
		north.add (bars, BorderLayout.SOUTH);
		contentPane.add (north, BorderLayout.NORTH);

		m_statusBar = new StatusBar ();

		createGraphComp (controller);
		createPropertyPane ();

		// disable status bar for now
//		contentPane.add (m_statusBar, BorderLayout.SOUTH);

		m_splitPane = new JSplitPane (JSplitPane.VERTICAL_SPLIT, m_graphLayer, m_propertyPane);
		m_splitPane.setResizeWeight (1);
		contentPane.add (m_splitPane, BorderLayout.CENTER);
		contentPane.addComponentListener (new ComponentAdapter ()
		{
			@Override
			public void componentResized (ComponentEvent e)
			{
				if (!m_splitPaneSetup)
				{
					m_splitPaneSetup = true;
					m_splitPane.setDividerLocation (0.7);
				}
			}
		});

		ToolTipManager.sharedInstance ().setInitialDelay (TOOLTIP_DELAY);

		setRepoOpen (controller.getGitRepo () != null);
		controller.setGUI (this);
	}

	/**
	 * Enables the actions that need a repository.  Without one, jgvt only
	 * offers File > Open.
	 *
	 * @param	open
	 *			true if a repository is open.
	 */
	public void setRepoOpen (boolean open)
	{
		m_fetchAction.setEnabled (open);
		m_refreshAction.setEnabled (open);
		m_editListAction.setEnabled (open);
		m_exportAction.setEnabled (open);
		m_exportAction2.setEnabled (open);
		m_exportVisibleAction.setEnabled (open);
		m_searchCommitAction.setEnabled (open);
		m_searchCommitAction2.setEnabled (open);
		m_searchBranchAction.setEnabled (open);
		m_searchBranchAction2.setEnabled (open);
		m_searchTagAction.setEnabled (open);
		m_searchTagAction2.setEnabled (open);
		m_rememberAction.setEnabled (open);
		m_clearRememberAction.setEnabled (open);
		m_locateRememberAction.setEnabled (open);
		m_compareRememberAction.setEnabled (open);
	}

	private void openRepository ()
	{
		JFileChooser chooser = new JFileChooser ();
		chooser.setDialogTitle (Messages.get ("title.openRepo"));
		chooser.setFileSelectionMode (JFileChooser.DIRECTORIES_ONLY);
		if (chooser.showOpenDialog (m_frame) != JFileChooser.APPROVE_OPTION)
			return;

		openDirectory (chooser.getSelectedFile ());
	}

	/**
	 * Saves the part of the graph on screen, as SVG or PNG.  The file type is
	 * chosen by the file filter.
	 */
	private void exportVisible ()
	{
		JFileChooser chooser = new JFileChooser (Main.pref.getExportDirectory ());
		chooser.setDialogTitle (Messages.get ("title.exportVisible"));
		FileNameExtensionFilter svg = new FileNameExtensionFilter (Messages.get ("filter.svg"), "svg");
		FileNameExtensionFilter png = new FileNameExtensionFilter (Messages.get ("filter.png"), "png");
		FileNameExtensionFilter dot = new FileNameExtensionFilter (Messages.get ("filter.dot"), "dot");
		chooser.setAcceptAllFileFilterUsed (false);
		chooser.addChoosableFileFilter (svg);
		chooser.addChoosableFileFilter (dot);
		chooser.addChoosableFileFilter (png);
		chooser.setFileFilter (svg);
		if (chooser.showSaveDialog (m_frame) != JFileChooser.APPROVE_OPTION)
			return;

		FileFilter selected = chooser.getFileFilter ();
		boolean isPng = selected == png;
		boolean isDot = selected == dot;
		String ext = isPng ? ".png" : isDot ? ".dot" : ".svg";
		File file = chooser.getSelectedFile ();
		if (!file.getName ().endsWith (ext))
		{
			file = new File (file.getPath () + ext);
		}
		try
		{
			if (isPng)
			{
				ScreenExport.savePng (m_graphComp, file);
			}
			else if (isDot)
			{
				ScreenExport.saveDot (m_graphComp, file, m_controller.getRelationTree (), m_dotFilter.getOptions (), Main.pref.getExportNodes ());
			}
			else
			{
				ScreenExport.saveSvg (m_graphComp, file, Main.pref.getExportNodes ());
			}
		}
		catch (Exception ex)
		{
			Debug.printStackTrace (ex);
			JOptionPane.showMessageDialog (m_frame, ex.getMessage (), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
		}
	}

	/** fills the Recent Repositories menu with the list as it is now. */
	private void updateRecentMenu ()
	{
		m_recentMenu.removeAll ();
		List<String> entries = RecentRepos.getEntries ();
		if (entries.isEmpty ())
		{
			JMenuItem none = new JMenuItem (Messages.get ("msg.none"));
			none.setEnabled (false);
			m_recentMenu.add (none);
		}
		for (String entry : entries)
		{
			JMenuItem item = new JMenuItem (RecentRepos.valueOf (entry));
			item.addActionListener (e -> openRecent (entry));
			m_recentMenu.add (item);
		}
		m_recentMenu.addSeparator ();
		JMenuItem clear = new JMenuItem (Messages.get ("action.clearRecent"));
		clear.setEnabled (!entries.isEmpty ());
		clear.addActionListener (e -> RecentRepos.clear ());
		m_recentMenu.add (clear);
	}

	/** opens a directory or clones a URL from the Recent Repositories menu. */
	private void openRecent (String entry)
	{
		String value = RecentRepos.valueOf (entry);
		if (RecentRepos.isUrl (entry))
		{
			cloneRepository (value);
			return;
		}
		File dir = new File (value);
		if (!dir.isDirectory ())
		{
			RecentRepos.remove (entry);
			JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.repoGone") + "\n" + value, Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			return;
		}
		openDirectory (dir);
	}

	private void openDirectory (File dir)
	{
		GitRepo gitRepo;
		try
		{
			gitRepo = new GitRepo (dir);
		}
		catch (Exception ex)
		{
			JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.notRepo") + "\n" + dir.getPath (), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
			return;
		}

		GitRepo current = m_controller.getGitRepo ();
		if (current != null && !current.isTemporary () && current.getRoot ().equals (gitRepo.getRoot ()))
		{
			// already open
			try
			{
				gitRepo.close ();
			}
			catch (Exception ex)
			{
				Debug.printStackTrace (ex);
			}
			return;
		}
		m_controller.openRepo (gitRepo, Main.pref.getAutoFetch ());
		resetSearchDialog ();
	}

	private void openUrl ()
	{
		// editable, so that a new URL can be typed; the earlier URLs are offered
		JComboBox<String> input = new JComboBox<String> (RecentRepos.getUrls ().toArray (new String[0]));
		input.setEditable (true);
		int result = JOptionPane.showConfirmDialog (m_frame, new Object[] { Messages.get ("label.repoUrl"), input },
													Messages.get ("title.openUrl"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (result != JOptionPane.OK_OPTION)
			return;
		Object item = input.getEditor ().getItem ();
		String url = item == null ? "" : item.toString ().trim ();
		if (url.length () == 0)
			return;
		cloneRepository (url);
	}

	/**
	 * Clones a repository on a background thread, showing a dialog with
	 * the progress until the clone finishes or is cancelled.
	 */
	private void cloneRepository (final String url)
	{
		final GitRepo.CloneMonitor monitor = new GitRepo.CloneMonitor ();
		final JDialog dialog = new JDialog (m_frame, Messages.get ("title.cloning"), true);
		dialog.setDefaultCloseOperation (WindowConstants.DO_NOTHING_ON_CLOSE);

		final JLabel status = new JLabel (Messages.get ("msg.cloning", url));
		JProgressBar bar = new JProgressBar ();
		bar.setIndeterminate (true);
		JButton cancel = new JButton (Messages.get ("action.cancel"));
		cancel.addActionListener (e -> monitor.cancel ());

		JPanel content = new JPanel (new BorderLayout (8, 8));
		content.setBorder (BorderFactory.createEmptyBorder (12, 12, 12, 12));
		content.add (status, BorderLayout.NORTH);
		content.add (bar, BorderLayout.CENTER);
		content.add (cancel, BorderLayout.SOUTH);
		dialog.setContentPane (content);
		dialog.pack ();
		dialog.setLocationRelativeTo (m_frame);

		final Timer timer = new Timer (200, e -> status.setText (monitor.getTask () + ": " + url));

		SwingWorker<GitRepo, Void> worker = new SwingWorker<GitRepo, Void> ()
		{
			@Override
			protected GitRepo doInBackground () throws Exception
			{
				return GitRepo.cloneUrl (url, monitor);
			}

			@Override
			protected void done ()
			{
				timer.stop ();
				dialog.dispose ();
				try
				{
					m_controller.openRepo (get (), false);
					resetSearchDialog ();
				}
				catch (ExecutionException ex)
				{
					if (monitor.isCancelled ())
						return;
					Throwable cause = ex.getCause () == null ? ex : ex.getCause ();
					JOptionPane.showMessageDialog (m_frame, Messages.get ("msg.unableOpen", url) + ":\n" + cause.getMessage (), Messages.get ("title.error"), JOptionPane.ERROR_MESSAGE);
				}
				catch (InterruptedException ex)
				{
					Thread.currentThread ().interrupt ();
				}
			}
		};

		timer.start ();
		worker.execute ();
		// modal: returns when the worker disposes the dialog
		dialog.setVisible (true);
	}

	private void setupActions ()
	{
		Icons icons = Icons.getInstance ();

		m_exportAction.putValue (Action.SMALL_ICON, icons.SAVE);
		m_exportAction2.putValue (Action.SMALL_ICON, icons.SAVE_SMALL);
		m_searchCommitAction.putValue (Action.SMALL_ICON, icons.SEARCH);
		m_searchCommitAction2.putValue (Action.SMALL_ICON, icons.SEARCH_SMALL);
		m_searchBranchAction.putValue (Action.SMALL_ICON, icons.SEARCHBRANCH);
		m_searchBranchAction2.putValue (Action.SMALL_ICON, icons.SEARCHBRANCH_SMALL);
		m_searchTagAction.putValue (Action.SMALL_ICON, icons.SEARCHTAG);
		m_searchTagAction2.putValue (Action.SMALL_ICON, icons.SEARCHTAG_SMALL);
		m_zoomInAction.putValue (Action.SMALL_ICON, icons.ZOOMIN);
		m_zoomInAction2.putValue (Action.SMALL_ICON, icons.ZOOMIN_SMALL);
		m_zoomOutAction.putValue (Action.SMALL_ICON, icons.ZOOMOUT);
		m_zoomOutAction2.putValue (Action.SMALL_ICON, icons.ZOOMOUT_SMALL);
		m_zoomResetAction.putValue (Action.SMALL_ICON, icons.ZOOMRESET);
		m_zoomResetAction2.putValue (Action.SMALL_ICON, icons.ZOOMRESET_SMALL);
		m_aboutAction.putValue (Action.SMALL_ICON, icons.ABOUT);
		m_aboutAction2.putValue (Action.SMALL_ICON, icons.ABOUT_SMALL);
	}

	/**
	 * Makes Ctrl+C compare the selected commit with the remembered one.  A menu
	 * accelerator is not enough: a focused table, tree or graph may take the key
	 * first.  Text fields keep Ctrl+C for copying text.
	 */
	private void installCompareShortcut ()
	{
		KeyboardFocusManager.getCurrentKeyboardFocusManager ().addKeyEventDispatcher (new KeyEventDispatcher ()
		{
			@Override
			public boolean dispatchKeyEvent (KeyEvent e)
			{
				if (e.getID () != KeyEvent.KEY_PRESSED || e.getKeyCode () != KeyEvent.VK_C ||
					e.getModifiersEx () != InputEvent.CTRL_DOWN_MASK)
					return false;
				Component c = e.getComponent ();
				if (c == null || c instanceof javax.swing.text.JTextComponent)
					return false;
				if (SwingUtilities.getWindowAncestor (c) != m_frame)
					return false;
				if (!m_compareRememberAction.isEnabled () || !m_controller.hasRememberNode ())
					return false;
				m_compareRememberAction.actionPerformed (null);
				return true;
			}
		});
	}

	private void createMenuBar ()
	{
		m_menuBar = new JMenuBar ();

		JMenu menu;
		JMenu subMenu;

		menu = new JMenu (Messages.get ("menu.file"));
		menu.setMnemonic ('F');
		menu.add (new JMenuItem (m_openRepoAction));
		menu.add (new JMenuItem (m_openUrlAction));
		m_recentMenu = new JMenu (Messages.get ("menu.recent"));
		m_recentMenu.addMenuListener (new MenuListener ()
		{
			@Override
			public void menuSelected (MenuEvent e)
			{
				updateRecentMenu ();
			}

			@Override
			public void menuDeselected (MenuEvent e)
			{
			}

			@Override
			public void menuCanceled (MenuEvent e)
			{
			}
		});
		menu.add (m_recentMenu);
		menu.addSeparator ();
		menu.add (new JMenuItem (m_exportAction2));
		menu.add (new JMenuItem (m_exportVisibleAction));
		menu.addSeparator ();
		menu.add (new JMenuItem (m_preferenceAction));
		menu.addSeparator ();
		menu.add (new JMenuItem (m_exitAction));
		m_menuBar.add (menu);

		menu = new JMenu (Messages.get ("menu.graph"));
		menu.setMnemonic ('G');
		menu.add (new JMenuItem (m_refreshAction));
		menu.add (new JMenuItem (m_fetchAction));
		menu.addSeparator ();
		menu.add (new JMenuItem (m_editListAction));
		menu.addSeparator ();
		menu.add (new JMenuItem (m_cancelFileAction));
		menu.add (new JMenuItem (m_showAllCommitsAction));
		m_menuBar.add (menu);

		menu = new JMenu (Messages.get ("menu.search"));
		menu.setMnemonic ('R');
		menu.add (new JMenuItem (m_searchCommitAction2));
		menu.add (new JMenuItem (m_searchBranchAction2));
		menu.add (new JMenuItem (m_searchTagAction2));
		m_menuBar.add (menu);

		menu = new JMenu (Messages.get ("menu.compare"));
		menu.setMnemonic ('C');
		menu.add (new JMenuItem (m_rememberAction));
		menu.add (new JMenuItem (m_clearRememberAction));
		menu.add (new JMenuItem (m_locateRememberAction));
		menu.add (new JMenuItem (m_compareRememberAction));
		m_menuBar.add (menu);

		menu = new JMenu (Messages.get ("menu.zoom"));
		menu.setMnemonic ('Z');
		menu.add (new JMenuItem (m_zoomInAction2));
		menu.add (new JMenuItem (m_zoomOutAction2));
		menu.add (new JMenuItem (m_zoomResetAction2));
		m_menuBar.add (menu);

		menu = new JMenu (Messages.get ("menu.help"));
		menu.setMnemonic ('H');
		subMenu = new JMenu (Messages.get ("menu.debug"));
		subMenu.add (new JMenuItem (m_branchLogAction));
		menu.add (subMenu);
		menu.add (new JMenuItem (m_aboutAction2));
		m_menuBar.add (menu);
	}

	private void createToolBar ()
	{
		m_toolBar = new JToolBar ();
		m_toolBar.setFloatable (false);
		m_toolBar.add (new ToolBarButton (m_exportAction));
		m_toolBar.addSeparator ();
		m_toolBar.add (new ToolBarButton (m_searchCommitAction));
		m_toolBar.add (new ToolBarButton (m_searchBranchAction));
		m_toolBar.add (new ToolBarButton (m_searchTagAction));
		m_toolBar.addSeparator ();
		m_toolBar.add (new ToolBarButton (m_zoomInAction));
		m_toolBar.add (new ToolBarButton (m_zoomOutAction));
		m_toolBar.add (new ToolBarButton (m_zoomResetAction));
		m_toolBar.addSeparator ();
		m_toolBar.add (new ToolBarButton (m_aboutAction));
		m_toolBar.addSeparator ();
		m_rememberButton = new RememberButton (m_controller);
		m_toolBar.add (m_rememberButton);
		m_toolBar.add (Box.createHorizontalStrut (12));
		m_fetchLabel = new JLabel ();
		m_fetchLabel.setVisible (false);
		m_toolBar.add (m_fetchLabel);
	}

	/**
	 * Shows the state of the background fetch in the tool bar.
	 *
	 * @param	running
	 *			true while fetching.
	 * @param	errors
	 *			the errors of a finished fetch, or null.
	 */
	public void setFetchStatus (boolean running, List<String> errors)
	{
		m_fetchAction.setEnabled (!running);
		if (running)
		{
			m_fetchLabel.setText (Messages.get ("msg.fetching"));
			m_fetchLabel.setForeground (UIManager.getColor ("Label.foreground"));
			m_fetchLabel.setToolTipText (Messages.get ("tip.fetching"));
			m_fetchLabel.setVisible (true);
		}
		else if (errors != null && errors.size () > 0)
		{
			StringBuilder builder = new StringBuilder ("<html>");
			for (String error : errors)
			{
				builder.append (escapeHtml (error)).append ("<br/>");
			}
			m_fetchLabel.setText (Messages.get ("msg.fetchFailed"));
			m_fetchLabel.setForeground (Theme.getErrorForeground ());
			m_fetchLabel.setToolTipText (builder.toString ());
			m_fetchLabel.setVisible (true);
		}
		else
		{
			m_fetchLabel.setVisible (false);
		}
	}

	private static String escapeHtml (String s)
	{
		if (s == null)
			return "";
		return s.replace ("&", "&amp;").replace ("<", "&lt;").replace (">", "&gt;");
	}

	private void createGraphComp (Controller controller)
	{
		m_graph = new GVTGraph ();
		m_graphComp = new GVTGraphComponent (controller, m_graph);
		m_graphComp.addSelectionListener (m_selectNodeListener);
		// covers the graph with the loading progress
		m_loadingUI = new LoadingLayerUI ();
		m_graphLayer = new JLayer<JComponent> (m_graphComp, m_loadingUI);
	}

	private void createPropertyPane ()
	{
		m_propertyPane = new CommitPane (m_controller);
	}

	public void setVisible (boolean visible)
	{
		m_frame.setLocationRelativeTo (null);
		m_frame.setVisible (visible);
	}

	/**
	 * This is a simple utility to wait for the JFrame to be closed.
	 *
	 * @throws Exception
	 *             in case of error.
	 */
	public void waitForClose () throws Exception
	{
		final Object lock = new Object ();

		// start a thread that detects if the JFrame is closed.
		Thread detectThread = new Thread ()
		{
			@Override
			public void run ()
			{
				synchronized (lock)
				{
					while (m_frame.isVisible ())
					{
						try
						{
							lock.wait ();
						}
						catch (Exception ex)
						{
						}
					}
				}
			}
		};
		detectThread.start ();

		// notify detect thread if the frame is closed.
		m_frame.addWindowListener (new WindowAdapter ()
		{
			@Override
			public void windowClosing (WindowEvent e)
			{
				synchronized (lock)
				{
					m_frame.setVisible (false);
					lock.notify ();
				}
			}
		});

		detectThread.join ();
	}

	public StatusBar getStatusbar ()
	{
		return m_statusBar;
	}

	public void setRoot (String repo)
	{
		m_repo = repo;
		m_statusBar.setRoot (repo);
		m_frame.setTitle (computeTitle ());
	}

	public void setBranch (String branch)
	{
		m_branch = branch;
		m_statusBar.setBranch (branch);
		m_frame.setTitle (computeTitle ());
	}

	public void setFile (String file)
	{
		m_file = file;
		boolean shown = file != null && file.length () > 0;
		m_cancelFileAction.setEnabled (shown);
		m_fileBarLabel.setText (shown ? Messages.get ("msg.fileBar", file) : " ");
		m_fileBar.setVisible (shown);
		m_statusBar.setFile (file);
		m_frame.setTitle (computeTitle ());
	}

	/**
	 * Shows the bar for the commits based on a base commit.
	 *
	 * @param	name
	 *			the name of the base commit, or null when all commits are shown.
	 */
	public void setFilterMode (String description)
	{
		boolean shown = description != null;
		m_showAllCommitsAction.setEnabled (shown);
		m_basedOnLabel.setText (shown ? Messages.get ("msg.filterMode", description) : " ");
		m_basedOnBar.setVisible (shown);
	}

	/** clears the search dialog after a repository is opened, which clears the filter. */
	private void resetSearchDialog ()
	{
		if (m_searchDialog != null)
			m_searchDialog.reset ();
		if (m_listBranchDialog != null)
			m_listBranchDialog.reset ();
		if (m_listTagDialog != null)
			m_listTagDialog.reset ();
	}

	/**
	 * Shows in the title whether the tree is built from a commit filter.
	 *
	 * @param	filtered
	 *			true if a commit filter is in effect.
	 */
	public void setFiltered (boolean filtered)
	{
		m_filtered = filtered;
		m_frame.setTitle (computeTitle ());
	}

	public GVTGraphComponent getGraphComponent ()
	{
		return m_graphComp;
	}

	public GVTGraph getGraph ()
	{
		return m_graph;
	}

	/**
	 * Disables the graph panel and shows the loading progress on it.
	 *
	 * @param	progress
	 *			the progress to show.
	 * @param	delay
	 *			milliseconds before the progress is shown.
	 */
	public void showLoadProgress (Controller.LoadProgress progress, int delay)
	{
		String name = m_repo == null ? null : new File (m_repo).getName ();
		String title = (name == null || name.length () == 0) ? Messages.get ("msg.loadingRepo") : Messages.get ("msg.loading", name);
		m_loadingUI.start (progress, title, delay);
	}

	/**
	 * Removes the loading progress and enables the graph panel.
	 */
	public void hideLoadProgress ()
	{
		m_loadingUI.stop ();
	}

	/**
	 * @return	true if the loading progress is shown.
	 */
	public boolean isLoadProgressShown ()
	{
		return m_loadingUI.isShown ();
	}

	public void showError (String message, Throwable t)
	{
		String detail = t == null ? null : t.getMessage ();
		if (detail == null && t != null)
			detail = t.toString ();
		JOptionPane.showMessageDialog (m_frame, detail == null ? message : message + "\n" + detail, TITLE, JOptionPane.ERROR_MESSAGE);
	}

	public void setRemembered (RelationNode node)
	{
		m_rememberButton.setNode (node);
	}

	public void select (RelationNode node, boolean center)
	{
		if (node == null)
			return;

		if (center)
		{
			m_graphComp.center (node);
		}
		else
		{
			m_graphComp.setSelectedNode (node);
		}
		m_propertyPane.select (node);
	}

	private JFileChooser getExportFileChooser ()
	{
		if (m_exportFileChooser == null)
		{
			JFileChooser chooser = new JFileChooser (Main.pref.getExportDirectory ());
			chooser.setAcceptAllFileFilterUsed (false);

			chooser.addChoosableFileFilter (m_dotFilter);
			chooser.addChoosableFileFilter (new SvgFileFilter ());

			chooser.setFileSelectionMode (JFileChooser.FILES_ONLY);
			ExportChooserAccessoryUI accessaryUI = new ExportChooserAccessoryUI (chooser);
			for (FileFilter f : chooser.getChoosableFileFilters ())
			{
				ExportFileFilter filter = (ExportFileFilter) f;
				ExportFileFilterUI ui = filter.getUI ();
				if (ui != null)
				{
					accessaryUI.addUI (filter.getExtension (), (JComponent)ui);
				}
			}
			chooser.setAccessory (accessaryUI);
			ExportFileFilter filter = (ExportFileFilter) chooser.getFileFilter ();
			accessaryUI.switchTo (filter.getExtension ());
			m_exportFileChooser = chooser;
		}
		m_exportFileChooser.setSelectedFiles (new File[] { new File ("") });	// clear the previous selected files, if any.
		return m_exportFileChooser;
	}

	private String computeTitle ()
	{
		if (m_repo == null)
			return TITLE;
		String title = "jgvt: " + m_repo + (m_filtered ? Messages.get ("title.filtered") : "");
		if (m_branch != null)
		{
			title += " [ " + m_branch + " ]";
		}
		if (m_file != null && m_file.length () > 0)
		{
			title += " - " + m_file;
		}
		return title;
	}

	public void showDiffWindow (RelationNode n1, RelationNode n2)
	{
		DiffWindow dialog = new DiffWindow (m_controller, n1, n2);
		dialog.setLocationRelativeTo (m_frame);
		dialog.setVisible (true);
	}

	/**
	 * Opens a non-modal window with the blame of a file.  Each call opens a
	 * new window.
	 */
	public void showBlameWindow (String path, ObjectId commit)
	{
		BlameWindow window = new BlameWindow (m_controller, path, commit);
		window.setLocationRelativeTo (m_frame);
		window.setVisible (true);
	}

	public JFrame getFrame ()
	{
		return m_frame;
	}
}
