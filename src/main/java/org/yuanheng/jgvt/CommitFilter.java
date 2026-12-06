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
package org.yuanheng.jgvt;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;

/**
 * Selects commits by a text pattern matched against the author, committer
 * and message fields, and by a date range.  The pattern is a basic regular
 * expression, as in gitk.  It matches a commit if it matches any selected
 * field.  Matching ignores case unless asked otherwise.  The dates are
 * combined with AND with the text match.
 * <p>
 * A commit that is not selected is left out of the tree.  Its children are
 * linked to nothing, the same as gitk does.
 * </p>
 *
 * @author	Heng Yuan
 */
public class CommitFilter
{
	private final String m_pattern;
	private final boolean m_matchCase;
	private final boolean m_name;
	private final boolean m_author;
	private final boolean m_committer;
	private final boolean m_message;
	private final boolean m_hash;
	private final boolean m_invert;
	private final String m_since;
	private final String m_until;

	/** the pattern, or null for no text condition. */
	private final Pattern m_regex;
	/** epoch milliseconds, or null. */
	private final Long m_sinceMillis;
	/** epoch milliseconds, or null. */
	private final Long m_untilMillis;

	/**
	 * @param	pattern
	 *			a basic regular expression, or null or empty for no text condition.
	 * @param	matchCase
	 *			true to match case sensitively.  Otherwise the match ignores case.
	 * @param	author
	 *			match the pattern against "Name &lt;email&gt;" of the author.
	 * @param	committer
	 *			match the pattern against "Name &lt;email&gt;" of the committer.
	 * @param	message
	 *			match the pattern against the commit message.
	 * @param	invert
	 *			true to select the commits that do not match in any selected field.
	 * @param	since
	 *			"yyyy-MM-dd HH:mm[:ss]" or "yyyy-MM-dd", or null or empty.  Only
	 *			commits at or after this time are selected.
	 * @param	until
	 *			same format as since.  Only commits at or before this time are
	 *			selected.
	 * @throws	IllegalArgumentException
	 *			if a pattern or a date cannot be understood, or if a pattern is
	 *			given without any field to match.
	 */
	public CommitFilter (String pattern, boolean matchCase, boolean author, boolean committer, boolean message,
						 boolean invert, String since, String until)
	{
		this (pattern, matchCase, false, author, committer, message, invert, since, until);
	}

	/**
	 * @param	name
	 *			match the pattern against the name of a branch or a tag, see
	 *			{@link #test (String, RevCommit)}.
	 * @see	#CommitFilter (String, boolean, boolean, boolean, boolean, boolean, String, String)
	 */
	public CommitFilter (String pattern, boolean matchCase, boolean name, boolean author, boolean committer, boolean message,
						 boolean invert, String since, String until)
	{
		this (pattern, matchCase, name, author, committer, message, false, invert, since, until);
	}

	/**
	 * @param	hash
	 *			match the pattern against the full hash of the commit.  A
	 *			hexadecimal prefix, such as an abbreviated hash, matches too.
	 * @see	#CommitFilter (String, boolean, boolean, boolean, boolean, boolean, boolean, String, String)
	 */
	public CommitFilter (String pattern, boolean matchCase, boolean name, boolean author, boolean committer, boolean message,
						 boolean hash, boolean invert, String since, String until)
	{
		m_pattern = blankToNull (pattern);
		m_matchCase = matchCase;
		m_name = name;
		m_author = author;
		m_committer = committer;
		m_message = message;
		m_hash = hash;
		m_invert = invert;
		m_since = blankToNull (since);
		m_until = blankToNull (until);

		if (m_pattern != null && !name && !author && !committer && !message && !hash)
			throw new IllegalArgumentException (Messages.get ("filter.needField"));
		m_regex = m_pattern == null ? null : compile (m_pattern, matchCase);
		m_sinceMillis = parseDate (m_since, "since");
		m_untilMillis = parseDate (m_until, "until");
	}

	private static String blankToNull (String text)
	{
		if (text == null)
			return null;
		String trimmed = text.trim ();
		return trimmed.length () == 0 ? null : trimmed;
	}

	private static Pattern compile (String basic, boolean matchCase)
	{
		try
		{
			return Pattern.compile (toJavaRegex (basic), matchCase ? 0 : Pattern.CASE_INSENSITIVE);
		}
		catch (java.util.regex.PatternSyntaxException ex)
		{
			throw new IllegalArgumentException (Messages.get ("filter.invalidPattern", basic));
		}
	}

	private static Long parseDate (String text, String field)
	{
		if (text == null)
			return null;
		try
		{
			if (text.length () == 10)
			{
				// git uses the current time of day when no time is given
				LocalDateTime dt = LocalDate.parse (text).atTime (LocalTime.now ());
				return dt.atZone (ZoneId.systemDefault ()).toInstant ().toEpochMilli ();
			}
			LocalDateTime dt = LocalDateTime.parse (text, DateTimeFormatter.ofPattern (text.length () == 16 ? "yyyy-MM-dd HH:mm" : "yyyy-MM-dd HH:mm:ss"));
			return dt.atZone (ZoneId.systemDefault ()).toInstant ().toEpochMilli ();
		}
		catch (DateTimeParseException ex)
		{
			throw new IllegalArgumentException (Messages.get ("filter.badDate", field, text));
		}
	}

