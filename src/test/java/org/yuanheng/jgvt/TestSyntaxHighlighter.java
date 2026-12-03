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
import java.util.List;

import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.SyntaxHighlighter.Language;
import org.yuanheng.jgvt.SyntaxHighlighter.Span;
import org.yuanheng.jgvt.SyntaxHighlighter.TokenType;

/**
 * Tests the syntax highlighting tokenizer.
 *
 * @author	Heng Yuan
 */
public class TestSyntaxHighlighter
{
	/** @return	the non-plain spans as "TYPE:text". */
	private static List<String> tokens (String text, Language language)
	{
		ArrayList<String> result = new ArrayList<String> ();
		for (Span span : SyntaxHighlighter.tokenize (text, language))
		{
			if (span.getType () != TokenType.PLAIN)
				result.add (span.getType () + ":" + text.substring (span.getStart (), span.getEnd ()));
		}
		return result;
	}

	/** checks that the spans cover the whole text, in order, without gaps. */
	private static void assertCovers (String text, Language language)
	{
		int offset = 0;
		for (Span span : SyntaxHighlighter.tokenize (text, language))
		{
			Assert.assertEquals (offset, span.getStart ());
			Assert.assertTrue (span.getEnd () > span.getStart ());
			offset = span.getEnd ();
		}
		Assert.assertEquals (text.length (), offset);
	}

	@Test
	public void testJava ()
	{
		String text = "int x = 1; // note\nString s = \"a\\\"b\";";
		Assert.assertEquals (java.util.Arrays.asList (
				"KEYWORD:int", "NUMBER:1", "COMMENT:// note", "STRING:\"a\\\"b\""),
				tokens (text, Language.JAVA));
		assertCovers (text, Language.JAVA);
	}

	@Test
	public void testBlockCommentSpansLines ()
	{
		String text = "a /* one\ntwo */ b";
		Assert.assertEquals (java.util.Arrays.asList ("COMMENT:/* one\ntwo */"), tokens (text, Language.C));
		assertCovers (text, Language.C);
	}

	@Test
	public void testUnterminatedStringEndsAtLine ()
	{
		String text = "x = \"abc\ny";
		Assert.assertEquals (java.util.Arrays.asList ("STRING:\"abc"), tokens (text, Language.JAVA));
	}

	@Test
	public void testIdentifiersAreNotNumbers ()
	{
		Assert.assertEquals (java.util.Arrays.asList (), tokens ("var1 abc_2", Language.JAVA));
	}

	@Test
	public void testPythonHashCommentAndTripleQuotes ()
	{
		String text = "def f():  # c\n    \"\"\"doc\nstring\"\"\"\n    return 0x1F";
		Assert.assertEquals (java.util.Arrays.asList (
				"KEYWORD:def", "COMMENT:# c", "STRING:\"\"\"doc\nstring\"\"\"", "KEYWORD:return", "NUMBER:0x1F"),
				tokens (text, Language.PYTHON));
		assertCovers (text, Language.PYTHON);
	}

	@Test
	public void testJavaScriptTemplateStringSpansLines ()
	{
		String text = "const s = `a\nb`;";
		Assert.assertEquals (java.util.Arrays.asList ("KEYWORD:const", "STRING:`a\nb`"),
				tokens (text, Language.JAVASCRIPT));
	}

	@Test
	public void testJson ()
	{
		String text = "{\"a\": true, \"n\": -1.5, \"z\": null}";
		Assert.assertEquals (java.util.Arrays.asList (
				"STRING:\"a\"", "KEYWORD:true", "STRING:\"n\"", "NUMBER:1.5", "STRING:\"z\"", "KEYWORD:null"),
				tokens (text, Language.JSON));
		assertCovers (text, Language.JSON);
	}

	@Test
	public void testXml ()
	{
		String text = "<!-- note -->\n<a x='1' y=\"2\">text</a>";
		Assert.assertEquals (java.util.Arrays.asList (
				"COMMENT:<!-- note -->", "STRING:'1'", "STRING:\"2\""),
				tokens (text, Language.XML));
		assertCovers (text, Language.XML);
	}

	@Test
	public void testShell ()
	{
		String text = "if [ -f x ]; then echo \"hi\"; fi # done";
		Assert.assertEquals (java.util.Arrays.asList (
				"KEYWORD:if", "KEYWORD:then", "STRING:\"hi\"", "KEYWORD:fi", "COMMENT:# done"),
				tokens (text, Language.SHELL));
	}

	@Test
	public void testForPath ()
	{
		Assert.assertSame (Language.JAVA, SyntaxHighlighter.Language.forPath ("src/A.JAVA"));
		Assert.assertSame (Language.XML, SyntaxHighlighter.Language.forPath ("pom.xml"));
		Assert.assertSame (Language.JSON, SyntaxHighlighter.Language.forPath ("a/b.json"));
		Assert.assertNull (SyntaxHighlighter.Language.forPath ("README"));
		Assert.assertNull (SyntaxHighlighter.Language.forPath ("dir.x/README"));
		Assert.assertNull (SyntaxHighlighter.Language.forPath ("a.txt"));
	}

	@Test
	public void testEmptyText ()
	{
		Assert.assertTrue (SyntaxHighlighter.tokenize ("", Language.JAVA).isEmpty ());
	}
}
