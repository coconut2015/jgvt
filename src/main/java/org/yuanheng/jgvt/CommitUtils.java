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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;

import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffEntry.ChangeType;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.revwalk.RevCommit;
import org.yuanheng.jgvt.gui.Theme;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * @author	Heng Yuan
 */
public class CommitUtils
{
	public final static String HOST_COMMIT = "commit.jgvt";
	public final static String HOST_DIFFTOOL = "difftool.jgvt";

	public final static int TOOLTIP_AUTHOR = 0x01;
	public final static int TOOLTIP_AUTHOR_TS = 0x02;
	public final static int TOOLTIP_COMMITTER = 0x04;
	public final static int TOOLTIP_COMMITTER_TS = 0x08;
	public final static int TOOLTIP_MESSAGE = 0x10;
	public final static int TOOLTIP_ALL = 0xFFFFFFFF;
	private final static String CSS_LIGHT = loadCss ("META-INF/jgvt/jgvt.css");
	private final static String CSS_DARK = loadCss ("META-INF/jgvt/jgvt-dark.css");

	private static String loadCss (String resource)
	{
		try
		{
			return Utils.getString (ClassLoader.getSystemResourceAsStream (resource));
		}
		catch (IOException | RuntimeException ex)
		{
			return "";
		}
	}

	/**
	 * @return	the style sheet for the current theme.
	 */
	private static String getCss ()
	{
		return Theme.isDark () ? CSS_DARK : CSS_LIGHT;
	}

	public static String getName (ObjectId id)
	{
		return id.abbreviate (Main.pref.getAbbrevLength ()).name ();
	}

	public static String getName (RelationNode node)
	{
		return getName (node.getCommit ());
	}

	public static String getToolTipString (RevCommit commit, int flag)
	{
		boolean first = true;
		StringBuilder builder = new StringBuilder ().append ("<html>");

		PersonIdent authorIdent = commit.getAuthorIdent ();
		if ((flag & TOOLTIP_AUTHOR) != 0)
		{
			if (!first)
				builder.append ("<br/>");
			first = false;
			builder.append (Messages.get ("column.author") + ": " + getPersonHtml (authorIdent));
		}
		if ((flag & TOOLTIP_AUTHOR_TS) != 0)
		{
			if (!first)
				builder.append ("<br/>");
			first = false;
			builder.append (Messages.get ("column.time") + ": " + authorIdent.getWhen ());
		}

		PersonIdent committerIdent = commit.getCommitterIdent ();
		if ((flag & TOOLTIP_COMMITTER) != 0)
		{
			if (!first)
				builder.append ("<br/>");
			first = false;
			builder.append (Messages.get ("column.committer") + ": " + getPersonHtml (committerIdent));
		}
		if ((flag & TOOLTIP_COMMITTER_TS) != 0)
		{
			if (!first)
				builder.append ("<br/>");
			first = false;
			builder.append (Messages.get ("column.time") + ": " + committerIdent.getWhen ());
		}

		if ((flag & TOOLTIP_MESSAGE) != 0)
		{
			if (!first)
				builder.append ("<br/>");
			first = false;
			builder.append (escapeHtmlLines (commit.getFullMessage ()));
		}
		builder.append ("</html>");
		return builder.toString ();
	}

	/**
	 * @return	the short name of a ref: the name of a local branch or tag, or
	 *			"remote/branch" for a remote branch.
	 */
	public static String getShortRefName (String name)
	{
		if (name.startsWith (Constants.R_HEADS))
			return name.substring (Constants.R_HEADS.length ());
		if (name.startsWith (Constants.R_REMOTES))
			return name.substring (Constants.R_REMOTES.length ());
		if (name.startsWith (Constants.R_TAGS))
			return name.substring (Constants.R_TAGS.length ());
		return name;
	}

