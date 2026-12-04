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

import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.util.Locale;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Assert;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.yuanheng.jgvt.gui.graph.GVTGraph;
import org.yuanheng.jgvt.gui.graph.GVTLabel;
import org.yuanheng.jgvt.gui.graph.IntList;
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

	@Test
	public void testRegion () throws Exception
	{
		GVTGraph graph = TestGVTGraph.createGraph (200, 7);
		// a small region around the first commit
		Rectangle2D region = new Rectangle2D.Double (graph.getX (0) - 5, graph.getY (0) - 5, 100, 60);
		IntList expected = new IntList ();
		graph.findNodes (region.getMinX (), region.getMinY (), region.getMaxX (), region.getMaxY (), expected);
		Assert.assertTrue (expected.size () > 0);
		Assert.assertTrue (expected.size () < graph.getNodeCount ());

		StringWriter writer = new StringWriter ();
		new SvgExporter (graph, 1000, region).write (writer);
		Document doc = DocumentBuilderFactory.newInstance ().newDocumentBuilder ().parse (new InputSource (new StringReader (writer.toString ())));
		// only the commits in the region, and one background rect
		Assert.assertEquals (expected.size () + 1, count (doc, "rect", false));
		Assert.assertEquals (expected.size (), count (doc, "text", false));
		Assert.assertEquals (fmtViewBox (region), doc.getDocumentElement ().getAttribute ("viewBox"));
	}

	private static String fmtViewBox (Rectangle2D r)
	{
		return String.format (Locale.ROOT, "%s %s %s %s", num (r.getMinX ()), num (r.getMinY ()), num (r.getWidth ()), num (r.getHeight ()));
	}

	private static String num (double v)
	{
		return v == Math.rint (v) ? Long.toString ((long) v) : String.format (Locale.ROOT, "%.2f", v);
	}

	@Test
	public void testNodeLimit () throws Exception
	{
		GVTGraph graph = TestGVTGraph.createGraph (200, 7);
		File dir = Files.createTempDirectory ("jgvt-svg-").toFile ();
		File file = new File (dir, "graph.svg");
		try
		{
			try
			{
				new SvgExporter (graph, graph.getNodeCount () - 1).save (file);
				Assert.fail ("a graph over the limit is refused");
			}
			catch (IOException ex)
			{
				Assert.assertTrue (ex.getMessage ().contains ("limited to"));
			}
			Assert.assertFalse (file.exists ());

			// a graph at the limit is exported
			new SvgExporter (graph, graph.getNodeCount ()).save (file);
			Assert.assertTrue (file.isFile ());
		}
		finally
		{
			file.delete ();
			dir.delete ();
		}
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
