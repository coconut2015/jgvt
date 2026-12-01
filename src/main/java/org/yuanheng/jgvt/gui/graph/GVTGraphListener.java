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
package org.yuanheng.jgvt.gui.graph;

import java.awt.geom.Rectangle2D;

/**
 * Listener for changes in GVTGraph.
 *
 * @author Heng Yuan
 */
public interface GVTGraphListener
{
	/**
	 * The entire graph has been replaced.
	 */
	public void graphChanged (GVTGraph graph);

	/**
	 * A region of the graph has been changed (e.g. a node is moved).
	 *
	 * @param	region
	 *			the region in graph coordinates that needs to be repainted.
	 * @param	boundsChanged
	 *			true if the overall graph bounds are changed.
	 */
	public void regionChanged (GVTGraph graph, Rectangle2D region, boolean boundsChanged);

	/**
	 * The selected node is changed.
	 *
	 * @param	oldIndex
	 *			the previously selected node index, or -1.
	 * @param	newIndex
	 *			the newly selected node index, or -1.
	 */
	public void selectionChanged (GVTGraph graph, int oldIndex, int newIndex);
}
