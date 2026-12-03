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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A small tokenizer for syntax highlighting.  It recognizes comments, strings,
 * numbers and keywords of a few languages.  It is not a parser: the rules are
 * simple, so an unusual construct may be shown as plain text.
 *
 * @author	Heng Yuan
 */
public final class SyntaxHighlighter
{
	public enum TokenType
	{
		PLAIN,
		KEYWORD,
		STRING,
		COMMENT,
		NUMBER
	}

	/** a run of text with one type. */
	public static final class Span
	{
		private final TokenType m_type;
		private final int m_start;
		private final int m_end;

		Span (TokenType type, int start, int end)
		{
			m_type = type;
			m_start = start;
			m_end = end;
		}

		public TokenType getType ()
		{
			return m_type;
		}

		/** @return	the offset of the first character. */
		public int getStart ()
		{
			return m_start;
		}

		/** @return	the offset after the last character. */
		public int getEnd ()
		{
			return m_end;
		}
	}

	/** the lexical rules of a language. */
	public static final class Language
	{
		public static final Language JAVA = new Language (
				"abstract assert boolean break byte case catch char class const continue default do double " +
				"else enum extends final finally float for goto if implements import instanceof int interface " +
				"long native new package private protected public record return short static strictfp super " +
				"switch synchronized this throw throws transient try var void volatile while yield " +
				"true false null",
				"//", "/*", "*/", "\"'", false);

		public static final Language C = new Language (
				"auto bool break case catch char class const constexpr continue default delete do double else " +
				"enum explicit extern false float for friend goto if inline int long namespace new nullptr " +
				"operator override private protected public register restrict return short signed sizeof static " +
				"struct switch template this throw true try typedef typename union unsigned using virtual void " +
				"volatile while NULL",
				"//", "/*", "*/", "\"'", false);

		public static final Language PYTHON = new Language (
				"and as assert async await break class continue def del elif else except finally for from global " +
				"if import in is lambda nonlocal not or pass raise return try while with yield True False None",
				"#", null, null, "\"'", true);

		public static final Language JAVASCRIPT = new Language (
				"async await break case catch class const continue debugger default delete do else export extends " +
				"finally for function if import in instanceof let new of return super switch this throw try typeof " +
				"var void while with yield true false null undefined " +
				"interface type enum implements namespace readonly as any string number boolean never unknown",
				"//", "/*", "*/", "\"'`", false);

		public static final Language JSON = new Language (
				"true false null",
				null, null, null, "\"", false);

		public static final Language XML = new Language (
				"",
				null, "<!--", "-->", "\"'", false);

		public static final Language SHELL = new Language (
				"case do done elif else esac exit export fi for function if in local readonly return select shift " +
				"source then unset until while",
				"#", null, null, "\"'", false);

		private final Set<String> m_keywords;
		private final String m_lineComment;
		private final String m_blockStart;
		private final String m_blockEnd;
		private final String m_quotes;
		private final boolean m_tripleQuotes;

		/**
		 * @param	keywords
		 * 			the keywords, separated by spaces.
		 * @param	lineComment
		 * 			the start of a comment to the end of the line, or null.
		 * @param	blockStart
		 * 			the start of a comment that may span lines, or null.
		 * @param	blockEnd
		 * 			the end of a block comment.
		 * @param	quotes
		 * 			the characters that start a string.
		 * @param	tripleQuotes
		 * 			true if a string may start with three quotes and span lines.
		 */
		private Language (String keywords, String lineComment, String blockStart, String blockEnd,
				String quotes, boolean tripleQuotes)
		{
			m_keywords = new HashSet<String> (Arrays.asList (keywords.split (" ")));
			m_lineComment = lineComment;
			m_blockStart = blockStart;
			m_blockEnd = blockEnd;
			m_quotes = quotes;
			m_tripleQuotes = tripleQuotes;
		}

		private static final HashMap<String, Language> s_byExtension = new HashMap<String, Language> ();
		static
		{
			for (String ext : new String[] { "java" })
				s_byExtension.put (ext, JAVA);
			for (String ext : new String[] { "c", "h", "cc", "cpp", "cxx", "hh", "hpp", "hxx" })
				s_byExtension.put (ext, C);
			s_byExtension.put ("py", PYTHON);
			for (String ext : new String[] { "js", "jsx", "mjs", "ts", "tsx" })
				s_byExtension.put (ext, JAVASCRIPT);
			for (String ext : new String[] { "sh", "bash" })
				s_byExtension.put (ext, SHELL);
			s_byExtension.put ("json", JSON);
			for (String ext : new String[] { "xml", "xsd", "xsl", "xslt" })
				s_byExtension.put (ext, XML);
		}

