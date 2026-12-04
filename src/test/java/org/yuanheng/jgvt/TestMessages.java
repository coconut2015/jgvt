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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.TreeSet;

import org.junit.Assert;
import org.junit.Test;

/**
 * The English and Simplified Chinese texts have the same keys, and the
 * language is chosen as set.
 *
 * @author	Heng Yuan
 */
public class TestMessages
{
	private static TreeSet<String> keys (String name) throws IOException
	{
		Properties properties = new Properties ();
		try (InputStream in = TestMessages.class.getResourceAsStream (name))
		{
			Assert.assertNotNull (name, in);
			try (Reader reader = new InputStreamReader (in, StandardCharsets.UTF_8))
			{
				properties.load (reader);
			}
		}
		return new TreeSet<String> (properties.stringPropertyNames ());
	}

	@Test
	public void testSameKeys () throws Exception
	{
		TreeSet<String> english = keys ("/org/yuanheng/jgvt/messages.properties");
		TreeSet<String> chinese = keys ("/org/yuanheng/jgvt/messages_zh_CN.properties");
		Assert.assertEquals (english, chinese);
	}

	@Test
	public void testLanguage () throws Exception
	{
		try
		{
			// English is the default: a missing or empty setting is English
			Messages.setLanguage (null);
			Assert.assertEquals (Messages.EN, Messages.getLanguage ());
			Messages.setLanguage ("");
			Assert.assertEquals (Messages.EN, Messages.getLanguage ());

			Messages.setLanguage (Messages.EN);
			Assert.assertEquals (Messages.EN, Messages.getLanguage ());
			Assert.assertEquals ("Exit", Messages.get ("action.exit"));
			// a missing key shows the key itself
			Assert.assertEquals ("no.such.key", Messages.get ("no.such.key"));

			// arguments are put in the placeholders; the numbers are formatted
			Assert.assertEquals ("Commit abc is not in the graph.", Messages.get ("msg.notInGraph", "abc"));
			String limit = Messages.get ("export.limit", 6, 5);
			Assert.assertTrue (limit, limit.startsWith ("The graph has 6 commits.  The export is limited to 5 commits"));

			Messages.setLanguage (Messages.ZH_CN);
			Assert.assertEquals (Messages.ZH_CN, Messages.getLanguage ());
			Assert.assertEquals ("退出", Messages.get ("action.exit"));
			Assert.assertEquals ("提交 abc 不在图中。", Messages.get ("msg.notInGraph", "abc"));
		}
		finally
		{
			// the other tests expect English
			Messages.setLanguage (Messages.EN);
		}
	}
}
