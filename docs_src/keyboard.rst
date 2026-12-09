Keyboard
========

The graph can be navigated with the keyboard once it has the focus.  The
focus is set by clicking on the graph.

* Up : select a parent of the selected commit
* Down : select a child of the selected commit
* Left : move the position one to the left
* Right : move the position one to the right
* Enter : center the selected commit in the graph

A commit can have several parents or children.  Left and Right move a position
among them, and Up or Down selects the parent or child at that position.
Position 0 is the leftmost, position 1 the next one to the right, and so on.
Up or Down uses the position and then starts again from 0.  A click or a new
selection also sets it back to 0, but Enter does not change it.

Only the commits shown in the graph are selected.  When a commit is selected
with the keyboard, the graph scrolls so that it is visible.