		/**
		 * @param	path
		 * 			a file path.
		 * @return	the language of the file name extension, or null for a
		 * 			file that is shown as plain text.
		 */
		public static Language forPath (String path)
		{
			int index = path.lastIndexOf ('.');
			int slash = path.lastIndexOf ('/');
			if (index < 0 || index < slash)
				return null;
			return s_byExtension.get (path.substring (index + 1).toLowerCase (Locale.ROOT));
		}

		private boolean isLineCommentAt (String text, int i)
		{
			return m_lineComment != null && text.startsWith (m_lineComment, i);
		}

		private boolean isBlockCommentAt (String text, int i)
		{
			return m_blockStart != null && text.startsWith (m_blockStart, i);
		}

		private boolean isQuote (char c)
		{
			return m_quotes.indexOf (c) >= 0;
		}
	}

	private SyntaxHighlighter ()
	{
	}

	/**
	 * Splits the text into spans.  The spans cover the whole text in order,
	 * and the plain text between tokens is a span of its own.
	 *
	 * @param	text
	 * 			the text.
	 * @param	language
	 * 			the language of the text.
	 * @return	the spans.
	 */
	public static List<Span> tokenize (String text, Language language)
	{
		ArrayList<Span> spans = new ArrayList<Span> ();
		int n = text.length ();
		int plainStart = 0;
		int i = 0;
		while (i < n)
		{
			char c = text.charAt (i);
			int end = -1;
			TokenType type = null;
			if (language.isLineCommentAt (text, i))
			{
				end = text.indexOf ('\n', i);
				if (end < 0)
					end = n;
				type = TokenType.COMMENT;
			}
			else if (language.isBlockCommentAt (text, i))
			{
				int close = text.indexOf (language.m_blockEnd, i + language.m_blockStart.length ());
				end = close < 0 ? n : close + language.m_blockEnd.length ();
				type = TokenType.COMMENT;
			}
			else if (language.isQuote (c))
			{
				end = scanString (text, i, language);
				type = TokenType.STRING;
			}
			else if (Character.isDigit (c))
			{
				end = scanWhile (text, i, SyntaxHighlighter::isNumberPart);
				type = TokenType.NUMBER;
			}
			else if (isIdentifierStart (c))
			{
				end = scanWhile (text, i, SyntaxHighlighter::isIdentifierPart);
				if (language.m_keywords.contains (text.substring (i, end)))
				{
					type = TokenType.KEYWORD;
				}
			}

			if (type == null)
			{
				// plain text: the identifier or the character is part of the plain run
				i = end < 0 ? i + 1 : end;
				continue;
			}
			if (plainStart < i)
				spans.add (new Span (TokenType.PLAIN, plainStart, i));
			spans.add (new Span (type, i, end));
			i = end;
			plainStart = end;
		}
		if (plainStart < n)
			spans.add (new Span (TokenType.PLAIN, plainStart, n));
		return spans;
	}

	/**
	 * @return	the end of the string that starts at i.  An unterminated
	 * 			string ends before the end of its line.
	 */
	private static int scanString (String text, int i, Language language)
	{
		int n = text.length ();
		char quote = text.charAt (i);
		String triple = new String (new char[] { quote, quote, quote });
		if (language.m_tripleQuotes && text.startsWith (triple, i))
		{
			int close = text.indexOf (triple, i + 3);
			return close < 0 ? n : close + 3;
		}
		int j = i + 1;
		while (j < n)
		{
			char ch = text.charAt (j);
			if (ch == '\\')
			{
				j += 2;
				continue;
			}
			if (ch == quote)
				return j + 1;
			if (ch == '\n' && quote != '`')
				return j;
			++j;
		}
		return Math.min (j, n);
	}

	private interface CharTest
	{
		boolean test (char c);
	}

	private static int scanWhile (String text, int i, CharTest test)
	{
		int j = i + 1;
		while (j < text.length () && test.test (text.charAt (j)))
			++j;
		return j;
	}

	private static boolean isIdentifierStart (char c)
	{
		return Character.isLetter (c) || c == '_' || c == '$';
	}

	private static boolean isIdentifierPart (char c)
	{
		return Character.isLetterOrDigit (c) || c == '_' || c == '$';
	}

	private static boolean isNumberPart (char c)
	{
		return Character.isLetterOrDigit (c) || c == '_' || c == '.';
	}
}
