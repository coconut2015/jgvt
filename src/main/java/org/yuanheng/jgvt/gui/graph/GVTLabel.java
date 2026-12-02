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

import java.awt.*;
import java.awt.font.LineMetrics;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.Ref;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * A branch or tag label drawn next to a commit, in the style of gitk:
 * <ul>
 * <li>a local branch is a green box;</li>
 * <li>a remote branch is a box with the remote part (e.g. "origin/") on
 * light orange, and the branch name on green;</li>
 * <li>a tag is a yellow box with a pointed left end;</li>
 * <li>the checked-out branch is in bold.</li>
 * </ul>
 * Sizes are in graph coordinates (scale 1).
 *
 * @author Heng Yuan
 */
public class GVTLabel
{
	public enum Kind
	{
		LOCAL_BRANCH, REMOTE_BRANCH, TAG
	}

	public final static Font FONT = GVTGraph.VERTEX_FONT;
	public final static Font BOLD_FONT = GVTGraph.VERTEX_FONT.deriveFont (Font.BOLD);

	// gitk's default colors
	public final static Color COLOR_BRANCH = new Color (0x00ff00);
	public final static Color COLOR_REMOTE = new Color (0xffddaa);
	public final static Color COLOR_TAG = new Color (0xffff00);
	public final static Color COLOR_OUTLINE = Color.BLACK;
	public final static Color COLOR_TEXT = Color.BLACK;

	/** Space between the node and the first label, and between labels. */
	public final static double GAP = 4;
	/** Space between the text and the box edges. */
	public final static double PADDING = 3;
	/** Text ascent and descent. */
	public final static double ASCENT;
	public final static double DESCENT;
	/** Height of a label box. */
	public final static double HEIGHT;
	/** Corner radius of branch boxes. */
	public final static double ARC = 4;

	static
	{
		LineMetrics lm = FONT.getLineMetrics ("Mg", GVTGraph.FRC);
		ASCENT = lm.getAscent ();
		DESCENT = lm.getDescent ();
		HEIGHT = Math.ceil (ASCENT + DESCENT) + 2;
	}

	private final static GVTLabel[] NO_LABELS = new GVTLabel[0];

	private final Kind m_kind;
	private final String m_prefix;
	private final String m_name;
	private final boolean m_current;
	private final double m_prefixWidth;
	private final double m_nameWidth;
	private final double m_width;

	GVTLabel (Kind kind, String prefix, String name, boolean current)
	{
		m_kind = kind;
		m_prefix = prefix;
		m_name = name;
		m_current = current;
		m_prefixWidth = prefix.length () == 0 ? 0 : FONT.getStringBounds (prefix, GVTGraph.FRC).getWidth ();
		m_nameWidth = (current ? BOLD_FONT : FONT).getStringBounds (name, GVTGraph.FRC).getWidth ();
		m_width = getTextStart () + m_prefixWidth + m_nameWidth + PADDING;
	}

	/**
	 * Creates the labels of a node: the checked-out branch first, then the
	 * other local branches, the remote branches and the tags.
	 *
	 * @param	node
	 *			the node
	 * @param	currentBranch
	 *			the full name of the checked-out branch (e.g.
	 *			"refs/heads/master"), or null.
	 * @return	the labels, possibly empty.
	 */
	public static GVTLabel[] create (RelationNode node, String currentBranch)
	{
		Ref[] branches = node.getBranches ();
		Ref[] tags = node.getTags ();
		if (branches.length == 0 && tags.length == 0)
			return NO_LABELS;

		ArrayList<GVTLabel> locals = new ArrayList<GVTLabel> ();
		ArrayList<GVTLabel> remotes = new ArrayList<GVTLabel> ();
		ArrayList<GVTLabel> tagLabels = new ArrayList<GVTLabel> ();
		for (Ref ref : branches)
		{
			String name = ref.getName ();
			if (name.startsWith (Constants.R_HEADS))
			{
				locals.add (new GVTLabel (Kind.LOCAL_BRANCH, "", name.substring (Constants.R_HEADS.length ()), name.equals (currentBranch)));
			}
			else if (name.startsWith (Constants.R_REMOTES))
			{
				String rest = name.substring (Constants.R_REMOTES.length ());
				int slash = rest.indexOf ('/');
				String prefix = slash < 0 ? "" : rest.substring (0, slash + 1);
				remotes.add (new GVTLabel (Kind.REMOTE_BRANCH, prefix, rest.substring (prefix.length ()), false));
			}
		}
		for (Ref ref : tags)
		{
			String name = ref.getName ();
			if (name.startsWith (Constants.R_TAGS))
				name = name.substring (Constants.R_TAGS.length ());
			tagLabels.add (new GVTLabel (Kind.TAG, "", name, false));
		}

		Comparator<GVTLabel> byName = new Comparator<GVTLabel> ()
		{
			@Override
			public int compare (GVTLabel l1, GVTLabel l2)
			{
				if (l1.m_current != l2.m_current)
					return l1.m_current ? -1 : 1;
				int c = l1.m_prefix.compareTo (l2.m_prefix);
				return c != 0 ? c : l1.m_name.compareTo (l2.m_name);
			}
		};
		Collections.sort (locals, byName);
		Collections.sort (remotes, byName);
		Collections.sort (tagLabels, byName);

		ArrayList<GVTLabel> labels = new ArrayList<GVTLabel> (locals);
		labels.addAll (remotes);
		labels.addAll (tagLabels);
		return labels.toArray (new GVTLabel[labels.size ()]);
	}

