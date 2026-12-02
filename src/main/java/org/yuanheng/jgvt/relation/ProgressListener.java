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
package org.yuanheng.jgvt.relation;

/**
 * Receives progress reports while a relation tree is built.  It is called
 * from the thread building the tree, so implementations must be cheap and
 * thread safe.
 *
 * @author Heng Yuan
 */
public interface ProgressListener
{
	/** A listener that ignores all reports. */
	public final static ProgressListener NONE = (task, done, total) -> {};

	/**
	 * @param	task
	 *			a short description of the current task.
	 * @param	done
	 *			the amount of work done.
	 * @param	total
	 *			the total amount of work, or 0 / negative if unknown.
	 */
	public void progress (String task, int done, int total);
}
