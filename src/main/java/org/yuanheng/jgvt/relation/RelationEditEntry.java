/*
 * Copyright (c) 2019 Heng Yuan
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
package org.yuanheng.jgvt.relation;

import org.eclipse.jgit.lib.ObjectId;

/**
 * @author	Heng Yuan
 */
public class RelationEditEntry
{
	public ObjectId	id;
	/**
	 * The index of the parent: the parent to join, or, if {@link #mainLine} is
	 * set, the parent that is the main line.
	 */
	public int		mergeParent;
	/** true for a choice of the main line, false for a join. */
	public boolean	mainLine;
}