	/**
	 * Gets the branches and tags as text, e.g. "(v1.0)[master, origin/master]".
	 */
	public static String getAnnotation (Ref[] tags, Ref[] branches)
	{
		StringBuilder builder = new StringBuilder ();
		if (tags.length > 0)
		{
			builder.append ('(');
			for (int i = 0; i < tags.length; ++i)
			{
				if (i > 0)
					builder.append (", ");
				builder.append (getShortRefName (tags[i].getName ()));
			}
			builder.append (')');
		}
		if (branches.length > 0)
		{
			builder.append ('[');
			for (int i = 0; i < branches.length; ++i)
			{
				if (i > 0)
					builder.append (", ");
				builder.append (getShortRefName (branches[i].getName ()));
			}
			builder.append (']');
		}
		return builder.toString ();
	}

	/**
	 * Gets the short names of refs as HTML, e.g. "master, origin/master".
	 * Local branches come before remote branches; each group is sorted.
	 */
	static String getRefNames (Ref[] refs)
	{
		ArrayList<String> local = new ArrayList<String> ();
		ArrayList<String> other = new ArrayList<String> ();
		for (Ref ref : refs)
		{
			String name = getShortRefName (ref.getName ());
			if (ref.getName ().startsWith (Constants.R_REMOTES))
				other.add (name);
			else
				local.add (name);
		}
		Collections.sort (local);
		Collections.sort (other);
		local.addAll (other);
		StringBuilder builder = new StringBuilder ();
		for (String name : local)
		{
			if (builder.length () > 0)
				builder.append (", ");
			builder.append (name.replace ("&", "&amp;").replace ("<", "&lt;").replace (">", "&gt;"));
		}
		return builder.toString ();
	}

	/**
	 * Escapes text for HTML so that it is shown as is: &amp;, &lt;, &gt; and
	 * double quotes.
	 */
	public static String escapeHtml (String text)
	{
		if (text == null)
			return "";
		StringBuilder builder = new StringBuilder (text.length () + 16);
		for (int i = 0; i < text.length (); ++i)
		{
			char c = text.charAt (i);
			switch (c)
			{
				case '&':
					builder.append ("&amp;");
					break;
				case '<':
					builder.append ("&lt;");
					break;
				case '>':
					builder.append ("&gt;");
					break;
				case '"':
					builder.append ("&quot;");
					break;
				default:
					builder.append (c);
			}
		}
		return builder.toString ();
	}

	/**
	 * Escapes multi-line text (e.g. a commit message) for HTML, keeping its
	 * line breaks.
	 */
	public static String escapeHtmlLines (String text)
	{
		if (text == null)
			return "";
		String escaped = escapeHtml (text.replace ("\r\n", "\n").replace ('\r', '\n'));
		// drop the trailing line breaks of the message
		while (escaped.endsWith ("\n"))
			escaped = escaped.substring (0, escaped.length () - 1);
		return escaped.replace ("\n", "<br/>");
	}

	/**
	 * @return	"Name &lt;email&gt;" as HTML with a mailto link.
	 */
	private static String getPersonHtml (PersonIdent ident)
	{
		String email = escapeHtml (ident.getEmailAddress ());
		return escapeHtml (ident.getName ()) + " &lt;<a href=\"mailto:" + email + "\">" + email + "</a>&gt;";
	}

	private static String getHeader (String str)
	{
		return "<td class=\"subject\">" + str + "</td>";
	}

	private static String getValue (String str)
	{
		return "<td class=\"value\">" + str + "</td>";
	}

	private static String getCommitLink (RevCommit commit)
	{
		String name = commit.getId ().getName ();
		return "<a class=\"commit\" href=\"http://" + HOST_COMMIT + "/" + name + "\">" + name + "</a>";
	}

	private static String getDiffToolLink (RevCommit c1, RevCommit c2, String file)
	{
		String str = c1.getId ().getName ();
		if (c2 != null)
		{
			str += " " + c2.getId ().getName ();
		}
		if (file != null)
		{
			str += " " + file;
		}
		String path = "";
		try
		{
			path = URLEncoder.encode (str, "UTF-8");
		}
		catch (UnsupportedEncodingException e)
		{
		}
		return "<a class=\"launch\" href=\"http://" + HOST_DIFFTOOL + "/" + path + "\">" + Messages.get ("info.launchDiffTool") + "</a>";
	}

