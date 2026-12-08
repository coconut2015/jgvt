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

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;

import org.eclipse.jgit.lib.ObjectId;
import org.junit.Assert;
import org.junit.Test;

/**
 * @author Heng Yuan
 */
public class TestRelationEditList
{
	private final static ObjectId A = ObjectId.fromString ("1111111111111111111111111111111111111111");
	private final static ObjectId B = ObjectId.fromString ("2222222222222222222222222222222222222222");
	private final static ObjectId C = ObjectId.fromString ("3333333333333333333333333333333333333333");
	private final static ObjectId D = ObjectId.fromString ("4444444444444444444444444444444444444444");

	private static RelationEditList create ()
	{
		RelationEditList list = new RelationEditList ();
		list.add (A, 0);
		list.add (B, 1);
		list.add (C, 0);
		list.add (D, 1);
		return list;
	}

	@Test
	public void testRemoveById ()
	{
		RelationEditList list = create ();
		list.remove (A);
		Assert.assertEquals (3, list.size ());
		Assert.assertEquals (-1, list.getJoinParent (A));
		Assert.assertEquals (1, list.getJoinParent (B));
		Assert.assertEquals (0, list.getJoinParent (C));
		Assert.assertEquals (1, list.getJoinParent (D));

		// removing several entries one after another, as branch discovery does
		list.remove (C);
		list.remove (B);
		Assert.assertEquals (1, list.size ());
		Assert.assertEquals (1, list.getJoinParent (D));
		Assert.assertEquals (D, list.get (0).id);
	}

	@Test
	public void testRemoveByIndex ()
	{
		RelationEditList list = create ();
		list.remove (1);
		Assert.assertEquals (-1, list.getJoinParent (B));
		Assert.assertEquals (0, list.getJoinParent (A));
		Assert.assertEquals (0, list.getJoinParent (C));
		Assert.assertEquals (1, list.getJoinParent (D));
	}

	@Test
	public void testRemoveRange ()
	{
		RelationEditList list = create ();
		list.remove (0, 1);
		Assert.assertEquals (2, list.size ());
		Assert.assertEquals (-1, list.getJoinParent (A));
		Assert.assertEquals (-1, list.getJoinParent (B));
		Assert.assertEquals (0, list.getJoinParent (C));
		Assert.assertEquals (1, list.getJoinParent (D));

		list.removeAll ();
		Assert.assertEquals (0, list.size ());
		Assert.assertEquals (-1, list.getJoinParent (D));
	}

	@Test
	public void testUpdateAfterRemove ()
	{
		RelationEditList list = create ();
		list.remove (A);
		list.add (D, 0);
		Assert.assertEquals (3, list.size ());
		Assert.assertEquals (0, list.getJoinParent (D));
		list.add (A, 1);
		Assert.assertEquals (1, list.getJoinParent (A));
		Assert.assertEquals (A, list.get (3).id);
	}

	@Test
	public void testCloneIsIndependent ()
	{
		RelationEditList list = create ();
		RelationEditList copy = (RelationEditList) list.clone ();

		copy.remove (A);
		copy.remove (C);
		Assert.assertEquals (4, list.size ());
		Assert.assertEquals (0, list.getJoinParent (A));
		Assert.assertEquals (0, list.getJoinParent (C));

		list.add (B, 0);
		Assert.assertEquals (1, copy.getJoinParent (B));
	}

	@Test
	public void testEventIndices ()
	{
		RelationEditList list = create ();
		final ArrayList<RelationEditEvent> events = new ArrayList<RelationEditEvent> ();
		list.addListener (new RelationEditListener ()
		{
			@Override
			public void dataChanged (RelationEditEvent e)
			{
				events.add (e);
			}
		});

		list.remove (A);
		list.remove (C);	// now at index 1
		list.add (D, 0);	// now at index 1
		Assert.assertEquals (3, events.size ());
		Assert.assertEquals (RelationEditEvent.Type.Removed, events.get (0).getType ());
		Assert.assertEquals (0, events.get (0).getStart ());
		Assert.assertEquals (RelationEditEvent.Type.Removed, events.get (1).getType ());
		Assert.assertEquals (1, events.get (1).getStart ());
		Assert.assertEquals (RelationEditEvent.Type.Changed, events.get (2).getType ());
		Assert.assertEquals (1, events.get (2).getStart ());
	}

	@Test
	public void testMainParent () throws Exception
	{
		RelationEditList list = create ();
		Assert.assertEquals (-1, list.getMainParent (A));
		list.setMainParent (A, 1);
		Assert.assertEquals (1, list.getMainParent (A));

		// the choice is copied with the list
		RelationEditList copy = (RelationEditList) list.clone ();
		Assert.assertEquals (1, copy.getMainParent (A));

		// it is saved with the join entries and read back
		File file = Files.createTempFile ("jgvt-editlist-", ".properties").toFile ();
		try
		{
			Assert.assertTrue (RelationEditList.write (file, list));
			RelationEditList read = RelationEditList.read (file);
			Assert.assertEquals (1, read.getMainParent (A));
			Assert.assertEquals (list.size (), read.size ());
			Assert.assertEquals (list.getJoinParent (C), read.getJoinParent (C));
		}
		finally
		{
			file.delete ();
		}

		list.removeMainParent (A);
		Assert.assertEquals (-1, list.getMainParent (A));
	}
}
