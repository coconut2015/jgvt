Search Commits
==============

Graph > Search (or the Search button on the toolbar) opens the Search dialog on
its Commits tab, which lists the commits of the tree and filters the table.
The graph is not changed, so it always shows the whole history.

The dialog has these fields:

* Filter: the text to look for.  It is a basic regular expression, as in gitk.
  ``\|`` means "or", and ``\<`` and ``\>`` match word boundaries.  Parentheses,
  braces, ``|``, ``+`` and ``?`` are plain characters.
* Fields: the text is matched against the checked fields.  The author and the
  committer are matched as ``Name <email>``.  The commit is matched by its
  hash, so an abbreviated hash finds the commit.  By default all four are
  checked.
  A commit matches if the text matches any checked field.
* Match case: off by default, so ``alice`` matches ``Alice``.  Turn it on to
  match case exactly.
* Matches none of the fields: shows the commits that the text does not match
  in any checked field.
* Since and Until: the commit date range.  Dates are written as
  ``yyyy-MM-dd`` or ``yyyy-MM-dd HH:mm[:ss]``.

An empty Filter box or date does not filter anything.  The dates are combined with the text: a row must
be in the date range and match the text.  If the text or a date cannot be
understood, the dialog says so and the table keeps its previous rows.

Double click a row to select that commit in the graph.

Clear the fields to show all the commits again.

Search Branches and Tags
------------------------

The Branches and Tags tabs of the Search dialog use the same fields, with
these differences:

* Name: the name of the branch or tag.  It is checked by default, and the
  other fields are matched against the commit the branch or tag points to.
* A branch or tag whose commit is not in the tree is matched by its name only.
  The date range does not match such a row.
* Double click a row to select its commit in the graph.

As for commits, the text only filters the rows of the table.  The graph is not
changed.