	public static String getComment (RelationNode node)
	{
		boolean first;
		StringBuilder subBuilder;
		RevCommit commit = node.getCommit ();
		StringBuilder builder = new StringBuilder ().append ("<html>");
		builder.append ("<head>").append (getCss ());
		builder.append ("<body><table class=\"info\">");

		builder.append ("<tr>");
		builder.append (getHeader ("SHA-1"));
		builder.append (getValue (getCommitLink (commit)));
		builder.append ("</tr>");

		// branches and tags right under the hash, where they are easy to find
		if (node.getBranches ().length > 0)
		{
			builder.append ("<tr>");
			builder.append (getHeader (Messages.get ("info.branches")));
			builder.append (getValue (getRefNames (node.getBranches ())));
			builder.append ("</tr>");
		}
		if (node.getTags ().length > 0)
		{
			builder.append ("<tr>");
			builder.append (getHeader (Messages.get ("info.tags")));
			builder.append (getValue (getRefNames (node.getTags ())));
			builder.append ("</tr>");
		}

		PersonIdent authorIdent = commit.getAuthorIdent ();
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("column.author")));
		builder.append (getValue (getPersonHtml (authorIdent)));
		builder.append ("</tr>");
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("column.time")));
		builder.append (getValue (authorIdent.getWhen ().toString ()));
		builder.append ("</tr>");

		PersonIdent committerIdent = commit.getCommitterIdent ();
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("column.committer")));
		builder.append (getValue (getPersonHtml (committerIdent)));
		builder.append ("</tr>");
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("column.time")));
		builder.append (getValue (committerIdent.getWhen ().toString ()));
		builder.append ("</tr>");

		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("info.parents")));
		first = true;
		subBuilder = new StringBuilder ();
		for (RevCommit c : node.getCommit ().getParents ())
		{
			if (first)
				first = false;
			else
				subBuilder.append ("<br/>");
			subBuilder.append (getCommitLink (c));
		}
		builder.append (getValue (subBuilder.toString ()));
		builder.append ("</tr>");

		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("info.children")));
		first = true;
		subBuilder = new StringBuilder ();
		for (RelationNode n : node.getChildren ())
		{
			if (first)
				first = false;
			else
				subBuilder.append ("<br/>");
			subBuilder.append (getCommitLink (n.getCommit ()));
		}
		builder.append (getValue (subBuilder.toString ()));
		builder.append ("</tr>");

		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("column.message")));
		builder.append (getValue (escapeHtmlLines (commit.getFullMessage ())));
		builder.append ("</tr>");
/*
		builder.append ("<tr>");
		builder.append (getHeader (""));
		builder.append (getValue (getDiffToolLink (node.getCommit (), (node.getCommit ().getParentCount () > 0 ? node.getCommit ().getParent (0) : null), null)));
		builder.append ("</tr>");
*/
		builder.append ("</table><body></html>");
		return builder.toString ();
	}

	public static String getComment (RelationNode n1, RelationNode n2)
	{
		StringBuilder builder = new StringBuilder ().append ("<html>");
		builder.append ("<head>").append (getCss ());
		builder.append ("<body><table class=\"info\">");
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("info.commit1")));
		builder.append (getValue (getCommitLink (n1.getCommit ())));
		builder.append ("</tr>");
		builder.append ("<tr>");
		builder.append (getHeader (Messages.get ("info.commit2")));
		builder.append (getValue (getCommitLink (n2.getCommit ())));
		builder.append ("</tr>");
