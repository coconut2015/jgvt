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
package org.yuanheng.jgvt;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.lib.Ref;
import org.yuanheng.jgvt.gui.GUI;
import org.yuanheng.jgvt.gui.ListInfo;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTGraphFactory;
import org.yuanheng.jgvt.relation.*;

/**
 * This class handle all commands.
 *
 * @author	Heng Yuan
 */
public class Controller
{
	private final static HyperlinkListener s_browserUrlHandler = new HyperlinkListener ()
	{
		@Override
		public void hyperlinkUpdate (HyperlinkEvent e)
		{
			try
			{
				if (e.getEventType () == HyperlinkEvent.EventType.ACTIVATED)
				{
					Utils.browse (e.getURL ().toURI ());
				}
			}
			catch (Exception ex)
			{
			}
		}
	};

	public static HyperlinkListener getBrowserUrlHandler ()
	{
		return s_browserUrlHandler;
	}

	private GUI m_gui;
	private GitRepo m_gitRepo;
	/** the commit filter of this session, or null.  It is not saved. */
	private CommitFilter m_filter;
	/** the ids of the commits shown in filter mode, or null for all commits. */
	private Set<ObjectId> m_visible;
	private File m_dir;
	private File m_file;
	private RelationTree m_tree;
	/** run on the event dispatch thread after a new tree is installed. */
	private final List<Runnable> m_treeListeners = new ArrayList<Runnable> ();
	private RelationNode m_selectedNode;
	private final AtomicBoolean m_fetching = new AtomicBoolean ();
	private RelationNode m_rememberedNode;
	private final ArrayList<String> m_importantBranchNames;
	private BranchLog m_branchLog;

	private final HyperlinkListener m_commitUrlHandler = new HyperlinkListener ()
	{
		@Override
		public void hyperlinkUpdate (HyperlinkEvent e)
		{
			try
			{
				if (e.getEventType () == HyperlinkEvent.EventType.ACTIVATED)
				{
					handleCommitURL (e.getURL ());
				}
			}
			catch (Exception ex)
			{
				Debug.printStackTrace (ex);
			}
		}
	};

	public Controller ()
	{
		m_importantBranchNames = new ArrayList<String> ();
		m_importantBranchNames.addAll (RelationTreeFactory.getDefaultImportantBranchNames ());
		m_tree = new RelationTree ();
		m_branchLog = new BranchLog ();
	}

	/**
	 * Sets the repository and starts loading it in the background.  This
	 * returns right away; the GUI can be created while the repository is
	 * loading.
	 */
	public void setRepo (GitRepo gitRepo, List<String> importantBranchNames)
	{
		setRepo (gitRepo, importantBranchNames, null);
	}

	/**
	 * Opens a repository, showing only the commits of a file.
	 *
	 * @param	file
	 *			the file to show the history of, or null for the whole repository.
	 */
	public void setRepo (GitRepo gitRepo, List<String> importantBranchNames, File file)
	{
		setImportantBranchNames (importantBranchNames);
		openRepo (gitRepo, Main.pref.getAutoFetch (), file);
	}

	/**
	 * Opens another repository, or closes the current one when gitRepo is
	 * null.  The repository is loaded in the background.  The previous
	 * repository is closed after the loading thread has finished with it.
	 * Results of loads and fetches of the previous repository are ignored.
	 *
	 * @param	gitRepo
	 *			the repository to open, or null for none.
	 * @param	fetchAfterLoad
	 *			whether to fetch from the remotes after the load.
	 */
	public void openRepo (GitRepo gitRepo, boolean fetchAfterLoad)
	{
		openRepo (gitRepo, fetchAfterLoad, null);
	}