	/**
	 * @return	the total width of the labels including the gaps, i.e. the
	 *			width taken to the right of the node.
	 */
	public static double getTotalWidth (GVTLabel[] labels)
	{
		double width = 0;
		for (GVTLabel label : labels)
			width += GAP + label.m_width;
		return width;
	}

	public Kind getKind ()
	{
		return m_kind;
	}

	/**
	 * @return	the remote part of a remote branch (e.g. "origin/"), or "".
	 */
	public String getPrefix ()
	{
		return m_prefix;
	}

	public String getName ()
	{
		return m_name;
	}

	/**
	 * @return	true for the checked-out branch.
	 */
	public boolean isCurrent ()
	{
		return m_current;
	}

	public double getWidth ()
	{
		return m_width;
	}

	public double getPrefixWidth ()
	{
		return m_prefixWidth;
	}

	/**
	 * @return	the offset of the text from the left edge of the label.
	 */
	public double getTextStart ()
	{
		// tags have a pointed left end
		return (m_kind == Kind.TAG ? HEIGHT / 2 : 0) + PADDING;
	}

	/**
	 * @return	the fill color of the label (of the name part for a remote
	 *			branch).
	 */
	public Color getColor ()
	{
		return m_kind == Kind.TAG ? COLOR_TAG : COLOR_BRANCH;
	}

	/**
	 * Gets the outline of the label.
	 *
	 * @param	x
	 *			the left edge
	 * @param	centerY
	 *			the vertical center
	 */
	public Shape getShape (double x, double centerY)
	{
		double top = centerY - HEIGHT / 2;
		if (m_kind == Kind.TAG)
		{
			Path2D.Double path = new Path2D.Double ();
			path.moveTo (x, centerY);
			path.lineTo (x + HEIGHT / 2, top);
			path.lineTo (x + m_width, top);
			path.lineTo (x + m_width, top + HEIGHT);
			path.lineTo (x + HEIGHT / 2, top + HEIGHT);
			path.closePath ();
			return path;
		}
		return new RoundRectangle2D.Double (x, top, m_width, HEIGHT, ARC, ARC);
	}

	/**
	 * Paints the label.
	 *
	 * @param	g
	 *			graphics in graph coordinates
	 * @param	x
	 *			the left edge
	 * @param	centerY
	 *			the vertical center
	 */
	public void paint (Graphics2D g, double x, double centerY)
	{
		Shape shape = getShape (x, centerY);
		g.setColor (getColor ());
		g.fill (shape);
		if (m_kind == Kind.REMOTE_BRANCH && m_prefixWidth > 0)
		{
			Shape clip = g.getClip ();
			g.clip (shape);
			g.setColor (COLOR_REMOTE);
			g.fill (new Rectangle2D.Double (x, centerY - HEIGHT / 2, getTextStart () + m_prefixWidth, HEIGHT));
			g.setClip (clip);
		}
		g.setColor (COLOR_OUTLINE);
		g.draw (shape);

		g.setColor (COLOR_TEXT);
		float baseline = (float)(centerY - (ASCENT + DESCENT) / 2 + ASCENT);
		double textX = x + getTextStart ();
		if (m_prefixWidth > 0)
		{
			g.setFont (FONT);
			g.drawString (m_prefix, (float)textX, baseline);
			textX += m_prefixWidth;
		}
		g.setFont (m_current ? BOLD_FONT : FONT);
		g.drawString (m_name, (float)textX, baseline);
	}

	/**
	 * Paints the labels of a node.
	 *
	 * @param	nodeRight
	 *			the right edge of the node.
	 * @param	centerY
	 *			the vertical center of the node.
	 */
	public static void paint (Graphics2D g, GVTLabel[] labels, double nodeRight, double centerY)
	{
		double x = nodeRight;
		for (GVTLabel label : labels)
		{
			x += GAP;
			label.paint (g, x, centerY);
			x += label.m_width;
		}
	}

	/**
	 * @return	the labels as text, e.g. "master, origin/master, v1.0".
	 */
	public static String toString (GVTLabel[] labels)
	{
		List<String> names = new ArrayList<String> ();
		for (GVTLabel label : labels)
			names.add (label.m_prefix + label.m_name);
		return String.join (", ", names);
	}
}
