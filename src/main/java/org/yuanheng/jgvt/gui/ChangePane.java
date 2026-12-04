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
import java.awt.Color;
import java.awt.Font;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JEditorPane;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.AttributeSet;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.ChangeInfo;
import org.yuanheng.jgvt.CommitUtils;
import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.FileContent;
import org.yuanheng.jgvt.Messages;
import org.yuanheng.jgvt.SyntaxHighlighter;
import org.yuanheng.jgvt.UiState;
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
	/** the saved toggles: the Tree view and the line numbers of its file. */
	private static final String KEY_TREE_VIEW = "changes.treeView";
	private static final String KEY_TREE_LINE_NUMBERS = "tree.lineNumbers";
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
	private JTextPane m_textPane;
	private JScrollPane m_textScroll;
	private LineNumbers m_lineNumbers;
	/** true for the Tree view, false for the Patch view. */
	private boolean m_treeView;
	/** the changes of the commit, which the Tree view counts lines from. */
	private List<ChangeInfo> m_changes = Collections.emptyList ();
	/** the commit whose files the Tree view lists, and the one it lists now. */
	private RevCommit m_treeCommit;
	private RevCommit m_listedCommit;
	/** the node whose view is shown. */
	private ChangeTreeNode m_shownNode;
	private final JPopupMenu m_popup = new JPopupMenu ();
	private final JMenuItem m_blameItem = new JMenuItem (Messages.get ("menu.blame"));
	private final JMenuItem m_historyItem = new JMenuItem (Messages.get ("menu.fileHistory"));
	/** the file that the popup menu is for, or null. */
	private String m_blamePath;

	private final MouseListener m_popupListener = new MouseAdapter ()
	{
		@Override
		public void mousePressed (MouseEvent e)
		{
			showPopup (e);
		}

		@Override
		public void mouseReleased (MouseEvent e)
		{
			showPopup (e);
		}
	};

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
		m_changeTree.addMouseListener (m_popupListener);
		m_allTree.addMouseListener (m_popupListener);
		m_popup.add (m_blameItem);
		m_blameItem.addActionListener (e ->
		{
			if (m_blamePath != null && m_treeCommit != null)
				m_controller.showBlame (m_blamePath, m_treeCommit.getId ());
		});
		m_popup.add (m_historyItem);
		m_historyItem.addActionListener (e ->
		{
			if (m_blamePath != null && m_treeCommit != null)
				m_controller.showFileHistory (m_blamePath, m_treeCommit.getId ());
		});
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
	 * Shows the popup menu of a tree for the row under the mouse.
	 */
	private void showPopup (MouseEvent e)
	{
		if (!e.isPopupTrigger ())
			return;
		ChangeTree tree = (ChangeTree) e.getSource ();
		int row = tree.rowAtPoint (e.getPoint ());
		if (row < 0)
			return;
		tree.setRowSelectionInterval (row, row);
		ChangeTreeNode node = tree.getSelectedNode ();
		m_blamePath = node == null ? null : node.getBlamePath ();
		m_blameItem.setEnabled (m_blamePath != null && m_treeCommit != null);
		m_historyItem.setEnabled (m_blamePath != null && m_treeCommit != null);
		m_popup.show (tree, e.getX (), e.getY ());
	}

	/**
	 * @return	the bar with the Patch and Tree view buttons.
	 */
	private JPanel createViewBar ()
	{
		JRadioButton patchButton = new JRadioButton (Messages.get ("label.patch"), true);
		patchButton.setToolTipText (Messages.get ("tip.patch"));
		JRadioButton treeButton = new JRadioButton (Messages.get ("label.tree"));
		treeButton.setToolTipText (Messages.get ("tip.tree"));
		ButtonGroup group = new ButtonGroup ();
		group.add (patchButton);
		group.add (treeButton);
		ActionListener listener = e ->
		{
			setTreeView (treeButton.isSelected ());
			UiState.setBoolean (KEY_TREE_VIEW, treeButton.isSelected ());
		};
		patchButton.addActionListener (listener);
		treeButton.addActionListener (listener);
		if (UiState.getBoolean (KEY_TREE_VIEW, false))
		{
			treeButton.setSelected (true);
			setTreeView (true);
		}

		JPanel bar = new JPanel (new FlowLayout (FlowLayout.LEFT, 4, 2));
		bar.add (new JLabel (Messages.get ("label.view")));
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
			showText (node.toString (), Messages.get ("msg.selectFile"), null);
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
		if (text != null)
		{
			showText (content.getPath (), text, blob.getPath ());
		}
		else
		{
			showText (content.getPath (), content.getMessage (), null);
		}
	}

	/**
	 * Shows text in the Tree view.  The text is colored if its path has a
	 * language that is known.
	 *
	 * @param	label
	 * 			the name shown above the text.
	 * @param	text
	 * 			the text.
	 * @param	path
	 * 			the path of the file, or null for text that is not a file.
	 */
	private void showText (String label, String text, String path)
	{
		m_fileLabel.setText (label);
		String code = expandTabs (text);
		// a new document, so that the colors of the previous file are not kept
		m_textPane.setDocument (new DefaultStyledDocument ());
		m_textPane.setText (code);
		SyntaxHighlighter.Language language = path == null ? null : SyntaxHighlighter.Language.forPath (path);
		StyledDocument doc = m_textPane.getStyledDocument ();
		// every character gets an explicit color, so the text does not depend on
		// the default color of the pane: the color is the one of a text area
		Color plain = UIManager.getColor ("TextArea.foreground");
		if (plain != null)
		{
			doc.setCharacterAttributes (0, doc.getLength (), createStyle (plain), true);
		}
		if (language != null)
		{
			EnumMap<SyntaxHighlighter.TokenType, AttributeSet> styles =
					new EnumMap<SyntaxHighlighter.TokenType, AttributeSet> (SyntaxHighlighter.TokenType.class);
			for (SyntaxHighlighter.Span span : SyntaxHighlighter.tokenize (code, language))
			{
				Color color = Theme.getSyntaxColor (span.getType ());
				if (color == null)
					continue;
				AttributeSet style = styles.get (span.getType ());
				if (style == null)
				{
					style = createStyle (color);
					styles.put (span.getType (), style);
				}
				doc.setCharacterAttributes (span.getStart (), span.getEnd () - span.getStart (), style, true);
			}
		}
		m_textPane.setCaretPosition (0);
		// the number of lines may have changed
		m_lineNumbers.revalidate ();
		m_lineNumbers.repaint ();
		m_cardLayout.show (m_cards, CARD_TEXT);
	}

	private static AttributeSet createStyle (Color color)
	{
		SimpleAttributeSet attrs = new SimpleAttributeSet ();
		StyleConstants.setForeground (attrs, color);
		return attrs;
	}

	/**
	 * @return	the text with each tab replaced by spaces up to the next tab stop,
	 * 			every 8 columns.
	 */
	private static String expandTabs (String text)
	{
		if (text.indexOf ('\t') < 0)
			return text;
		StringBuilder builder = new StringBuilder ();
		int column = 0;
		for (int i = 0; i < text.length (); ++i)
		{
			char c = text.charAt (i);
			if (c == '\t')
			{
				int spaces = 8 - column % 8;
				for (int s = 0; s < spaces; ++s)
					builder.append (' ');
				column += spaces;
			}
			else if (c == '\n')
			{
				builder.append (c);
				column = 0;
			}
			else
			{
				builder.append (c);
				++column;
			}
		}
		return builder.toString ();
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
		m_textPane = new JTextPane ()
		{
			private static final long serialVersionUID = 4316716186438617315L;

			@Override
			public boolean getScrollableTracksViewportWidth ()
			{
				// long lines scroll sideways, as they do in a text area without wrapping
				return false;
			}
		};
		m_textPane.setEditable (false);
		m_textPane.setFont (new Font (Font.MONOSPACED, Font.PLAIN, m_textPane.getFont ().getSize ()));
		m_lineNumbers = new LineNumbers (m_textPane);
		m_textScroll = new JScrollPane (m_textPane);
		JCheckBox numbers = new JCheckBox (Messages.get ("label.lineNumbers"));
		numbers.setToolTipText (Messages.get ("tip.lineNumbersFile"));
		boolean showNumbers = UiState.getBoolean (KEY_TREE_LINE_NUMBERS, false);
		numbers.setSelected (showNumbers);
		showLineNumbers (showNumbers);
		numbers.addActionListener (e ->
		{
			showLineNumbers (numbers.isSelected ());
			UiState.setBoolean (KEY_TREE_LINE_NUMBERS, numbers.isSelected ());
		});
		JPanel top = new JPanel (new BorderLayout ());
		top.add (m_fileLabel, BorderLayout.CENTER);
		top.add (numbers, BorderLayout.EAST);
		JPanel card = new JPanel (new BorderLayout ());
		card.add (top, BorderLayout.NORTH);
		card.add (m_textScroll, BorderLayout.CENTER);
		return card;
	}

	/**
	 * Shows or hides the line numbers of the text view.
	 *
	 * @param	show
	 * 			true to show the line numbers.
	 */
	private void showLineNumbers (boolean show)
	{
		m_textScroll.setRowHeaderView (show ? m_lineNumbers : null);
		m_textScroll.revalidate ();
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