	/**
	 * Converts a git basic regular expression (GNU flavour) to a Java regular
	 * expression.  In a basic expression {@code ( ) { } | + ?} are literal and
	 * their backslashed forms are special; {@code \<} and {@code \>} are word
	 * boundaries.
	 *
	 * @param	bre
	 *			the basic regular expression.
	 * @return	the equivalent Java regular expression.
	 */
	public static String toJavaRegex (String bre)
	{
		StringBuilder sb = new StringBuilder ();
		int n = bre.length ();
		// a '*' is literal at the start of the expression or of a group
		boolean atStart = true;
		for (int i = 0; i < n; ++i)
		{
			char c = bre.charAt (i);
			if (c == '\\' && i + 1 < n)
			{
				char d = bre.charAt (++i);
				switch (d)
				{
					case '(': case ')': case '{': case '}': case '|': case '+': case '?':
						sb.append (d);
						atStart = d == '(' || d == '|';
						break;
					case '<': case '>':
						sb.append ("\\b");
						atStart = false;
						break;
					default:
						sb.append ('\\').append (d);
						atStart = false;
						break;
				}
			}
			else if (c == '[')
			{
				// a bracket expression is copied with its characters escaped
				int j = i + 1;
				StringBuilder cls = new StringBuilder ("[");
				if (j < n && bre.charAt (j) == '^')
				{
					cls.append ('^');
					++j;
				}
				boolean first = true;
				boolean closed = false;
				for (; j < n; ++j)
				{
					char e = bre.charAt (j);
					if (e == ']' && !first)
					{
						closed = true;
						break;
					}
					first = false;
					if (e == '[' && j + 1 < n && bre.charAt (j + 1) == ':')
					{
						int end = bre.indexOf (":]", j + 2);
						if (end > 0)
						{
							cls.append (posixClass (bre.substring (j + 2, end)));
							j = end + 1;
							continue;
						}
					}
					if (e == '\\' || e == '[' || e == '&' || e == '^')
						cls.append ('\\');
					cls.append (e);
				}
				if (closed)
				{
					sb.append (cls).append (']');
					i = j;
				}
				else
				{
					// unterminated: literal '['
					sb.append ("\\[");
				}
				atStart = false;
			}
			else
			{
				switch (c)
				{
					case '(': case ')': case '{': case '}': case '|': case '+': case '?':
						sb.append ('\\').append (c);
						atStart = false;
						break;
					case '*':
						sb.append (atStart ? "\\*" : "*");
						atStart = false;
						break;
					case '^':
						sb.append ('^');
						// a '*' right after a leading anchor is still literal
						atStart = i == 0;
						break;
					case '$':
						sb.append ('$');
						atStart = false;
						break;
					default:
						sb.append (c);
						atStart = false;
						break;
				}
			}
		}
		return sb.toString ();
	}

	private static String posixClass (String name)
	{
		switch (name)
		{
			case "alpha": return "\\p{Alpha}";
			case "digit": return "0-9";
			case "alnum": return "\\p{Alnum}";
			case "upper": return "\\p{Upper}";
			case "lower": return "\\p{Lower}";
			case "space": return "\\s";
			case "punct": return "\\p{Punct}";
			default:
				throw new IllegalArgumentException ("Unknown character class: " + name);
		}
	}

	/**
	 * @return	true if no condition is set, so every commit is selected.
	 */
	public boolean isEmpty ()
	{
		return m_regex == null && m_since == null && m_until == null;
	}

	/**
	 * @return	true if the commit is selected.
	 */
	public boolean test (RevCommit commit)
	{
		return test (null, commit);
	}

	/**
	 * Tests a branch or a tag with the commit it points to.  The name is matched
	 * when the name field is selected.  A null commit, for a ref whose commit is
	 * not in the tree, matches no commit field and excludes the dates.
	 *
	 * @param	name
	 *			the name of the branch or tag, or null.
	 * @param	commit
	 *			the commit, or null.
	 * @return	true if the row is selected.
	 */
	public boolean test (String name, RevCommit commit)
	{
		if (m_regex != null)
		{
			// the selected fields are ORed
			boolean found = false;
			if (m_name && name != null && m_regex.matcher (name).find ())
				found = true;
			else if (commit != null && m_author && m_regex.matcher (ident (commit.getAuthorIdent ())).find ())
				found = true;
			else if (commit != null && m_committer && m_regex.matcher (ident (commit.getCommitterIdent ())).find ())
				found = true;
			else if (commit != null && m_message && m_regex.matcher (commit.getFullMessage ()).find ())
				found = true;
			else if (commit != null && m_hash && m_regex.matcher (commit.getName ()).find ())
				found = true;
			if (found == m_invert)
				return false;
		}
		if (commit == null)
			return m_sinceMillis == null && m_untilMillis == null;
		long millis = commit.getCommitTime () * 1000L;
		if (m_sinceMillis != null && millis < m_sinceMillis)
			return false;
		if (m_untilMillis != null && millis > m_untilMillis)
			return false;
		return true;
	}

	private static String ident (PersonIdent person)
	{
		return person.getName () + " <" + person.getEmailAddress () + ">";
	}

	public String getPattern ()
	{
		return m_pattern;
	}

	public boolean isMatchCase ()
	{
		return m_matchCase;
	}

	public boolean isName ()
	{
		return m_name;
	}

	public boolean isAuthor ()
	{
		return m_author;
	}

	public boolean isCommitter ()
	{
		return m_committer;
	}

	public boolean isMessage ()
	{
		return m_message;
	}

	public boolean isHash ()
	{
		return m_hash;
	}

	public boolean isInvert ()
	{
		return m_invert;
	}

	public String getSince ()
	{
		return m_since;
	}

	public String getUntil ()
	{
		return m_until;
	}
}
