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

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.regex.Pattern;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Assert;
import org.junit.Test;
import org.yuanheng.jgvt.relation.RelationNode;
import org.yuanheng.jgvt.relation.RelationTree;

/**
 * Tests the gitk-style commit filter on a repository made with JGit.
 *
 * @author	Heng Yuan
 */
public class TestCommitFilter
{
	private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm");

	/**
	 * Creates a linear history with four commits, oldest first:
	 * <pre>
	 * fix bug     author Alice, 2020-01-01 12:00
	 * add feature author Bob,   2021-06-01 12:00
	 * add thing   author Alice, 2022-03-01 12:00
	 * fix Bug     author Carol, committer Dan, 2023-01-01 12:00
	 * </pre>
	 */
	private static File createRepo () throws Exception
	{
		File dir = Files.createTempDirectory ("jgvt-filter-").toFile ();
		try (Git git = Git.init ().setDirectory (dir).call ())
		{
			commit (git, "1", "fix bug", ident ("Alice", "2020-01-01 12:00"), ident ("Alice", "2020-01-01 12:00"));
			commit (git, "2", "add feature", ident ("Bob", "2021-06-01 12:00"), ident ("Bob", "2021-06-01 12:00"));
			commit (git, "3", "add thing", ident ("Alice", "2022-03-01 12:00"), ident ("Alice", "2022-03-01 12:00"));
			commit (git, "4", "fix Bug", ident ("Carol", "2023-01-01 12:00"), ident ("Dan", "2023-01-01 12:00"));
		}
		return dir;
	}

	private static PersonIdent ident (String name, String when)
	{
		long millis = LocalDateTime.parse (when, FMT).atZone (ZoneId.systemDefault ()).toInstant ().toEpochMilli ();
		return new PersonIdent (new PersonIdent (name, name.toLowerCase () + "@example.com"), millis, 0);
	}

	private static void commit (Git git, String content, String message, PersonIdent author, PersonIdent committer) throws Exception
	{
		File f = new File (git.getRepository ().getWorkTree (), "a.txt");
		Files.write (f.toPath (), content.getBytes ("UTF-8"));
		git.add ().addFilepattern ("a.txt").call ();
		git.commit ().setMessage (message).setAuthor (author).setCommitter (committer).call ();
	}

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

	private static HashSet<String> select (GitRepo gitRepo, CommitFilter filter) throws Exception
	{
		HashSet<String> messages = new HashSet<String> ();
		for (RevCommit c : gitRepo.getCommitLogs (null, filter))
			messages.add (c.getShortMessage ());
		return messages;
	}

	private static HashSet<String> set (String... items)
	{
		HashSet<String> set = new HashSet<String> ();
		for (String item : items)
			set.add (item);
		return set;
	}

	private static boolean matches (String bre, String text)
	{
		return Pattern.compile (CommitFilter.toJavaRegex (bre)).matcher (text).find ();
	}

	@Test
	public void testBasicRegex () throws Exception
	{
		// ( ) { } | + ? are literal in a basic expression
		Assert.assertTrue (matches ("fix (bug)", "fix (bug)"));
		Assert.assertFalse (matches ("fix (bug)", "fix bug"));
		Assert.assertTrue (matches ("a+", "a+"));
		Assert.assertFalse (matches ("a+", "aa"));
		Assert.assertTrue (matches ("a?", "a?"));

		// their backslashed forms are special
		Assert.assertTrue (matches ("a\\+", "aa"));
		Assert.assertTrue (matches ("x\\?", "x"));
		Assert.assertTrue (matches ("a\\|b", "xbx"));
		Assert.assertTrue (matches ("\\(ab\\)\\{2\\}", "abab"));

		// word boundaries
		Assert.assertTrue (matches ("\\<fix\\>", "fix bug"));
		Assert.assertFalse (matches ("\\<fix\\>", "prefix"));

		// a leading '*' is literal
		Assert.assertTrue (matches ("*x", "a*x"));
		Assert.assertTrue (matches ("ab*", "abbb"));

		// bracket expressions and POSIX classes
		Assert.assertTrue (matches ("[[:digit:]][[:digit:]]", "v12"));
		Assert.assertFalse (matches ("^[^[:alpha:]]$", "a"));
		Assert.assertTrue (matches ("[a]]", "a]"));
		Assert.assertTrue (matches ("[.]", "."));
		Assert.assertFalse (matches ("[.]", "x"));

		// case sensitive, as gitk
		Assert.assertFalse (matches ("bug", "fix Bug"));
	}

	@Test
	public void testEmpty () throws Exception
	{
		Assert.assertTrue (new CommitFilter ("", " ", null, false, "", null).isEmpty ());
		Assert.assertFalse (new CommitFilter ("Alice", null, null, false, null, null).isEmpty ());
	}

