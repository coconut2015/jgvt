Export Graph
============

The repo graph can be exported in two formats.

* `Graphviz DOT Format <https://www.graphviz.org/doc/info/lang.html>`__
* `Scalable Vector Graphics (SVG) <https://www.w3.org/Graphics/SVG/>`__

Export Visible Graph
--------------------

File > Export Visible Graph exports only the part of the graph that is on
screen, at the current zoom, as SVG, DOT or PNG.  Scroll or zoom first to choose
the part.  The DOT file has the commits on screen and the edges between them,
with the DOT options set in the Export dialog.  The PNG is the screen image, so
it uses the colors of the current theme; the SVG uses the light colors, as the
whole-graph export does.

Graph export limit
------------------

The SVG and DOT exports refuse a graph with more commits than the "Graph
export limit" in Preferences (5,000 by default).  For an SVG or DOT Export
Visible Graph, the limit counts the commits on screen, so zooming out to see
more commits can reach it.  The limit is a reminder rather than a hard technical
barrier: a very large graph produces a large file that can be slow to open,
render or edit in other tools, and the picture may be too dense to read.  To
export a graph over the limit, raise the limit in Preferences.  The PNG export
has no limit, since the image is the size of the view.
