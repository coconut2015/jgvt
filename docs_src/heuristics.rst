Branch Discovery Heuristics
===========================

Git does not record which branch a commit was made on.  A branch is only a
movable pointer to its newest commit, and once a branch is merged or deleted,
all that is left is the commit graph.  To draw a ClearCase style version tree,
jgvt has to guess which commits belong together as one branch.  This page
describes the rules it uses, why each rule makes sense, and where it can
guess wrong.

When jgvt guesses wrong, you can correct it; see `Correcting a Wrong Guess`_.

Terms
-----

Segment
    A chain of commits that jgvt has put into the same branch so far.  Its
    *first* commit is the oldest and its *last* commit the newest.  Each
    segment is drawn in its own column.

Parent 0 and parent 1
    A merge commit has two (or more) parents.  Parent 0 is the commit that
    was checked out when the merge was made; parent 1 is the commit that was
    merged in.  For a pull request merged on GitHub, parent 0 is the target
    branch (for example ``master``) and parent 1 is the pull request branch.

Trust Parent 0
    A preference, on by default.  When it is on, jgvt prefers to continue a
    branch through parent 0.

Reading the Diagrams
--------------------

Each diagram shows a small commit graph before and after a rule is applied.

* Time runs downward: the oldest commit is at the top, as in jgvt's default
  "Ordered Rows" layout.
* Each commit is colored by its segment.  Commits with the same color belong
  to the same branch.
* A solid arrow is a parent 0 link.  A dashed red arrow is a parent 1
  (merged in) link.
* The commit that the rule looks at has a thick outline.  In "After", the
  link the rule joins is drawn thick and black.

Phase 1: Main Branch and Segments
---------------------------------

**Main branch.**  jgvt first picks the newest commit of the main branch.  It
looks for these branches, local or remote, in this order:

1. the remote's default branch, which a clone records as ``origin/HEAD``;
2. ``master``;
3. ``main``;
4. ``gh-pages``.

When the local branch and the remote branch differ, the one with the newer
commit is used.  If none of the branches exists, jgvt uses ``HEAD``, and
failing that, the newest commit.  From there it follows parent 0 down to the
first commit of the repository.  These commits form the main branch, drawn in
the leftmost column.

**Segments.**  It then walks the remaining commits, starting from merge
commits and from commits without children (oldest first).  It keeps adding
commits to a segment as long as there is no doubt: a commit with one parent
whose parent has one child.  It stops at every merge and at every fork, which
leaves many short segments.

.. image:: _static/images/heuristics/initial.svg

*Justification.*  Following parent 0 from ``master`` is the most common way
to define a main line (``git log --first-parent`` does the same).  Stopping
at every merge and fork leaves the hard decisions to the rules of phase 2.

*Issues.*

* The main branch is fixed here and is never revisited.  A "foxtrot" merge
  puts some commits on the wrong line: someone merges ``master`` into
  their feature branch (for example with ``git pull``), then pushes, and
  ``master`` fast-forwards to that merge.  ``master``'s parent 0 chain now
  runs through the feature branch (``F1``, ``F2``), and the real main line
  commit ``B`` appears as a side branch.  It is up to the user to correct
  it when they see one; see `Correcting a Wrong Guess`_.

  .. image:: _static/images/heuristics/foxtrot.svg

* ``develop`` (git-flow) is not recognized, so in a git-flow repository the
  quiet ``master`` is drawn as the main branch.
* Other branch names (for example ``release/1.2``) are not used to build
  segments; their newest commits are treated like any other leaf.

Merge Message Hints
-------------------

Before phase 2, jgvt reads the message of each merge commit with two
parents.  A merge message names the merged branch (parent 1) and, unless it
is the default branch, the branch merged into (parent 0).  Comparing the two
names often tells which side is the main line, the evidence that the unsafe
rules below otherwise have to guess.

.. list-table::
	:header-rows: 1
	:widths: 55 15 30

	* - Message
	  - Main line
	  - Why
	* - ``Merge pull request #N from owner/X`` (GitHub)
	  - parent 0
	  - merged into the base branch
	* - ``Merge branch 'X' into 'Y'`` with ``See merge request group/project!N`` (GitLab)
	  - by name, else parent 0
	  - merged into the target branch
	* - ``Merge branch 'X'``
	  - parent 0
	  - Git leaves out "into" for the default branch
	* - ``Merge branch 'X' into Y``
	  - by name
	  - also GitHub's "Update branch"
	* - ``Merge branch 'master' of <url>``, ``Merge remote-tracking branch 'origin/master'``
	  - parent 1
	  - ``git pull``: local commits (parent 0) and the shared line (parent 1)
	* - ``Merge branch 'X' of <url> into X``
	  - parent 1
	  - the same branch from another repository
	* - anything else (``Merge tag``, edited or tool specific messages)
	  - no hint
	  -

