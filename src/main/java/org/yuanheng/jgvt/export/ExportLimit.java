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
import java.util.Locale;

/**
 * The limit on the number of commits of a graph export, so that the file
 * stays viewable.  Shared by the SVG and the DOT exports.
 *
 * @author	Heng Yuan
 */
final class ExportLimit
{
	private ExportLimit ()
	{
	}

	/**
	 * @param	numNodes
	 *			the number of commits to export.
	 * @param	maxNodes
	 *			the most commits the export may have.
	 * @throws	IOException
	 *			if the graph has more commits than the limit.
	 */
	static void check (int numNodes, int maxNodes) throws IOException
	{
		if (numNodes > maxNodes)
		{
			throw new IOException (String.format (Locale.ROOT,
				"The graph has %,d commits.  The export is limited to %,d commits, so the file stays viewable.  "
				+ "The limit can be changed in Preferences.", numNodes, maxNodes));
		}
	}
}