	private void openRepo (GitRepo gitRepo, boolean fetchAfterLoad, File file)
	{
		final GitRepo oldRepo = m_gitRepo;
		m_gitRepo = gitRepo;
		m_filter = null;
		m_visible = null;
		if (m_gui != null)
		{
			m_gui.setFiltered (false);
			m_gui.setFilterMode (null);
		}
		m_dir = gitRepo == null ? null : gitRepo.getRoot ();
		if (gitRepo != null)
		{
			RecentRepos.add (gitRepo.getRoot ().getPath (), gitRepo.getSourceUrl ());
		}
		// set here, before the load is started on the event thread
		m_file = file;
		m_selectedNode = null;
		m_fetchAfterLoad = fetchAfterLoad;
		Main.pref = Preference.getPreference (gitRepo);
		Main.editList = gitRepo == null ? new RelationEditList () : RelationEditList.read (gitRepo);

		SwingUtilities.invokeLater (() ->
		{
			updateTitle ();
			if (m_gui != null)
			{
				m_gui.setRepoOpen (gitRepo != null);
			}
			if (gitRepo == null)
			{
				m_tree = new RelationTree ();
				m_branchLog.clear ();
				if (m_gui != null)
				{
					GVTGraphFactory.prepareGraphModel (m_tree).accept (m_gui.getGraph ());
				}
			}
			else
			{
				startLoad (true);
			}
		});

		if (oldRepo != null)
		{
			// queued behind any load that still uses the old repository
			m_loader.execute (() -> closeRepo (oldRepo));
		}
	}

	private static void closeRepo (GitRepo gitRepo)
	{
		try
		{
			gitRepo.close ();
		}
		catch (Exception ex)
		{
			Debug.printStackTrace (ex);
		}
	}

	/**
	 * Closes the current repository.  Call this when the application exits.
	 */
	public void close ()
	{
		if (m_gitRepo != null)
		{
			closeRepo (m_gitRepo);
			m_gitRepo = null;
		}
	}

	private void updateTitle ()
	{
		if (m_gui == null)
			return;
		if (m_gitRepo == null)
		{
			m_gui.setRoot (null);
			m_gui.setBranch (null);
			m_gui.setFile (null);
			return;
		}
		m_gui.setRoot (m_gitRepo.getDisplayName ());
		m_gui.setBranch (m_gitRepo.getBranch ());
		String file = "";
		if (m_file != null)
		{
			try
			{
				file = Utils.getRelativePath (m_file, m_gitRepo.getRoot ()).toString ();
			}
			catch (IOException ex)
			{
				file = m_file.getPath ();
			}
		}
		m_gui.setFile (file);
	}

	public void setImportantBranchNames (List<String> importantBranchNames)
	{
		m_importantBranchNames.clear ();
		m_importantBranchNames.addAll (importantBranchNames);
		if (m_importantBranchNames.size () == 0)
		{
			m_importantBranchNames.addAll (RelationTreeFactory.getDefaultImportantBranchNames ());
		}
	}

	/**
	 * Called by the GUI once it is constructed (on the event dispatch
	 * thread).
	 */
	public void setGUI (GUI gui)
	{
		m_gui = gui;
		updateTitle ();
		if (m_loading)
		{
			m_gui.showLoadProgress (m_loadProgress, 0);
		}
		if (m_pendingResult != null)
		{
			// a load finished before the GUI existed.  Install it once the
			// GUI is fully set up and shown.
			Runnable result = m_pendingResult;
			m_pendingResult = null;
			SwingUtilities.invokeLater (result);
		}
	}

	public GUI getGUI ()
	{
		return m_gui;
	}

	public GVTGraph getGraph ()
	{
		return m_gui.getGraph ();
	}

	public RelationTree getRelationTree ()
	{
		return m_tree;
	}

	/**
	 * The latest progress of a background load.  It is written by the
	 * loading thread and polled by the GUI.
	 */
	public static class LoadProgress implements ProgressListener
	{
		/** An immutable snapshot of the progress. */
		public static class State
		{
			public final String task;
			public final int done;
			public final int total;

			State (String task, int done, int total)
			{
				this.task = task;
				this.done = done;
				this.total = total;
			}
		}

		private volatile State m_state = new State (Messages.get ("task.loading"), 0, 0);

		@Override
		public void progress (String task, int done, int total)
		{
			m_state = new State (task, done, total);
		}

		public State getState ()
		{
			return m_state;
		}
	}

	/** Milliseconds before the progress overlay appears for a reload. */
	private final static int PROGRESS_DELAY = 300;

	/** Loads run one at a time on this thread. */
	private final ExecutorService m_loader = Executors.newSingleThreadExecutor (r ->
	{
		Thread thread = new Thread (r, "jgvt-load");
		thread.setDaemon (true);
		return thread;
	});
	private final LoadProgress m_loadProgress = new LoadProgress ();
	// The following are only accessed on the event dispatch thread.
	private boolean m_loading;
	private boolean m_loadPending;
	/** whether the pending load is the first load of a repository. */
	private boolean m_loadPendingFirst;
	private boolean m_fetchAfterLoad;
	private Runnable m_pendingResult;