"By name" ranks the two branch names: main line names (``master``,
``main``, ``develop``, ``trunk`` and the remote's default branch) rank above
release names (``release/*``, ``hotfix-*``, ``*-stable``, ``1.2.x``,
``v1.2``), which rank above any other name.  The higher ranked side is the
main line.  Two names of the same rank give no hint, except for a GitHub
pull request or a GitLab merge request, which is merged into its base.

*Issues.*  Messages are free text: people edit them, and other tools write
their own formats, which give no hint.  Git's ``merge.suppressDest`` setting
changes when "into" is left out.  The hints are only used by the unsafe
rules; the main branch and the safe rules do not use them yet.

Phase 2: Joining Segments
-------------------------

The rules below join a segment to a parent or child segment.  Each rule looks
at the ends of segments (the first commit and its parents, or the last commit
and its children) and joins two segments when it recognizes a pattern.

The rules run in rounds, in a fixed order (the "Runs" column below).  First
only the *safe* rules run, round after round, until nothing changes.  Then
the safe and the *unsafe* rules run together until nothing changes.  The
short code after each name is what jgvt prints for the rule in its debug
output.

This page lists the rules by how serious their known issues are (none,
minor, moderate, significant), and within the same severity from the
simplest to the most involved.

.. list-table::
	:header-rows: 1
	:widths: 50 12 12 26

	* - Rule
	  - Kind
	  - Runs
	  - Issues
	* - `Single Child (1CM)`_
	  - safe
	  - 1
	  - None
	* - `Two Children, One Merge Parent (TCOMP)`_
	  - safe
	  - 11
	  - None
	* - `Side Merge, Single Child (SM1C)`_
	  - safe
	  - 2
	  - None
	* - `Parent Side Branch Parent (PSBP)`_
	  - safe
	  - 3
	  - None
	* - `Two Children (2CM)`_
	  - safe
	  - 4
	  - None
	* - `Parallel Parents (PP)`_
	  - safe
	  - 12
	  - None
	* - `Repeat Merge (RM)`_
	  - safe
	  - 6
	  - None
	* - `Merge Out, Merge In (MOMI)`_
	  - safe
	  - 9
	  - None
	* - `Multiple Children (MC)`_
	  - safe
	  - 5
	  - None
	* - `Merge Parent (MP)`_
	  - safe
	  - 7
	  - None
	* - `Grand Parent Side Merge (GPSM)`_
	  - safe
	  - 10
	  - None
	* - `Merge Pull Request (MPR)`_
	  - safe
	  - 8
	  - Minor
	* - `Diamond Merge Left Parent (DMLP, unsafe)`_
	  - unsafe
	  - 14
	  - Minor
	* - `Side Branch Merge Child (SBMC, unsafe)`_
	  - unsafe
	  - 15
	  - Minor
	* - `Swap Parents, Longer Chain (SPLC, unsafe)`_
	  - unsafe
	  - 16
	  - Minor
	* - `Diamond Swap Parents, Two Long Chains (DSPTLC, unsafe)`_
	  - unsafe
	  - 17
	  - Minor
	* - `Trust Parent 0 (TP0)`_
	  - safe
	  - 13
	  - Moderate

Single Child (1CM)
^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose first commit has one parent, and that parent
has no other child.

**Does** join the segment to its parent's segment.

.. image:: _static/images/heuristics/single_child.svg

*Justification.*  Nothing else can continue the parent, so the two segments
must be one branch.

*Issues.*  None known.

Two Children, One Merge Parent (TCOMP)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has two children: one starts a
segment and has only this parent, and the other is already in the middle of
another segment.

**Does** join the segment to the child that starts a segment.

.. image:: _static/images/heuristics/two_children_one_merge_parent.svg

*Justification.*  The other child (``Y``) belongs to another branch, which
merged ``X2`` in.  The free child is the only possible continuation.

*Issues.*  None known.

Side Merge, Single Child (SM1C)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit, where one parent is
the last commit of its segment and has no other child, and the other parent
is in the middle of its segment.

**Does** join the segment to the parent that ends its segment.  This can be
either parent: the diagram shows parent 0, and the mirror case joins through
parent 1.

.. image:: _static/images/heuristics/side_merge_single_child.svg

*Justification.*  The branch of ``Y2`` already continues (to ``Y3``), and a
branch is a single chain, so ``M`` cannot continue ``Y2``'s branch.  The
parent that ends its segment is the only possible continuation.  For the
same reason, joining through parent 1 in the mirror case does not go against
Trust Parent 0: parent 0's branch is already taken.  (Which of ``Y2``'s
children continues ``Y2``'s branch, here ``Y3``, was decided earlier, by
other rules.)

*Issues.*  None known.

Parent Side Branch Parent (PSBP)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose parent 1 is in
the middle of its segment, and whose parent 0 has no other child that starts
a segment.  Other children of parent 0 may already be part of other
segments, such as ``W`` below.

**Does** join the segment to parent 0's segment.  The mirror case (parent 1
ends its segment, parent 0 is in the middle of its segment) joins through
parent 1.

.. image:: _static/images/heuristics/parent_side_branch_parent.svg

*Justification.*  The same reasoning as Side Merge, Single Child, extended to
a parent 0 that was also merged elsewhere (``X2`` into ``W``).  In the mirror
case, parent 0's branch is already taken, so joining through parent 1 does
not go against Trust Parent 0.

*Issues.*  None known.

Two Children (2CM)
^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has two children, both starting
segments, where one child's segment ends by merging into the other child's
segment.

**Does** join the segment to the child whose segment receives the merge.

.. image:: _static/images/heuristics/two_children.svg

*Justification.*  This is a branch that forks off and is merged back: the
short side (``S1``, ``S2``) returns to the line it came from, so the other
child (``C1``) continues that line.

*Issues.*  None known.

Parallel Parents (PP)
^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has two children, both starting
segments: one is a merge that has this commit as parent 1 (and its parent 0
ends a segment), and the other has only this parent.

**Does** join the segment to the child with a single parent.

.. image:: _static/images/heuristics/parallel_parents.svg

*Justification.*  The merge ``C1`` continues its parent 0 (``P``); ``X2``
was only merged into it.

*Issues.*  None known.

Repeat Merge (RM)
^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has two children: one is already
in the middle of another segment (a merge into another line), and the other
starts a segment that later merges into that same line.

**Does** join the segment to the child that starts a segment.

.. image:: _static/images/heuristics/repeat_merge.svg

*Justification.*  A branch merged into the main line more than once: the
branch is merged at ``M1``, keeps going (``L1``, ``L2``), and is merged
again at ``M3``.

*Issues.*  None known.

Merge Out, Merge In (MOMI)
^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose parent 0 ends
its segment, where parent 0 was also merged earlier into the segment of
parent 1.

**Does** join the segment to parent 0's segment.

.. image:: _static/images/heuristics/merge_out_merge_in.svg

*Justification.*  Two branches exchange changes: ``L2`` is merged into
``R``, then ``R`` is merged back into ``L``.  The second merge continues
``L``.

*Issues.*  None known.

Multiple Children (MC)
^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has three or more children, all
starting segments, where more than half of the other child segments end by
merging into the same sibling segment (2 of 3 children, 2 of 4, 3 of 5, and
so on).  The children are checked in their order, so ties are always
resolved the same way.

**Does** join the segment to that sibling.

.. image:: _static/images/heuristics/multiple_children.svg

*Justification.*  The same as Two Children: the line that the side branches
return to is the continuation.

*Issues.*  None known.

Merge Parent (MP)
^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit and whose last
commit has a single child, where one parent's segment forked off the other
parent's segment, and the segment later merges back into the segment it
forked from.

**Does** join the segment to the parent on the side branch.

.. image:: _static/images/heuristics/merge_parent.svg

*Justification.*  A side branch takes in the latest main line (``R2`` merged
into ``B``) before it is merged back.  The merge commit ``B`` belongs to the
side branch, not to the main line.

*Issues.*  None known.

Grand Parent Side Merge (GPSM)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose two parents'
segments both come from the same commit ``G``.  Parent 1 has no other child
and its segment starts with an ordinary commit; parent 0 ends its segment,
and its segment starts with a merge commit whose parent 0 is ``G``.

**Does** join the segment to parent 0's segment.

.. image:: _static/images/heuristics/grand_parent_side_merge.svg

*Justification.*  Both sides fork from ``G``.  The side that continued ``G``
through parent 0 (``L1``) is the line; the other side is a short branch
merged back into it.

*Issues.*  None known.

Merge Pull Request (MPR)
^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit where both parents
end their segments, and one parent's segment forked off the other's.

**Does** join the segment to the parent that the other forked off.  With
Trust Parent 0 on, this is only done through parent 0.

.. image:: _static/images/heuristics/merge_pull_request.svg

*Justification.*  The usual pull request: a branch (``R1``, ``R2``) forks
off the main line and is merged back into it, so the merge continues the
main line.

*Issues.*  Despite the name, the rule does not look at the commit message;
it matches any merge of this shape.

Diamond Merge Left Parent (DMLP, unsafe)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose two parents
have no other children, and whose parents' segments both fork from the same
commit ``G``.

**Does** join the segment to the parent that the merge message names as the
main line, and to parent 0 when the message gives no hint.

.. image:: _static/images/heuristics/diamond_merge_left_parent.svg

*Justification.*  The two sides are symmetric, so the shape gives no
evidence.  The merge message decides; parent 0 is the tie breaker.

*Issues.*  Without a hint it is still a guess.

Side Branch Merge Child (SBMC, unsafe)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose two parents
end their segments and have no other children, where one parent's segment
forked off the middle of the other parent's segment.

**Does** join the segment to the parent whose segment the other forked from.
Joining through parent 1 is only done when the merge message names parent 1
as the main line, or, without a hint, when Trust Parent 0 is off.  It does
not join through parent 0 when the message names parent 1.

.. image:: _static/images/heuristics/side_branch_merge_child.svg

*Justification.*  A branch that forks from the middle of a line (``R1`` from
``L1``) is a side branch; the merge continues the line.  The shape alone
cannot tell whether the side branch was merged into the line or the line
into the side branch; only parent 0 and the merge message record that.

*Issues.*  With Trust Parent 0 on and no hint, it only joins through parent
0, which Trust Parent 0 has already done in the safe phase, so it does
nothing.

Swap Parents, Longer Chain (SPLC, unsafe)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment of at least three commits whose first commit ``F``
forks off segment ``P``, and whose second commit ``S`` is a merge with the
last commit of ``P`` as parent 1.

**Does** split ``F`` off into its own segment and continue ``P`` through
``S``, which makes ``P``'s last commit parent 0 of ``S`` in the drawing.
This is only done when ``S``'s merge message names ``P``'s side as the main
line, or, without a hint, when Trust Parent 0 is off.

.. image:: _static/images/heuristics/swap_parents_longer_chain.svg

*Justification.*  ``F`` is a single commit made on the side and merged into
the line; the longer chain is the real branch.  This corrects merges whose
parents are in the "wrong" order, such as foxtrot merges (``Merge branch
'master' into feature``).

*Issues.*  With Trust Parent 0 on, a foxtrot merge whose message gives no
hint is left as it is, because jgvt keeps trusting parent 0 unless the
message says otherwise.  Turning Trust Parent 0 off corrects more of them,
at the cost of trusting parent 0 less in every other case.

Diamond Swap Parents, Two Long Chains (DSPTLC, unsafe)
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment that starts with a merge commit whose two parents
end their segments and whose parents' segments both fork from the same
commit ``G``, where parent 0 has another child and parent 1 does not.

**Does** join the segment to parent 1's segment, which makes parent 1 the
parent 0 of the merge in the drawing.  This is only done when the merge
message names parent 1 as the main line, or, without a hint, when Trust
Parent 0 is off.

.. image:: _static/images/heuristics/diamond_swap_parents_two_long_chain.svg

*Justification.*  Parent 0's branch continues elsewhere (``O``), so the merge
is more likely the continuation of parent 1's branch.

*Issues.*  With Trust Parent 0 on and no hint, it does nothing.  Without the
message check, it used to swap pull request merges, whose base branch is
parent 0.

Trust Parent 0 (TP0)
^^^^^^^^^^^^^^^^^^^^

**Looks for** a segment whose last commit has exactly one child that starts
a segment and has this commit as parent 0.

**Does** join the segment to that child.

.. image:: _static/images/heuristics/trust_parent_0.svg

*Justification.*  Git makes the checked-out branch parent 0 of a merge, so
the child that has this commit as parent 0 is usually the same branch.

*Issues.*  Parent 0 can be wrong (see the foxtrot and pull request cases), so
this rule is deliberately the last safe rule.  Rules with direct structural
evidence decide first, and this rule only joins what they leave open.

General Issues
--------------

Besides the issues of each rule:

* **Foxtrot merges.**  There is no guaranteed way to detect every foxtrot
  merge from the graph and the merge message.  It is up to the user to
  correct a foxtrot merge when they see one; see `Correcting a Wrong
  Guess`_.  In most cases a foxtrot merge does not matter much.
* **Local and greedy.**  Each rule looks at a small pattern and joins at
  once; a join is never undone.  When two rules would decide differently,
  the one that runs first wins, not the one with more evidence.
* **Branch names are used only for the main line.**  jgvt uses them to pick
  the main branch, to choose the start node, and to read merge hints (see
  `Merge Message Hints`_).  They do not yet build or join segments, which
  could reduce foxtrot errors.
* **Commit times.**  Merges and leaves are processed in commit time order,
  which rebases and wrong clocks can change.

Correcting a Wrong Guess
------------------------

Right click a commit in the graph and use **Join branch** to choose which
parent the commit's branch continues from.  jgvt applies such choices in
phase 1, before any of its rules.

**Graph > Show edit list** lists the choices, deletes them, and saves them to
a ``.jgvt`` file, either in the ``.git/jgvt`` directory (private to your
checkout) or at the root of the repository (to share it with everyone who
uses the repository).  A saved list is applied each time the repository is
loaded.
