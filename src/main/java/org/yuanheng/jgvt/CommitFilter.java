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
 * Selects commits the way gitk does with its author, committer, message and
 * date fields.  The fields are combined with AND.  The message is matched
 * with a basic regular expression, case sensitively, as git does for
 * {@code --grep}.  "Matches no" inverts only the message match.
 * <p>
 * A commit that is not selected is left out of the tree.  A selected commit is
 * linked to the nearest selected ancestors, so the selected commits stay
 * connected.  This differs from gitk, which leaves them unconnected.
 * </p>
 *
 * @author	Heng Yuan
 */
public class CommitFilter
{
	private final String m_author;
	private final String m_committer;
	private final String m_message;
	private final boolean m_invertMessage;
	private final String m_since;
	private final String m_until;

	private final Pattern m_authorPattern;
	private final Pattern m_committerPattern;
	private final Pattern m_messagePattern;
	/** epoch milliseconds, or null. */
	private final Long m_sinceMillis;
	/** epoch milliseconds, or null. */
	private final Long m_untilMillis;

	/**
	 * @param	author
	 *			a basic regular expression matched against "Name &lt;email&gt;" of
	 *			the author, or null or empty for no condition.
	 * @param	committer
	 *			a basic regular expression matched against the committer, or
	 *			null or empty.
	 * @param	message
	 *			a basic regular expression matched against the commit message,
	 *			or null or empty.
	 * @param	invertMessage
	 *			true to select the commits whose message does not match.
	 * @param	since
	 *			"yyyy-MM-dd HH:mm[:ss]" or "yyyy-MM-dd", or null or empty.  Only
	 *			commits at or after this time are selected.
	 * @param	until
	 *			same format as since.  Only commits at or before this time are
	 *			selected.
	 * @throws	IllegalArgumentException
	 *			if a pattern or a date cannot be understood.
	 */
	public CommitFilter (String author, String committer, String message, boolean invertMessage, String since, String until)
	{
		m_author = blankToNull (author);
		m_committer = blankToNull (committer);
		m_message = blankToNull (message);
		m_invertMessage = invertMessage;
		m_since = blankToNull (since);
		m_until = blankToNull (until);

		m_authorPattern = compile (m_author, "author");
		m_committerPattern = compile (m_committer, "committer");
		m_messagePattern = compile (m_message, "message");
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

	private static Pattern compile (String basic, String field)
	{
		if (basic == null)
			return null;
		try
		{
			return Pattern.compile (toJavaRegex (basic));
		}
		catch (java.util.regex.PatternSyntaxException ex)
		{
			throw new IllegalArgumentException ("Invalid " + field + " pattern: " + basic);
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
			throw new IllegalArgumentException ("Unrecognized " + field + " date: " + text + " (use yyyy-MM-dd HH:mm[:ss])");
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
		return m_author == null && m_committer == null && m_message == null &&
			   m_since == null && m_until == null;
	}

	/**
	 * @return	true if the commit is selected.
	 */
	public boolean test (RevCommit commit)
	{
		if (m_authorPattern != null && !m_authorPattern.matcher (ident (commit.getAuthorIdent ())).find ())
			return false;
		if (m_committerPattern != null && !m_committerPattern.matcher (ident (commit.getCommitterIdent ())).find ())
			return false;
		if (m_messagePattern != null)
		{
			boolean found = m_messagePattern.matcher (commit.getFullMessage ()).find ();
			if (found == m_invertMessage)
				return false;
		}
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

	public String getAuthor ()
	{
		return m_author;
	}

	public String getCommitter ()
	{
		return m_committer;
	}

	public String getMessage ()
	{
		return m_message;
	}

	public boolean isInvertMessage ()
	{
		return m_invertMessage;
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
