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
package org.yuanheng.jgvt.export;

import java.io.IOException;

import org.junit.Assert;
import org.junit.Test;

/**
 * @author	Heng Yuan
 */
public class TestExportLimit
{
	@Test
	public void testLimit () throws IOException
	{
		// at the limit is allowed
		ExportLimit.check (5, 5);
		ExportLimit.check (0, 5);
	}

	@Test
	public void testOverLimit ()
	{
		try
		{
			ExportLimit.check (6, 5);
			Assert.fail ("a graph over the limit is refused");
		}
		catch (IOException ex)
		{
			Assert.assertTrue (ex.getMessage ().contains ("6 commits"));
			Assert.assertTrue (ex.getMessage ().contains ("limited to 5 commits"));
		}
	}
}