	/**
	 * @return	true while a repository load is in progress.
	 */
	public boolean isLoading ()
	{
		return m_loading;
	}

	public LoadProgress getLoadProgress ()
	{
		return m_loadProgress;
	}

	/**
	 * Builds the tree from the local repository on the loading thread, and
	 * installs it on the event dispatch thread when done.  If a load is
	 * already running, another one is done after it.  No network access is
	 * done here; see {@link #startFetch()}.
	 *
	 * @param	first
	 *			true for the initial load of the repository.
	 */
	private void startLoad (final boolean first)
	{
		if (m_gitRepo == null)
			return;
		if (m_loading)
		{
			m_loadPending = true;
			m_loadPendingFirst |= first;
			return;
		}
		m_loading = true;

		// take snapshots of the state used by the loading thread
		final GitRepo gitRepo = m_gitRepo;
		final CommitFilter filter = m_filter;
		final Set<ObjectId> visible = m_visible;
		final List<String> importantBranchNames = new ArrayList<String> (m_importantBranchNames);
		final RelationEditList editList = (RelationEditList) Main.editList.clone ();

		m_loadProgress.progress (Messages.get ("task.loading"), 0, 0);
		if (m_gui != null)
		{
			m_gui.showLoadProgress (m_loadProgress, first ? 0 : PROGRESS_DELAY);
		}

		m_loader.execute (() ->
		{
			try
			{
				// branches and tags may have changed since the last load
				gitRepo.clearRefCaches ();
				BranchLog log = new BranchLog ();
				RelationTreeFactory treeFactory = new RelationTreeFactory (gitRepo, importantBranchNames);
				Iterable<RevCommit> commits = visible == null ? gitRepo.getCommitLogs (null, filter) : gitRepo.getCommitLogsIn (visible, filter);
				RelationTree tree = treeFactory.generateTree (commits, editList, log, m_loadProgress);
				m_loadProgress.progress (Messages.get ("task.building"), 0, 0);
				Consumer<GVTGraph> graph = GVTGraphFactory.prepareGraphModel (tree);
				SwingUtilities.invokeLater (() -> loadFinished (gitRepo, tree, log, graph, first));
			}
			catch (Throwable t)
			{
				SwingUtilities.invokeLater (() -> loadFailed (gitRepo, t));
			}
		});
	}

	private void loadFinished (GitRepo gitRepo, RelationTree tree, BranchLog log, Consumer<GVTGraph> graph, boolean first)
	{
		if (m_gui == null)
		{
			m_pendingResult = () -> loadFinished (gitRepo, tree, log, graph, first);
			return;
		}
		m_loading = false;

		if (gitRepo == m_gitRepo)
		{
			String id = m_selectedNode == null ? null : m_selectedNode.getCommit ().getName ();
			m_tree = tree;
			for (Runnable listener : m_treeListeners)
				listener.run ();
			// keep the same log object since the branch log dialog uses it
			m_branchLog.clear ();
			for (int i = 0; i < log.size (); ++i)
			{
				BranchLog.BranchLogEntry entry = log.get (i);
				m_branchLog.log (entry.node, entry.algorithm, entry.iteration);
			}
			graph.accept (m_gui.getGraph ());

			// keep the selection, or select HEAD
			RelationNode node = id == null ? null : m_tree.getNode (ObjectId.fromString (id));
			if (node == null)
			{
				ObjectId head = m_gitRepo.getHead ();
				if (head != null)
					node = m_tree.getNode (head);
			}
			if (node != null)
				select (node, true);
			else
				m_selectedNode = null;
		}
		m_gui.hideLoadProgress ();
		if (gitRepo == m_gitRepo)
		{
			// a new tree has no marks yet
			markFile ();
		}

		if (first && m_fetchAfterLoad && gitRepo == m_gitRepo)
		{
			startFetch ();
		}
		startPendingLoad ();
	}