	@Test
	public void testInvalidInput () throws Exception
	{
		assertRejected (null, null, "\\(", false, null, null);
		assertRejected (null, null, null, false, "2021-13-01", null);
		assertRejected (null, null, null, false, "yesterday", null);
		assertRejected (null, null, null, false, null, "2021-01-01 25:00");
	}

	private static void assertRejected (String author, String committer, String message, boolean invert, String since, String until)
	{
		try
		{
			new CommitFilter (author, committer, message, invert, since, until);
			Assert.fail ("invalid filter accepted");
		}
		catch (IllegalArgumentException ex)
		{
			// expected
		}
	}

	@Test
	public void testSelectCommits () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				Assert.assertEquals (set ("fix bug", "add feature", "add thing", "fix Bug"),
									 select (gitRepo, null));

				// fields are combined with AND
				Assert.assertEquals (set ("fix bug"),
									 select (gitRepo, new CommitFilter ("Alice", null, "fix", false, null, null)));

				// the same field is combined with OR
				Assert.assertEquals (set ("fix bug", "add feature", "add thing"),
									 select (gitRepo, new CommitFilter ("Alice\\|Bob", null, null, false, null, null)));

				// the committer is matched separately from the author
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, new CommitFilter (null, "Dan", null, false, null, null)));
				Assert.assertEquals (set (),
									 select (gitRepo, new CommitFilter (null, "Carol", null, false, null, null)));

				// message matching is case sensitive
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, new CommitFilter (null, null, "Bug", false, null, null)));
				Assert.assertEquals (set ("fix bug"),
									 select (gitRepo, new CommitFilter (null, null, "bug", false, null, null)));

				// "matches no" inverts only the message
				Assert.assertEquals (set ("add feature", "add thing"),
									 select (gitRepo, new CommitFilter (null, null, "fix", true, null, null)));
				Assert.assertEquals (set ("add feature"),
									 select (gitRepo, new CommitFilter ("Bob", null, "fix", true, null, null)));
				Assert.assertEquals (set ("fix bug", "fix Bug"),
									 select (gitRepo, new CommitFilter (null, null, "fix", false, null, null)));
			}
			finally
			{
				gitRepo.close ();
			}
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testDates () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				// full date and time bounds are inclusive
				Assert.assertEquals (set ("add feature", "add thing"),
									 select (gitRepo, new CommitFilter (null, null, null, false, "2021-06-01 12:00", "2022-03-01 12:00")));
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, new CommitFilter (null, null, null, false, "2022-03-01 12:01", null)));
				Assert.assertEquals (set ("fix bug"),
									 select (gitRepo, new CommitFilter (null, null, null, false, null, "2020-01-01 12:00:00")));
			}
			finally
			{
				gitRepo.close ();
			}
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testRelationTreeLinksNearestListedParents () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				// "add thing" is filtered out, so "fix Bug" is linked to "add feature"
				assertLinks (gitRepo, "Bob\\|Carol", new String[] { "add feature", "fix Bug" },
							 new String[][] { {}, { "add feature" } });

				// "add feature" is filtered out, so "add thing" is linked to "fix bug"
				assertLinks (gitRepo, "Alice", new String[] { "fix bug", "add thing" },
							 new String[][] { {}, { "fix bug" } });
			}
			finally
			{
				gitRepo.close ();
			}
		}
		finally
		{
			deleteTree (dir);
		}
	}

	/**
	 * @param	expectedParents
	 *			for each message in order, the messages of its expected parents.
	 */
	private static void assertLinks (GitRepo gitRepo, String author, String[] messages, String[][] expectedParents) throws Exception
	{
		ArrayList<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RevCommit c : gitRepo.getCommitLogs (null, new CommitFilter (author, null, null, false, null, null)))
			commits.add (c);
		Assert.assertEquals (messages.length, commits.size ());

		RelationTree tree = new RelationTree ();
		tree.addNodes (commits, gitRepo);
		for (int i = 0; i < messages.length; ++i)
		{
			RevCommit commit = find (commits, messages[i]);
			RelationNode node = tree.getNode (commit);
			Assert.assertNotNull (node);
			HashSet<String> parents = new HashSet<String> ();
			for (RelationNode p : node.getParents ())
				parents.add (p.getCommit ().getShortMessage ());
			Assert.assertEquals (set (expectedParents[i]), parents);
		}
	}

	private static RevCommit find (ArrayList<RevCommit> commits, String message)
	{
		for (RevCommit c : commits)
		{
			if (c.getShortMessage ().equals (message))
				return c;
		}
		throw new AssertionError ("commit not found: " + message);
	}
}
