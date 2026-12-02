/*
 * Copyright (c) 2019-2026 Heng Yuan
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
package org.yuanheng.jgvt.relation.discovery;

import java.util.Set;

import org.yuanheng.jgvt.relation.BranchLog;
import org.yuanheng.jgvt.relation.RelationBranch;
import org.yuanheng.jgvt.relation.RelationNode;

/**
 * For this case, branch A's first node is the 2nd to the last of branch B.
 * branch A's second node's second parent is the last node of the branch B.
 * In this case, branch A's second node's parents should be swapped such
 * that we get a much longer branch B.  The parents are swapped only when
 * the merge message names B as the main line, or, without a hint, when
 * "trust parent 0" is off.
 *
 * Case: React-0db777
 *
 * @author	Heng Yuan
 */
class SwapParentsLongerChainAlgorithm implements DiscoveryAlgorithm
{
	@Override
	public void discover (Set<RelationBranch> branches, Set<RelationBranch> checkBranches, int iteration, BranchLog log)
	{
		for (RelationBranch branch : branches)
		{
			// if the chain is smaller than 3, not worth doing it.
			if (branch.size () < 3)
				continue;

			RelationNode firstNode = branch.getFirst ();
			if (firstNode.getParents ().length != 1)
				continue;
			RelationNode secondNode = branch.getOrderedList ().get (1);
			if (secondNode.getParents ().length != 2)
				continue;

			RelationBranch parentBranch = firstNode.getParents ()[0].getRelationBranch ();
			if (secondNode.getParents ()[1].getRelationBranch () != parentBranch)
				continue;
			if (parentBranch.getLast () != secondNode.getParents ()[1])
				continue;
			boolean hint = secondNode.getMainParent () == secondNode.getParents ()[1];
			if (!DiscoveryUtils.mayJoinRight (secondNode, secondNode.getParents ()[1]))
				continue;

			// the first node is in a branch by itself
			new RelationBranch (firstNode);

			if (branch.mergeParent (parentBranch))
			{
				log.log (firstNode, hint ? "SPLC hint" : "SPLC", iteration);
				checkBranches.add (branch);
			}
		}
	}
}
