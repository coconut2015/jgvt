Keyboard
========

The graph can be navigated with the keyboard once it has the focus.  The
focus is set by clicking on the graph.

* Up : select a parent of the selected commit
* Down : select a child of the selected commit
* Left : move the position one to the left
* Right : move the position one to the right
* Enter : center the selected commit in the graph

A commit can have several parents or children.  They are counted from 0 from
the left, and the position chosen by Left and Right picks which one Up or Down
selects: position 0 is the leftmost, position 1 the next one to the right, and
so on.  The position is kept to the last parent or child.  Up or Down uses the
position once, and then it starts again from 0.  A click or a new selection
also starts it again, while Enter keeps it.

Only the commits shown in the graph are selected.  When a commit is selected
with the keyboard, the graph scrolls so that it is visible.
