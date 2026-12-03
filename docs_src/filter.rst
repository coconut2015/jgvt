Filter Commits
==============

Graph > Filter... selects the commits that are shown.  The tree is built
only from the commits that match, so a filter can make a large history
much easier to read.

The filter follows gitk's view options.  The fields are:

* Author: matched against the author name and e-mail, shown as
  ``Name <email>``.
* Committer: matched against the committer name and e-mail.
* Commit message: matched against the whole message.  With
  "Matches no commit message" checked, the commits whose message does not
  match are selected.
* Since and Until: the commit date range.  Dates are written as
  ``yyyy-MM-dd`` or ``yyyy-MM-dd HH:mm[:ss]``.

Empty fields do not filter.

How the fields combine
----------------------

* Different fields are combined with AND.  A commit must match every
  field that is filled in.
* Within one field, the patterns are combined with OR.  For example,
  ``Alice\|Bob`` in Author selects the commits by Alice or by Bob.
* The message pattern is a basic regular expression, as in gitk.  The
  characters ``( ) { } | + ?`` are literal, and ``\( \) \{ \} \| \+ \?``
  are special.  ``\<`` and ``\>`` match word boundaries.
* Matching is case sensitive.  ``bug`` does not match ``Bug``.
* "Matches no commit message" inverts only the message match.  It has no
  effect on the other fields.

Commits that are not selected are left out of the tree.  A selected commit
is connected to the nearest selected ancestors, so the selected commits stay
in one graph.  Gitk leaves them unconnected instead.

Filters are not saved
---------------------

A filter applies only to the current session.  The filtered tree and its
branch information are built from the filter and are not saved.  The title
bar shows ``(filtered)`` while a filter is in effect.  Opening a repository
clears the filter.  Clear the filter with the Clear button in the dialog.

Limitations
-----------

* Relative dates such as ``2 weeks ago`` are not supported.  Use an
  absolute date.
* A date without a time uses the current time of day, as git does.  To
  select a whole day, give the time explicitly, for example
  ``2021-06-01 00:00`` to ``2021-06-01 23:59:59``.
* Dates are read in the local time zone.
* The filter does not limit the commits to a file or a directory, and it
  does not simplify the history the way gitk does for paths.
