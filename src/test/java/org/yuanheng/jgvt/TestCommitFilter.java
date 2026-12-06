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
		Assert.assertTrue (new CommitFilter (null, false, false, false, false, false, null, null).isEmpty ());
		Assert.assertTrue (new CommitFilter ("", false, true, true, true, false, "", null).isEmpty ());
		Assert.assertFalse (new CommitFilter ("Alice", false, true, false, false, false, null, null).isEmpty ());
		Assert.assertFalse (new CommitFilter (null, false, false, false, false, false, "2021-01-01", null).isEmpty ());
	}

	@Test
	public void testInvalidInput () throws Exception
	{
		// a pattern without any field
		assertRejected ("Alice", false, false, false, false, false, null, null);
		assertRejected ("\\(", false, true, false, false, false, null, null);
		assertRejected (null, false, false, false, false, false, "2021-13-01", null);
		assertRejected (null, false, false, false, false, false, "yesterday", null);
		assertRejected (null, false, false, false, false, false, null, "2021-01-01 25:00");
	}

	private static void assertRejected (String pattern, boolean matchCase, boolean author, boolean committer, boolean message,
										boolean invert, String since, String until)
	{
		try
		{
			new CommitFilter (pattern, matchCase, author, committer, message, invert, since, until);
			Assert.fail ("invalid filter accepted");
		}
		catch (IllegalArgumentException ex)
		{
			// expected
		}
	}

	/** the commits selected by a text pattern in the given fields, ignoring case. */
	private static CommitFilter text (String pattern, boolean author, boolean committer, boolean message)
	{
		return new CommitFilter (pattern, false, author, committer, message, false, null, null);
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

				// the text is matched ignoring case by default
				Assert.assertEquals (set ("fix bug", "add thing"),
									 select (gitRepo, text ("alice", true, false, false)));
				Assert.assertEquals (set ("fix bug", "fix Bug"),
									 select (gitRepo, text ("FIX", false, false, true)));

				// match case makes the text case sensitive
				Assert.assertEquals (set (),
									 select (gitRepo, new CommitFilter ("ALICE", true, true, false, false, false, null, null)));
				Assert.assertEquals (set ("fix bug", "add thing"),
									 select (gitRepo, new CommitFilter ("Alice", true, true, false, false, false, null, null)));
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, new CommitFilter ("Bug", true, false, false, true, false, null, null)));

				// the selected fields are ORed
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, text ("Carol", true, false, true)));
				Assert.assertEquals (set ("fix Bug", "fix bug", "add thing"),
									 select (gitRepo, text ("Alice\\|Dan", true, true, false)));
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, text ("Dan", false, true, false)));

				// only the selected fields are matched
				Assert.assertEquals (set (),
									 select (gitRepo, text ("Dan", true, false, true)));
				Assert.assertEquals (set (),
									 select (gitRepo, text ("Bob", false, false, true)));

				// the pattern is a basic regular expression, as in gitk
				Assert.assertEquals (set ("add feature", "fix Bug"),
									 select (gitRepo, text ("Bob\\|Carol", true, false, false)));
				Assert.assertEquals (set ("fix bug", "fix Bug"),
									 select (gitRepo, text ("fix", false, false, true)));
				Assert.assertEquals (set ("fix bug", "fix Bug"),
									 select (gitRepo, text ("bug", false, false, true)));

				// invert selects the commits that match none of the selected fields
				Assert.assertEquals (set ("add feature", "add thing"),
									 select (gitRepo, new CommitFilter ("fix", false, false, false, true, true, null, null)));
				Assert.assertEquals (set ("add feature", "fix Bug"),
									 select (gitRepo, new CommitFilter ("Alice", false, true, false, false, true, null, null)));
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

	/** the commits selected by a hash or a prefix of a hash. */
	private static CommitFilter hashFilter (String pattern)
	{
		return new CommitFilter (pattern, false, false, false, false, false, true, false, null, null);
	}

	@Test
	public void testHash () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				String hash = null;
				for (RevCommit c : gitRepo.getCommitLogs (null, null))
				{
					if (c.getShortMessage ().equals ("add thing"))
						hash = c.getName ();
				}
				Assert.assertNotNull (hash);

				// an abbreviated hash, or the full hash, finds the commit
				Assert.assertEquals (set ("add thing"), select (gitRepo, hashFilter (hash.substring (0, 7))));
				Assert.assertEquals (set ("add thing"), select (gitRepo, hashFilter (hash)));
				// a hash that no commit has
				Assert.assertEquals (set (), select (gitRepo, hashFilter ("0000000")));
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
									 select (gitRepo, new CommitFilter (null, false, false, false, false, false, "2021-06-01 12:00", "2022-03-01 12:00")));
				Assert.assertEquals (set ("fix Bug"),
									 select (gitRepo, new CommitFilter (null, false, false, false, false, false, "2022-03-01 12:01", null)));
				Assert.assertEquals (set ("fix bug"),
									 select (gitRepo, new CommitFilter (null, false, false, false, false, false, null, "2020-01-01 12:00:00")));

				// the dates are ANDed with the text
				Assert.assertEquals (set ("add thing"),
									 select (gitRepo, new CommitFilter ("Alice", false, true, false, false, false, "2021-01-01 00:00", null)));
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
	public void testRelationTreeDoesNotLinkFilteredParents () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				// "add thing" is filtered out, so "fix Bug" has no parent in the list
				assertLinks (gitRepo, text ("Bob\\|Carol", true, false, false), new String[] { "add feature", "fix Bug" },
							 new String[][] { {}, {} });

				// "add feature" is filtered out, so "add thing" has no parent in the list
				assertLinks (gitRepo, text ("Alice", true, false, false), new String[] { "fix bug", "add thing" },
							 new String[][] { {}, {} });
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
	private static void assertLinks (GitRepo gitRepo, CommitFilter filter, String[] messages, String[][] expectedParents) throws Exception
	{
		ArrayList<RevCommit> commits = new ArrayList<RevCommit> ();
		for (RevCommit c : gitRepo.getCommitLogs (null, filter))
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

	@Test
	public void testFilterOnCloneUrl () throws Exception
	{
		// File > Open URL: the clone has remote branches but no working tree
		File dir = createRepo ();
		try
		{
			GitRepo clone = GitRepo.cloneUrl (dir.getAbsolutePath (), new GitRepo.CloneMonitor ());
			try
			{
				Assert.assertEquals (set ("fix bug", "add thing"),
									 select (clone, text ("Alice", true, false, false)));
				assertLinks (clone, text ("Alice", true, false, false), new String[] { "fix bug", "add thing" },
							 new String[][] { {}, {} });
			}
			finally
			{
				clone.close ();
			}
		}
		finally
		{
			deleteTree (dir);
		}
	}

	@Test
	public void testRefNamesAndMissingCommits () throws Exception
	{
		File dir = createRepo ();
		try
		{
			GitRepo gitRepo = new GitRepo (dir);
			try
			{
				ArrayList<RevCommit> commits = new ArrayList<RevCommit> ();
				for (RevCommit c : gitRepo.getCommitLogs (null, null))
					commits.add (c);
				RevCommit fixBug = find (commits, "fix bug");

				// the name is matched only when it is selected
				CommitFilter byName = new CommitFilter ("topic", false, true, false, false, false, false, null, null);
				Assert.assertTrue (byName.test ("refs/heads/topic", null));
				Assert.assertFalse (byName.test ("refs/heads/master", fixBug));

				// a commit field is matched only when it is selected
				CommitFilter byAuthor = new CommitFilter ("Alice", false, false, true, false, false, false, null, null);
				Assert.assertTrue (byAuthor.test ("refs/heads/master", fixBug));
				Assert.assertFalse (byAuthor.test ("refs/heads/master", null));

				// a ref whose commit is not in the tree matches no commit field
				CommitFilter byNameOrAuthor = new CommitFilter ("Alice", false, true, true, false, false, false, null, null);
				Assert.assertTrue (byNameOrAuthor.test ("refs/heads/master", fixBug));
				Assert.assertFalse (byNameOrAuthor.test ("refs/heads/master", null));
				Assert.assertTrue (byNameOrAuthor.test ("refs/heads/Alice", null));

				// dates exclude a ref whose commit is unknown
				CommitFilter dated = new CommitFilter ("topic", false, true, false, false, false, false, "2000-01-01", null);
				Assert.assertFalse (dated.test ("refs/heads/topic", null));

				// invert applies to the name too
				CommitFilter inverted = new CommitFilter ("topic", false, true, false, false, false, true, null, null);
				Assert.assertFalse (inverted.test ("refs/heads/topic", null));
				Assert.assertTrue (inverted.test ("refs/heads/main", null));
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
