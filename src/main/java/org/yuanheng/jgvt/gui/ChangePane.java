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
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.util.Collections;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.ChangeInfo;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.FileContent;
import org.yuanheng.jgvt.gui.changetree.ChangeTree;
import org.yuanheng.jgvt.gui.changetree.ChangeTreeBlob;
import org.yuanheng.jgvt.gui.changetree.ChangeTreeFiles;
import org.yuanheng.jgvt.gui.changetree.ChangeTreeNode;

/**
 * Shows the commit or the diff in one of two views.
 * <ul>
 * <li>Patch view: the changed files on the left, the patch of the selected
 * node on the right.</li>
 * <li>Tree view: every file of the commit on the left, the content of the
 * selected file on the right.  Binary files show their statistics.</li>
 * </ul>
 *
 * @author	Heng Yuan
 */
class ChangePane extends JPanel
{
	private static final long serialVersionUID = 1817444711843343803L;

	private static final String CARD_HTML = "html";
	private static final String CARD_TEXT = "text";
	private static final String CARD_CHANGES = "changes";
	private static final String CARD_ALL = "all";

	private final Controller m_controller;
	/** the changed files, shown in the Patch view. */
	private final ChangeTree m_changeTree;
	/** every file of the commit, shown in the Tree view. */
	private final ChangeTree m_allTree;
	private CardLayout m_leftLayout;
	private JPanel m_leftCards;
	private JEditorPane m_msgPane;
	private CardLayout m_cardLayout;
	private JPanel m_cards;
	private JLabel m_fileLabel;
	private JTextArea m_textArea;
	/** true for the Tree view, false for the Patch view. */
	private boolean m_treeView;
	/** the changes of the commit, which the Tree view counts lines from. */
	private List<ChangeInfo> m_changes = Collections.emptyList ();
	/** the commit whose files the Tree view lists, and the one it lists now. */
	private RevCommit m_treeCommit;
	private RevCommit m_listedCommit;
	/** the node whose view is shown. */
	private ChangeTreeNode m_shownNode;

	private final ComponentListener m_resizeListener = new ComponentAdapter ()
	{
	    @Override
		public void componentResized(ComponentEvent e)
	    {
    		((JSplitPane)e.getSource ()).setDividerLocation (0.5);
    		((JSplitPane)e.getSource ()).removeComponentListener (this);
	    }
	};

	public ChangePane (Controller controller, ChangeTreeNode root)
	{
		m_controller = controller;
		setLayout (new BorderLayout ());
		m_changeTree = new ChangeTree (root);
		m_allTree = new ChangeTree (new ChangeTreeFiles ());
		createHtmlPane ();

		m_leftLayout = new CardLayout ();
		m_leftCards = new JPanel (m_leftLayout);
		m_leftCards.add (new JScrollPane (m_changeTree), CARD_CHANGES);
		m_leftCards.add (new JScrollPane (m_allTree), CARD_ALL);

		m_cardLayout = new CardLayout ();
		m_cards = new JPanel (m_cardLayout);
		m_cards.add (new JScrollPane (m_msgPane), CARD_HTML);
		m_cards.add (createTextCard (), CARD_TEXT);

		JSplitPane splitPane = new JSplitPane (JSplitPane.HORIZONTAL_SPLIT, m_leftCards, m_cards);
		splitPane.addComponentListener (m_resizeListener);
		splitPane.setDividerLocation (0.5);
		splitPane.setResizeWeight (0.5);
		add (createViewBar (), BorderLayout.NORTH);
		add (splitPane, BorderLayout.CENTER);

		m_changeTree.getSelectionModel ().addListSelectionListener (e ->
		{
			if (!e.getValueIsAdjusting () && !m_treeView)
				showSelectedNode ();
		});
		m_allTree.getSelectionModel ().addListSelectionListener (e ->
		{
			if (!e.getValueIsAdjusting () && m_treeView)
				showSelectedNode ();
		});
	}

	/**
	 * @return	the bar with the Patch and Tree view buttons.
	 */
	private JPanel createViewBar ()
	{
		JRadioButton patchButton = new JRadioButton ("Patch", true);
		patchButton.setToolTipText ("Show the changed files and their patch");
		JRadioButton treeButton = new JRadioButton ("Tree");
		treeButton.setToolTipText ("Show every file of the commit and its content");
		ButtonGroup group = new ButtonGroup ();
		group.add (patchButton);
		group.add (treeButton);
		ActionListener listener = e -> setTreeView (treeButton.isSelected ());
		patchButton.addActionListener (listener);
		treeButton.addActionListener (listener);

		JPanel bar = new JPanel (new FlowLayout (FlowLayout.LEFT, 4, 2));
		bar.add (new JLabel ("View:"));
		bar.add (patchButton);
		bar.add (treeButton);
		return bar;
	}

