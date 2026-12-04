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
package org.yuanheng.jgvt.gui.graph;

import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.KeyStroke;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.GitRepo;
import org.yuanheng.jgvt.relation.ProgressListener;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * The keys of the graph.  Up and Down select a parent or a child; Left and
 * Right move a position that picks which one, counted from the left.  Enter
 * centers the selected commit.
 *
 * @author	Heng Yuan
 */
public class TestGraphKeys
{
	private static void deleteTree (File file)
	{
		File[] children = file.listFiles ();
		if (children != null)
		{
			for (File child : children)
				deleteTree (child);
		}
		file.delete ();
	}

	private static void write (File file, String text) throws IOException
	{
		file.getParentFile ().mkdirs ();
		Files.write (file.toPath (), text.getBytes (StandardCharsets.UTF_8));
	}

	private static RevCommit commit (Git git, String message) throws Exception
	{
		git.add ().addFilepattern (".").call ();
		return git.commit ().setMessage (message)
			.setAuthor ("Alice", "alice@example.com").setCommitter ("Alice", "alice@example.com").call ();
	}

	/** a short name for a node: "m" for the merge, the message for the others. */
	private static String nameOf (RelationNode node)
	{
		return node.getParents ().length == 2 ? "m" : node.getCommit ().getShortMessage ();
	}

	private static int indexOf (GVTGraph graph, String name)
	{
		for (int i = 0; i < graph.getNodeCount (); ++i)
		{
			if (nameOf (graph.getNode (i)).equals (name))
				return i;
		}
		throw new AssertionError ("not in the graph: " + name);
	}

	private static String selected (GVTGraph graph)
	{
		RelationNode node = graph.getSelectedNode ();
		return node == null ? null : nameOf (node);
	}

	/**
	 * Builds the history: c0 - c1; b1 on a branch from c1; c2 on master; and the
	 * merge m of b1 into master.  The parents of m are c2 (left) and b1 (right),
	 * and the children of c1 are c2 (left) and b1 (right).
	 */
	private static GVTGraph buildGraph (File dir) throws Exception
	{
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			File file = new File (git.getRepository ().getWorkTree (), "a.txt");
			write (file, "0\n");
			commit (git, "c0");
			write (file, "1\n");
			commit (git, "c1");
			git.checkout ().setCreateBranch (true).setName ("branch").call ();
			write (new File (git.getRepository ().getWorkTree (), "b.txt"), "b\n");
			commit (git, "b1");
			git.checkout ().setName ("master").call ();
			write (file, "2\n");
			commit (git, "c2");
			git.merge ().include (git.getRepository ().resolve ("branch")).call ();
		}

		GitRepo repo = new GitRepo (dir);
		RelationTree tree = new RelationTree ();
		List<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RevCommit c : repo.getCommitLogs (null, null))
			commits.add (c);
		tree.addNodes (commits, repo, ProgressListener.NONE);
		repo.close ();

		RelationNode[] nodes = tree.getNodes ().toArray (new RelationNode[0]);
		int n = nodes.length;
		double[] xs = new double[n];
		double[] ys = new double[n];
		for (int i = 0; i < n; ++i)
		{
			String name = nameOf (nodes[i]);
			xs[i] = name.equals ("c2") ? 100 : name.equals ("b1") ? 300 : 200;
			ys[i] = i * 50 + 50;
		}

		List<Integer> src = new ArrayList<Integer> ();
		List<Integer> dst = new ArrayList<Integer> ();
		for (int i = 0; i < n; ++i)
		{
			for (RelationNode parent : nodes[i].getParents ())
			{
				for (int j = 0; j < n; ++j)
				{
					if (nodes[j] == parent)
					{
						src.add (j);
						dst.add (i);
					}
				}
			}
		}
		int[] s = new int[src.size ()];
		int[] d = new int[src.size ()];
		byte[] type = new byte[src.size ()];
		for (int e = 0; e < s.length; ++e)
		{
			s[e] = src.get (e);
			d[e] = dst.get (e);
		}

		GVTGraph graph = new GVTGraph ();
		graph.setGraph (nodes, xs, ys, 60, 19.4, s, d, type);
		return graph;
	}

	private static void press (JComponent canvas, String action)
	{
		canvas.getActionMap ().get (action).actionPerformed (null);
	}

	@Test
	public void testKeys () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-graph-keys-").toFile ();
		try
		{
			GVTGraph graph = buildGraph (dir);
			GVTGraphComponent component = new GVTGraphComponent (null, graph);
			JComponent canvas = component.getGraphControl ();

			// the keys are bound when the graph has the focus
			Assert.assertEquals (GVTGraphComponent.ACTION_PARENT,
				canvas.getInputMap (JComponent.WHEN_FOCUSED).get (KeyStroke.getKeyStroke (KeyEvent.VK_UP, 0)));
			Assert.assertEquals (GVTGraphComponent.ACTION_LEFT,
				canvas.getInputMap (JComponent.WHEN_FOCUSED).get (KeyStroke.getKeyStroke (KeyEvent.VK_LEFT, 0)));

			// nothing selected: the keys do nothing
			graph.setSelected (-1);
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertNull (selected (graph));

			// children of c1, from the left: c2, b1
			graph.setSelected (indexOf (graph, "c1"));
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("c2", selected (graph));
			graph.setSelected (indexOf (graph, "c1"));
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("b1", selected (graph));
			// the position is kept to the children
			graph.setSelected (indexOf (graph, "c1"));
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("b1", selected (graph));
			graph.setSelected (indexOf (graph, "c1"));
			press (canvas, GVTGraphComponent.ACTION_LEFT);
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("c2", selected (graph));

			// parents of the merge m, from the left: c2, b1
			graph.setSelected (indexOf (graph, "m"));
			press (canvas, GVTGraphComponent.ACTION_PARENT);
			Assert.assertEquals ("c2", selected (graph));
			graph.setSelected (indexOf (graph, "m"));
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_PARENT);
			Assert.assertEquals ("b1", selected (graph));

			// the position is used once: the next Up goes to the first parent
			press (canvas, GVTGraphComponent.ACTION_PARENT);
			Assert.assertEquals ("c1", selected (graph));

			// a single parent: any position is the parent
			graph.setSelected (indexOf (graph, "c2"));
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_PARENT);
			Assert.assertEquals ("c1", selected (graph));

			// Enter centers the commit and keeps the position
			graph.setSelected (indexOf (graph, "c1"));
			press (canvas, GVTGraphComponent.ACTION_RIGHT);
			press (canvas, GVTGraphComponent.ACTION_CENTER);
			Assert.assertEquals ("c1", selected (graph));
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("b1", selected (graph));

			// b1 has the merge as its only child
			press (canvas, GVTGraphComponent.ACTION_CHILD);
			Assert.assertEquals ("m", selected (graph));

			// the root has no parent
			graph.setSelected (indexOf (graph, "c0"));
			press (canvas, GVTGraphComponent.ACTION_PARENT);
			Assert.assertEquals ("c0", selected (graph));
		}
		finally
		{
			deleteTree (dir);
		}
	}
}