	private void loadFailed (GitRepo gitRepo, Throwable t)
	{
		if (m_gui == null)
		{
			m_pendingResult = () -> loadFailed (gitRepo, t);
			return;
		}
		m_loading = false;
		if (gitRepo != m_gitRepo)
		{
			// the repository was closed meanwhile; nothing to report
			startPendingLoad ();
			return;
		}
		m_gui.hideLoadProgress ();
		Debug.printStackTrace (t);
		m_gui.showError (Messages.get ("msg.unableLoad"), t);
		startPendingLoad ();
	}

	private void startPendingLoad ()
	{
		if (m_loadPending)
		{
			boolean first = m_loadPendingFirst;
			m_loadPending = false;
			m_loadPendingFirst = false;
			startLoad (first);
		}
	}

	/**
	 * Rebuilds the tree from the commits that pass the filter, as gitk does.
	 * The tree is built from the filtered commits, so branches are found in
	 * the filtered history.  The filter is not saved.
	 *
	 * @param	filter
	 *			the filter, or null for all commits.
	 */
	public void setFilter (CommitFilter filter)
	{
		m_filter = filter;
		if (m_gui != null)
		{
			m_gui.setFiltered (filter != null && !filter.isEmpty ());
		}
		startLoad (false);
	}

	/**
	 * Narrows the graph to the node and its children (every commit after it),
	 * or to the node and its parents (every commit before it), within the commits
	 * shown now.  Links to commits outside the new view are not drawn.  Applying
	 * it again narrows the view further.
	 *
	 * @param	node
	 *			the node to keep, from the graph shown now.
	 * @param	children
	 *			true to keep the children, false to keep the parents.
	 */
	public void showOnly (RelationNode node, boolean children)
	{
		if (m_gitRepo == null || m_tree == null || node == null)
			return;
		Set<ObjectId> ids = new HashSet<ObjectId> ();
		for (RelationNode n : reachable (node, children))
		{
			ids.add (n.getCommit ().getId ());
		}
		m_visible = ids;
		if (m_gui != null)
		{
			m_gui.setFilterMode (Messages.get (children ? "filter.descendantsOf" : "filter.ancestorsOf", CommitUtils.getName (node)));
		}
		startLoad (false);
	}

	/**
	 * Shows the whole graph again, after {@link #showOnly (RelationNode, boolean)}.
	 */
	public void showAllCommits ()
	{
		if (m_visible == null)
			return;
		m_visible = null;
		if (m_gui != null)
		{
			m_gui.setFilterMode (null);
		}
		startLoad (false);
	}

	/**
	 * @return	the node and the nodes reached from it: its children (all of
	 *			them, at any depth) or its parents.
	 */
	static List<RelationNode> reachable (RelationNode start, boolean children)
	{
		Set<RelationNode> seen = Collections.newSetFromMap (new IdentityHashMap<RelationNode, Boolean> ());
		List<RelationNode> result = new ArrayList<RelationNode> ();
		Deque<RelationNode> queue = new ArrayDeque<RelationNode> ();
		seen.add (start);
		queue.add (start);
		while (!queue.isEmpty ())
		{
			RelationNode node = queue.poll ();
			result.add (node);
			for (RelationNode next : children ? node.getChildren () : node.getParents ())
			{
				if (seen.add (next))
					queue.add (next);
			}
		}
		return result;
	}

	/**
	 * @return	the filter in use, or null.
	 */
	/**
	 * Adds a listener that is run on the event dispatch thread each time a new
	 * tree is installed.
	 *
	 * @param	listener
	 *			the listener.
	 */
	public void addTreeListener (Runnable listener)
	{
		m_treeListeners.add (listener);
	}

	public CommitFilter getFilter ()
	{
		return m_filter;
	}

	/**
	 * Rebuilds the tree from the local repository in the background, then
	 * fetches from the remotes in the background if automatic fetching is
	 * on.
	 */
	public void refresh ()
	{
		startLoad (false);
		if (Main.pref.getAutoFetch ())
		{
			startFetch ();
		}
	}

	/**
	 * @return	true if a background fetch is in progress.
	 */
	public boolean isFetching ()
	{
		return m_fetching.get ();
	}

