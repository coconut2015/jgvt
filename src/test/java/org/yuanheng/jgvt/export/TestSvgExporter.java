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

import java.io.StringReader;
import java.io.StringWriter;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Assert;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTLabel;
import org.yuanheng.jgvt.gui.graph.TestGVTGraph;

/**
 * @author Heng Yuan
 */
public class TestSvgExporter
{
	@Test
	public void testSvg () throws Exception
	{
		GVTGraph graph = TestGVTGraph.createGraph (200, 7);
		StringWriter writer = new StringWriter ();
		new SvgExporter (graph).write (writer);

		Document doc = DocumentBuilderFactory.newInstance ().newDocumentBuilder ().parse (new InputSource (new StringReader (writer.toString ())));
		Assert.assertEquals ("svg", doc.getDocumentElement ().getTagName ());
		// one background rect + one rect per node (labels are class "ref")
		Assert.assertEquals (graph.getNodeCount () + 1, count (doc, "rect", false));
		// one path per edge + one per arrow marker
		Assert.assertEquals (graph.getEdgeCount () + 2, doc.getElementsByTagName ("path").getLength ());
		// one text per node, and one per label part
		Assert.assertEquals (graph.getNodeCount (), count (doc, "text", false));
		int labelTexts = 0;
		for (int i = 0; i < graph.getNodeCount (); ++i)
			for (GVTLabel label : graph.getRefLabels (i))
				labelTexts += label.getPrefix ().length () > 0 ? 2 : 1;
		Assert.assertEquals (labelTexts, count (doc, "text", true));
	}

	private static int count (Document doc, String tag, boolean ref)
	{
		NodeList list = doc.getElementsByTagName (tag);
		int count = 0;
		for (int i = 0; i < list.getLength (); ++i)
		{
			boolean isRef = "ref".equals (((Element) list.item (i)).getAttribute ("class"));
			if (isRef == ref)
				++count;
		}
		return count;
	}
}