/*
		builder.append ("<tr>");
		builder.append (getHeader (""));
		builder.append (getValue (getDiffToolLink (n1.getCommit (), n2.getCommit (), null)));
		builder.append ("</tr>");
*/
		builder.append ("</table><body></html>");
		return builder.toString ();
	}

	public static String getComment (RevCommit c1, RevCommit c2, ChangeInfo changeInfo, GitRepo gitRepo)
	{
		StringBuilder builder = new StringBuilder ().append ("<html>");
		builder.append ("<head>").append (getCss ());
		builder.append ("<body><table class=\"info\">");
		builder.append ("<tr>");
		DiffEntry entry = changeInfo.getDiffEntry ();
		builder.append (getHeader (entry.getChangeType ().toString ()));
		String path = null;
		switch (entry.getChangeType ())
		{
			case RENAME:
				builder.append (getValue (escapeHtml (entry.getOldPath () + " -> " + entry.getNewPath ())));
				break;
			case DELETE:
				builder.append (getValue (escapeHtml (entry.getOldPath ())));
				break;
			default:
				path = entry.getNewPath ();
				builder.append (getValue (escapeHtml (path)));
				break;
		}
		builder.append ("</tr>");
		if (path != null)
		{
			builder.append ("<tr>");
			builder.append (getHeader (""));
			builder.append (getValue (getDiffToolLink (c1, c2, path)));
			builder.append ("</tr>");
		}
		builder.append ("</table>");
		try
		{
			ByteArrayOutputStream bos = new ByteArrayOutputStream ();
			bos.write (("<table class=\"diff\">").getBytes (StandardCharsets.UTF_8));
		    DiffFormatter diffFmt = new HtmlDiffFormatter (bos);
		    diffFmt.setRepository (gitRepo.getRepo ());
		    try
		    {
		    	diffFmt.format (entry);
		    }
		    finally
		    {
		    	diffFmt.close ();
		    }
			bos.write (("</table>").getBytes (StandardCharsets.UTF_8));
			builder.append (new String (bos.toByteArray (), StandardCharsets.UTF_8));
		}
		catch (Exception ex)
		{
		}
		builder.append ("<body></html>");
		return builder.toString ();
	}

	private static String getSizeText (long size)
	{
		return size < 0 ? Messages.get ("info.none") : size + Messages.get ("info.bytes");
	}

	private static String getModeText (int mode)
	{
		return Integer.toOctalString (mode);
	}

	private static void appendRow (StringBuilder builder, String header, String value)
	{
		builder.append ("<tr>");
		builder.append (getHeader (header));
		builder.append (getValue (value));
		builder.append ("</tr>");
	}

	/**
	 * Gets the statistics of a binary file, which is not shown as text.
	 *
	 * @param	content
	 * 			the content of the file.
	 * @return	the HTML with the sizes, the mode and the blob ids of the file,
	 * 			and the change type for a changed file.
	 */
	public static String getBinaryComment (FileContent content)
	{
		StringBuilder builder = new StringBuilder ().append ("<html>");
		builder.append ("<head>").append (getCss ());
		builder.append ("<body><table class=\"info\">");
		ChangeType type = content.getChangeType ();
		if (type != null)
		{
			appendRow (builder, Messages.get ("info.change"), type.toString ());
		}
		appendRow (builder, Messages.get ("column.file"), escapeHtml (content.getPath ()));
		if (type == null)
		{
			appendRow (builder, Messages.get ("info.size"), getSizeText (content.getNewSize ()));
		}
		else
		{
			appendRow (builder, Messages.get ("info.sizeBefore"), getSizeText (content.getOldSize ()));
			appendRow (builder, Messages.get ("info.sizeAfter"), getSizeText (content.getNewSize ()));
			if (content.getOldSize () >= 0 && content.getNewSize () >= 0)
			{
				appendRow (builder, Messages.get ("info.sizeChange"), String.format ("%+d bytes", content.getNewSize () - content.getOldSize ()));
			}
		}
		if (content.getNewMode () >= 0 && content.getOldMode () != content.getNewMode ())
		{
			String mode = getModeText (content.getNewMode ());
			if (content.getOldMode () >= 0)
			{
				mode = getModeText (content.getOldMode ()) + " -> " + mode;
			}
			appendRow (builder, Messages.get ("info.mode"), mode);
		}
		if (content.getOldId () != null)
		{
			appendRow (builder, type == null ? "Blob" : Messages.get ("info.blobBefore"), getName (content.getOldId ()));
		}
		if (content.getNewId () != null && content.getNewId () != content.getOldId ())
		{
			appendRow (builder, type == null ? "Blob" : Messages.get ("info.blobAfter"), getName (content.getNewId ()));
		}
		builder.append ("</table></body></html>");
		return builder.toString ();
	}
}