	/**
	 * Fetches from all remotes on a background thread.  When the fetch
	 * updated any ref, the tree is rebuilt, keeping the selected commit.
	 * Only one fetch runs at a time.
	 *
	 * @return	true if a fetch was started.  false if one is already in
	 *			progress.
	 */
	public boolean startFetch ()
	{
		final GitRepo gitRepo = m_gitRepo;
		if (gitRepo == null || !m_fetching.compareAndSet (false, true))
		{
			return false;
		}
		SwingUtilities.invokeLater (() -> { m_gui.setFetchStatus (true, null); });

		Thread thread = new Thread (() ->
		{
			GitRepo.FetchSummary summary;
			try
			{
				summary = gitRepo.fetchAll (Defaults.FETCH_TIMEOUT);
			}
			catch (Throwable t)
			{
				summary = new GitRepo.FetchSummary (false, Collections.singletonList (String.valueOf (t)));
			}
			final GitRepo.FetchSummary result = summary;
			SwingUtilities.invokeLater (() ->
			{
				m_fetching.set (false);
				fetchFinished (gitRepo, result);
			});
		}, "jgvt-fetch");
		// do not keep the application alive just for a fetch
		thread.setDaemon (true);
		thread.start ();
		return true;
	}

	private void fetchFinished (GitRepo gitRepo, GitRepo.FetchSummary summary)
	{
		m_gui.setFetchStatus (false, summary.errors);
		for (String error : summary.errors)
		{
			Debug.println ("Fetch failed: " + error);
		}
		// only rebuild if the fetch brought something new
		if (gitRepo == m_gitRepo && summary.changed)
		{
			startLoad (false);
		}
	}

	/**
	 * Shows the commits that changed a file.  The graph is the whole history;
	 * the commits that did not change the file are drawn gray.
	 *
	 * @param	path
	 *			the path of the file, with "/" as the separator.
	 * @param	commit
	 *			the commit to select.
	 */
	public void showFileHistory (String path, ObjectId commit)
	{
		if (m_gitRepo == null)
			return;
		m_file = new File (m_gitRepo.getRoot (), path);
		updateTitle ();
		markFile ();
		if (commit != null && isInGraph (commit))
		{
			select (commit.name (), true);
		}
	}

	/**
	 * Stops showing the commits of a file: every commit is drawn as usual again.
	 */
	public void cancelFileHistory ()
	{
		if (m_file == null)
			return;
		m_file = null;
		updateTitle ();
		if (m_tree != null)
		{
			for (RelationNode node : m_tree.getNodes ())
			{
				node.setFileUnchanged (false);
				node.setFileFirst (false);
			}
		}
		repaintGraph ();
	}

