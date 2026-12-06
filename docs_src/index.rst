Java Git Version Tree
=====================

**jgvt** is a `git <https://git-scm.com/>`__ version tree viewer with more
of a ClearCase version tree look-n-feel.  It is written in Java using Swing
to be very portable.

Why jgvt
--------

A text graph (``git log --graph``) becomes hard to follow once a history has
many branches and merges.  jgvt draws each branch in its own column, so you
can see where a branch started, where it was merged, and which commits belong
to it.  It helps when you want to:

* see everything before or after a commit, with "Show only ancestors" or
  "Show only descendants";
* find commits by message, author or date, using regular expressions;
* follow the history of one file, and see who last changed each line;
* understand why code was written the way it is: find where a function was
  first written, and the changes nearby that shaped it.  Blame shows which
  commit wrote each line, and the graph shows how those commits relate to the
  rest of the history.  A bug may have been there from the first commit, or
  been introduced later and only exposed by a new use.  Knowing when and why
  the code changed helps find the root cause, so the fix is made in the right
  place;
* discover how a team works: a stable commit that many features start from
  shows as a commit with many children, and the merges that bring the features
  back show as a burst of merge commits.  The same pattern repeats as each new
  stable commit becomes the base of the next round;
* share a picture of a history: export the graph as SVG, PNG or DOT.

A solo project usually has few side branches, since keeping several branches
up to date is more work than it is worth.  Its graph is then simple, and jgvt
still shows the main branch and any side branch clearly.

.. image:: _static/images/jgvt.png