	private void setTreeView (boolean treeView)
	{
		m_treeView = treeView;
		m_leftLayout.show (m_leftCards, treeView ? CARD_ALL : CARD_CHANGES);
		if (treeView)
		{
			updateAllTree ();
		}
		showSelectedNode ();
	}

	/**
	 * Sets the commit whose files the Tree view lists.  Call it after
	 * {@link #setChanges}, which gives the changes the Tree view counts from.
	 *
	 * @param	commit
	 * 			the commit.
	 */
	public void setCommit (RevCommit commit)
	{
		m_treeCommit = commit;
		if (m_treeView)
		{
			updateAllTree ();
		}
	}

	/**
	 * Lists the files of the commit, unless they are listed already.
	 */
	private void updateAllTree ()
	{
		if (m_treeCommit == null || m_treeCommit == m_listedCommit)
			return;
		m_allTree.setTree (m_controller.getGitRepo ().getRepo (), m_treeCommit, m_changes);
		m_listedCommit = m_treeCommit;
	}

	private ChangeTree currentTree ()
	{
		return m_treeView ? m_allTree : m_changeTree;
	}

	private void showSelectedNode ()
	{
		ChangeTreeNode node = currentTree ().getSelectedNode ();
		if (node != null)
		{
			m_shownNode = node;
			show (node);
		}
	}

	private void show (ChangeTreeNode node)
	{
		if (!m_treeView)
		{
			showHtml (node);
		}
		else if (node instanceof ChangeTreeBlob)
		{
			showBlob ((ChangeTreeBlob) node);
		}
		else
		{
			showText (node.toString (), "Select a file to show its content.");
		}
	}

	private void showHtml (ChangeTreeNode node)
	{
		String html = node.getHtml (m_controller);
		if (html != null)
		{
			showPage (html);
		}
	}

	private void showPage (String html)
	{
		m_msgPane.setText (html);
		m_msgPane.setCaretPosition (0);
		m_cardLayout.show (m_cards, CARD_HTML);
	}

	/**
	 * Shows the content of a file.  Binary files show their statistics instead.
	 */
	private void showBlob (ChangeTreeBlob blob)
	{
		FileContent content = FileContent.loadBlob (m_controller.getGitRepo ().getRepo (),
				blob.getPath (), blob.getObjectId (), blob.getMode ());
		if (content.isBinary ())
		{
			showPage (CommitUtils.getBinaryComment (content));
			return;
		}
		String text = content.getText ();
		showText (content.getPath (), text != null ? text : content.getMessage ());
	}

	private void showText (String label, String text)
	{
		m_fileLabel.setText (label);
		m_textArea.setText (text);
		m_textArea.setCaretPosition (0);
		m_cardLayout.show (m_cards, CARD_TEXT);
	}

	/**
	 * Re-renders the view with the style sheet of a new theme.
	 */
	@Override
	public void updateUI ()
	{
		super.updateUI ();
		// Called by the JPanel constructor before the fields are set.  The
		// node is remembered since the selection does not persist.
		if (m_msgPane != null)
		{
			SwingUtilities.invokeLater (() ->
			{
				if (m_shownNode != null)
					show (m_shownNode);
			});
		}
	}

	private void createHtmlPane ()
	{
		m_msgPane = new JEditorPane ();
		m_msgPane.setContentType ("text/html");
		m_msgPane.setEditable (false);
		m_msgPane.addHyperlinkListener (m_controller.getCommitUrlHandler ());
	}

	/**
	 * @return	the card of the Tree view: the file name above the text.
	 */
	private JPanel createTextCard ()
	{
		m_fileLabel = new JLabel (" ");
		m_fileLabel.setBorder (BorderFactory.createEmptyBorder (2, 4, 2, 4));
		m_textArea = new JTextArea ();
		m_textArea.setEditable (false);
		m_textArea.setTabSize (8);
		m_textArea.setFont (new Font (Font.MONOSPACED, Font.PLAIN, m_textArea.getFont ().getSize ()));
		JPanel card = new JPanel (new BorderLayout ());
		card.add (m_fileLabel, BorderLayout.NORTH);
		card.add (new JScrollPane (m_textArea), BorderLayout.CENTER);
		return card;
	}

	public Controller getController ()
	{
		return m_controller;
	}

	public ChangeTree getChangeTree ()
	{
		return m_changeTree;
	}

	public ChangeTreeNode getRoot ()
	{
		return (ChangeTreeNode)m_changeTree.getTreeTableModel ().getRoot ();
	}

	public void setChanges (List<ChangeInfo> changes)
	{
		m_changes = changes;
		m_changeTree.setChanges (changes);
		m_changeTree.getSelectionModel ().setSelectionInterval (0, 0);
	}
}