	/**
	 * Finds which commits changed the file, on the loading thread, and then
	 * marks the commits of the tree that did not.
	 */
	private void markFile ()
	{
		if (m_file == null || m_tree == null || m_gitRepo == null)
			return;
		final File file = m_file;
		final GitRepo gitRepo = m_gitRepo;
		final RelationTree tree = m_tree;
		final List<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RelationNode node : tree.getNodes ())
			commits.add (node.getCommit ());
		m_loader.execute (() ->
		{
			try
			{
				Set<ObjectId> changed = gitRepo.getFileChanges (file, commits);
				Set<ObjectId> first = findFirstChanges (tree, changed);
				SwingUtilities.invokeLater (() -> applyMarks (gitRepo, tree, file, changed, first));
			}
			catch (IOException ex)
			{
				Debug.printStackTrace (ex);
			}
		});
	}

	/** Marks the commits of a tree, unless the file or the tree has changed since. */
	private void applyMarks (GitRepo gitRepo, RelationTree tree, File file, Set<ObjectId> changed, Set<ObjectId> first)
	{
		if (tree != m_tree || gitRepo != m_gitRepo || !file.equals (m_file))
			return;
		for (RelationNode node : tree.getNodes ())
		{
			ObjectId id = node.getCommit ().getId ();
			node.setFileUnchanged (!changed.contains (id));
			node.setFileFirst (first.contains (id));
		}
		repaintGraph ();
	}

	/**
	 * Finds the first change of a file in each connected part of the graph.  The
	 * parts are the sets of commits linked by parent relations, so unrelated
	 * branches each have their own first change.  The first change is the
	 * oldest by commit time.
	 *
	 * @param	tree
	 *			the whole tree.
	 * @param	changed
	 *			the commits that changed the file.
	 * @return	the first change of each part that has one.
	 */
	static Set<ObjectId> findFirstChanges (RelationTree tree, Set<ObjectId> changed)
	{
		Map<RelationNode, RelationNode> link = new IdentityHashMap<RelationNode, RelationNode> ();
		for (RelationNode node : tree.getNodes ())
		{
			link.put (node, node);
		}
		for (RelationNode node : tree.getNodes ())
		{
			for (RelationNode parent : node.getParents ())
			{
				union (link, node, parent);
			}
		}

		// a change with a changed ancestor is not the first one
		Map<RelationNode, Boolean> hasChangedAncestor = new IdentityHashMap<RelationNode, Boolean> ();
		for (RelationNode start : tree.getNodes ())
		{
			Deque<RelationNode> stack = new ArrayDeque<RelationNode> ();
			stack.push (start);
			while (!stack.isEmpty ())
			{
				RelationNode node = stack.peek ();
				if (hasChangedAncestor.containsKey (node))
				{
					stack.pop ();
					continue;
				}
				boolean ready = true;
				for (RelationNode parent : node.getParents ())
				{
					if (!hasChangedAncestor.containsKey (parent))
					{
						stack.push (parent);
						ready = false;
					}
				}
				if (ready)
				{
					boolean found = false;
					for (RelationNode parent : node.getParents ())
					{
						found |= changed.contains (parent.getCommit ().getId ()) || hasChangedAncestor.get (parent);
					}
					hasChangedAncestor.put (node, found);
					stack.pop ();
				}
			}
		}

		Map<RelationNode, RelationNode> oldest = new IdentityHashMap<RelationNode, RelationNode> ();
		for (RelationNode node : tree.getNodes ())
		{
			if (!changed.contains (node.getCommit ().getId ()) || hasChangedAncestor.get (node))
				continue;
			RelationNode root = find (link, node);
			RelationNode best = oldest.get (root);
			if (best == null || node.getCommit ().getCommitTime () < best.getCommit ().getCommitTime ())
			{
				oldest.put (root, node);
			}
		}

		Set<ObjectId> first = new HashSet<ObjectId> ();
		for (RelationNode node : oldest.values ())
		{
			first.add (node.getCommit ().getId ());
		}
		return first;
	}

	private static RelationNode find (Map<RelationNode, RelationNode> link, RelationNode node)
	{
		RelationNode root = node;
		while (link.get (root) != root)
			root = link.get (root);
		// point the nodes on the way to the root directly at it
		while (link.get (node) != root)
		{
			RelationNode next = link.get (node);
			link.put (node, root);
			node = next;
		}
		return root;
	}

	private static void union (Map<RelationNode, RelationNode> link, RelationNode a, RelationNode b)
	{
		RelationNode ra = find (link, a);
		RelationNode rb = find (link, b);
		if (ra != rb)
			link.put (rb, ra);
	}

	private void repaintGraph ()
	{
		if (m_gui != null)
		{
			m_gui.getGraphComponent ().repaint ();
		}
	}

	public void joinBranch (RelationNode node, RelationNode parentNode)
	{
		// The edit list is applied to a freshly built tree, i.e. to the
		// commit's original parent order, not to the current (possibly
		// swapped) order of node.getParents ().
		int index = Math.max (0, node.getCommitParentIndex (parentNode));
		Main.editList.add (node.getCommit (), index);
		if (m_loading)
		{
			// the running load does not include this join
			m_loadPending = true;
		}

		if (!node.getRelationBranch ().mergeParent (parentNode.getRelationBranch ()))
		{
			// The edit list has the join; a full load applies it.
			startLoad (false);
			return;
		}
		BranchDiscoveryAlgorithm.mergeBranches (m_tree, m_branchLog);
		BranchLayoutAlgorithm.layoutBranches (m_tree);

		GVTGraph graph = m_gui.getGraph ();
		GVTGraphFactory factory = new GVTGraphFactory (graph);
		factory.updateGraphModel (m_tree, graph.getToolTipFlag ());
	}

	/**
	 * Continues the branch of a merge from its other parent: parent 1 when the
	 * branch now continues from parent 0, and parent 0 otherwise.  The choice is
	 * kept in the edit list, and the tree is built again.
	 *
	 * @param	node
	 *			the merge, with two or more parents.
	 */
	public void switchMainParent (RelationNode node)
	{
		// the parent that the merge's branch continues from as drawn now
		int current = 0;
		for (RelationNode parent : node.getParents ())
		{
			if (parent.getRelationBranch () != null && parent.getRelationBranch () == node.getRelationBranch ())
			{
				current = Math.max (0, node.getCommitParentIndex (parent));
				break;
			}
		}
		int next = current == 0 ? 1 : 0;
		// the join moves the branch to the other parent, and the main line follows it
		Main.editList.add (node.getCommit (), next);
		Main.editList.setMainParent (node.getCommit (), next);
		if (m_loading)
		{
			// the running load does not include this choice
			m_loadPending = true;
		}
		startLoad (false);
	}

	public void select (RelationNode node, boolean center)
	{
		m_selectedNode = node;
		m_gui.select (node, center);
	}

	public void select (String commit, boolean center)
	{
		ObjectId id = ObjectId.fromString (commit);
		RelationNode node = m_tree.getNode (id);
		if (node != null)
			select (node, center);
	}

	/**
	 * @return	true if the commit is in the graph.
	 */
	public boolean isInGraph (ObjectId commit)
	{
		return m_tree != null && m_tree.getNode (commit) != null;
	}

	/**
	 * Opens a window that shows the blame of a file as of a commit.
	 *
	 * @param	path
	 * 			the path of the file in the commit.
	 * @param	commit
	 * 			the commit.
	 */
	public void showBlame (String path, ObjectId commit)
	{
		m_gui.showBlameWindow (path, commit);
	}

	public File getCurrentDirectory ()
	{
		return m_dir;
	}

	public void setCurrentDirectory (File dir)
	{
		m_dir = dir;
	}

	public GitRepo getGitRepo ()
	{
		return m_gitRepo;
	}

	public boolean remember ()
	{
		return remember (m_selectedNode);
	}

	public boolean remember (RelationNode node)
	{
		if (node == null)
		{
			return false;
		}
		if (m_rememberedNode == node)
		{
			return true;
		}

		m_rememberedNode = node;
		m_gui.setRemembered (node);
		return true;
	}

	public void clearRemember ()
	{
		m_rememberedNode = null;
		m_gui.setRemembered (null);
	}

	public boolean locateRemember ()
	{
		if (m_rememberedNode == null)
			return false;
		m_gui.select (m_rememberedNode, true);
		return true;
	}

	public boolean compareToRemember ()
	{
		return compareToRemember (m_selectedNode);
	}

	public boolean compareToRemember (RelationNode node)
	{
		if (node == null ||
			m_rememberedNode == null ||
			m_selectedNode == m_rememberedNode)
			return false;
		m_gui.showDiffWindow (m_rememberedNode, m_selectedNode);
		return true;
	}

	public RelationNode getRememberedNode ()
	{
		return m_rememberedNode;
	}

	public boolean hasRememberNode ()
	{
		return m_rememberedNode != null;
	}

	public boolean hasSelectedNode ()
	{
		return m_selectedNode != null;
	}

	public HyperlinkListener getCommitUrlHandler ()
	{
		return m_commitUrlHandler;
	}

	public void handleCommitURL (URL url)
	{
		try
		{
			String protocol = url.getProtocol ();
			if ("http".equals (protocol))
			{
				String host = url.getHost ();
				if (CommitUtils.HOST_COMMIT.equals (host))
				{
					String commitId = url.getPath ().substring (1);
					select (commitId, true);
				}
				else if (CommitUtils.HOST_DIFFTOOL.equals (url.getHost ()))
				{
					String encodedCommits = url.getPath ().substring (1);
					String commits = URLDecoder.decode (encodedCommits, "UTF-8");
					String cmd = "git difftool -y " + commits;
					Utils.exec (m_gui, cmd, null, m_gitRepo.getRoot ());
				}
			}
		}
		catch (Exception ex)
		{
			Debug.printStackTrace (ex);
		}
	}

	private List<ListInfo> getListInfo (List<Ref> refs)
	{
		ArrayList<ListInfo> listInfos = new ArrayList<ListInfo> ();
		for (Ref ref : refs)
		{
			listInfos.add (new ListInfo (ref, m_tree.getNode (ref.getObjectId ())));
		}
		return listInfos;
	}

	public List<ListInfo> getBranchList () throws GitAPIException
	{
		return getListInfo (m_gitRepo.getAllBranches ());
	}

	public List<ListInfo> getTagList () throws GitAPIException
	{
		return getListInfo (m_gitRepo.getTags ());
	}

	public BranchLog getBranchLog ()
	{
		return m_branchLog;
	}
}
