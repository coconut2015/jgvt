# Copyright (c) 2026 Heng Yuan
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""
Generates the before / after diagrams of the branch discovery heuristics
used in heuristics.rst.  Run it from any directory:

    python docs_src/tools/heuristic_diagrams.py

Each diagram is a small commit graph.  Time runs downward (the oldest
commit is at the top), as in jgvt's ordered rows.  Each commit is colored
by the branch segment it belongs to.  A solid arrow is a parent 0 link, a
dashed red arrow a parent 1 (merged) link.  The commit the heuristic looks
at has a thick outline, and the link it joins is drawn thick and black in "After".
"""

import os

OUT_DIR = os.path.join (os.path.dirname (os.path.abspath (__file__)), "..", "_static", "images", "heuristics")

COL_W = 86
ROW_H = 50
PILL_W = 50
PILL_H = 22
MARGIN = 18
TITLE_H = 26
PANEL_GAP = 56

# one color per segment, gitk-like and readable on white
SEG_COLORS = {
	"a": "#9cc3ec",
	"b": "#a6dba0",
	"c": "#f7c77d",
	"d": "#d3b5e5",
	"e": "#f4a9a8",
	"f": "#cfd8dc",
}
TEXT = "#202020"
EDGE = "#555555"
MERGE = "#d0342c"
FOCUS = "#202020"
JOIN = "#1a1a1a"


class Graph:
	"""
	nodes: name -> (col, row)
	edges: list of (parent, child, index) where index is the parent index
	segments: name -> segment key
	"""

	def __init__ (self, nodes, edges, segments, focus = None, join = None):
		self.nodes = nodes
		self.edges = edges
		self.segments = segments
		self.focus = focus
		self.join = join or []


def panel_size (g):
	cols = max (c for c, r in g.nodes.values ()) + 1
	rows = max (r for c, r in g.nodes.values ()) + 1
	return cols * COL_W, rows * ROW_H


def center (pos, ox, oy):
	c, r = pos
	return ox + c * COL_W + COL_W / 2.0, oy + r * ROW_H + ROW_H / 2.0


def draw_panel (g, ox, oy, title):
	out = []
	w, h = panel_size (g)
	out.append ('<text x="%.1f" y="%.1f" font-size="14" font-weight="bold" text-anchor="middle" fill="%s">%s</text>'
				% (ox + w / 2.0, oy - 10, TEXT, title))
	oy += 4
	for parent, child, index in g.edges:
		px, py = center (g.nodes[parent], ox, oy)
		cx, cy = center (g.nodes[child], ox, oy)
		y1 = py + PILL_H / 2.0
		y2 = cy - PILL_H / 2.0 - 3
		joined = (parent, child) in g.join
		if index == 0:
			color = EDGE
			dash = ""
		else:
			color = MERGE
			dash = ' stroke-dasharray="5,3"'
		width = 1.4
		if joined:
			color = JOIN
			width = 3.6
		marker = "arrow-merge" if index > 0 and not joined else "arrow"
		if abs (px - cx) < 1:
			d = "M %.1f %.1f L %.1f %.1f" % (px, y1, cx, y2)
		else:
			my = (y1 + y2) / 2.0
			d = "M %.1f %.1f C %.1f %.1f %.1f %.1f %.1f %.1f" % (px, y1, px, my, cx, my, cx, y2)
		out.append ('<path d="%s" fill="none" stroke="%s" stroke-width="%.1f"%s marker-end="url(#%s)"/>'
					% (d, color, width, dash, marker))
	for name, pos in g.nodes.items ():
		x, y = center (pos, ox, oy)
		fill = SEG_COLORS[g.segments[name]]
		stroke = FOCUS if name == g.focus else "#6b7c8c"
		sw = 2.6 if name == g.focus else 1
		out.append ('<rect x="%.1f" y="%.1f" width="%d" height="%d" rx="%.1f" fill="%s" stroke="%s" stroke-width="%.1f"/>'
					% (x - PILL_W / 2.0, y - PILL_H / 2.0, PILL_W, PILL_H, PILL_H / 2.0, fill, stroke, sw))
		out.append ('<text x="%.1f" y="%.1f" font-size="12" text-anchor="middle" fill="%s">%s</text>'
					% (x, y + 4, TEXT, name))
	return out


def svg (panels):
	sizes = [panel_size (g) for g, t in panels]
	width = sum (w for w, h in sizes) + PANEL_GAP * (len (panels) - 1) + 2 * MARGIN
	height = max (h for w, h in sizes) + TITLE_H + 2 * MARGIN
	out = ['<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d" font-family="Helvetica, Arial, sans-serif">'
		   % (width, height, width, height),
		   '<defs>',
		   '<marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" markerUnits="userSpaceOnUse" orient="auto"><path d="M0,0 L10,5 L0,10 z" fill="%s"/></marker>' % EDGE,
		   '<marker id="arrow-merge" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" markerUnits="userSpaceOnUse" orient="auto"><path d="M0,0 L10,5 L0,10 z" fill="%s"/></marker>' % MERGE,
		   '</defs>',
		   '<rect width="100%%" height="100%%" fill="#ffffff"/>']
	x = MARGIN
	for i, (g, title) in enumerate (panels):
		w, h = sizes[i]
		out.extend (draw_panel (g, x, MARGIN + TITLE_H, title))
		if i < len (panels) - 1:
			ax = x + w + PANEL_GAP / 2.0
			ay = MARGIN + TITLE_H + max (s[1] for s in sizes) / 2.0
			out.append ('<path d="M %.1f %.1f L %.1f %.1f" stroke="#888" stroke-width="2.5" marker-end="url(#arrow)"/>'
						% (ax - 16, ay, ax + 12, ay))
		x += w + PANEL_GAP
	out.append ('</svg>')
	return "\n".join (out) + "\n"


def before_after (nodes, edges, before, after, focus, join, after_nodes = None, after_edges = None):
	return [(Graph (nodes, edges, before, focus), "Before"),
			(Graph (after_nodes or nodes, after_edges or edges, after, focus, join), "After")]


def seg (spec):
	"""'a:A,B b:C' -> {A: a, B: a, C: b}"""
	result = {}
	for part in spec.split ():
		key, names = part.split (":")
		for n in names.split (","):
			result[n] = key
	return result


DIAGRAMS = {}

# ---------------------------------------------------------------------------
# Phase 1
# ---------------------------------------------------------------------------

DIAGRAMS["initial"] = [(Graph (
	{"M1": (0, 0), "M2": (0, 1), "M3": (0, 2), "M4": (0, 3), "M5": (0, 4),
	 "S1": (1, 2), "S2": (1, 3), "T1": (2, 3)},
	[("M1", "M2", 0), ("M2", "M3", 0), ("M3", "M4", 0), ("M4", "M5", 0),
	 ("M2", "S1", 0), ("S1", "S2", 0), ("S2", "M5", 1), ("M3", "T1", 0)],
	seg ("a:M1,M2,M3,M4,M5 b:S1,S2 c:T1")), "Segments after phase 1")]

DIAGRAMS["foxtrot"] = [(Graph (
	{"A": (0, 0), "B": (1, 1), "F1": (0, 1), "F2": (0, 2), "X": (0, 3)},
	[("A", "B", 0), ("A", "F1", 0), ("F1", "F2", 0), ("F2", "X", 0), ("B", "X", 1)],
	seg ("a:A,F1,F2,X b:B"), "X"), "master after a foxtrot merge")]

# ---------------------------------------------------------------------------
# Phase 2, safe rules
# ---------------------------------------------------------------------------

DIAGRAMS["single_child"] = before_after (
	{"A": (0, 0), "B": (0, 1), "C": (0, 2), "D": (0, 3)},
	[("A", "B", 0), ("B", "C", 0), ("C", "D", 0)],
	seg ("a:A,B b:C,D"), seg ("a:A,B,C,D"), "C", [("B", "C")])

DIAGRAMS["side_merge_single_child"] = before_after (
	{"Y1": (0, 0), "Y2": (0, 1), "Y3": (0, 2), "X1": (1, 0), "X2": (1, 1), "M": (1, 2), "N": (1, 3)},
	[("Y1", "Y2", 0), ("Y2", "Y3", 0), ("X1", "X2", 0), ("X2", "M", 0), ("Y2", "M", 1), ("M", "N", 0)],
	seg ("a:Y1,Y2,Y3 b:X1,X2 c:M,N"), seg ("a:Y1,Y2,Y3 b:X1,X2,M,N"), "M", [("X2", "M")])

DIAGRAMS["parent_side_branch_parent"] = before_after (
	{"Y1": (0, 0), "Y2": (0, 1), "Y3": (0, 2), "X1": (1, 0), "X2": (1, 1), "M": (1, 2), "N": (1, 3),
	 "Q1": (2, 1), "W": (2, 2)},
	[("Y1", "Y2", 0), ("Y2", "Y3", 0), ("X1", "X2", 0), ("X2", "M", 0), ("Y2", "M", 1), ("M", "N", 0),
	 ("Q1", "W", 0), ("X2", "W", 1)],
	seg ("a:Y1,Y2,Y3 b:X1,X2 c:M,N d:Q1,W"), seg ("a:Y1,Y2,Y3 b:X1,X2,M,N d:Q1,W"), "M", [("X2", "M")])

DIAGRAMS["two_children"] = before_after (
	{"A": (0, 0), "F": (0, 1), "C1": (0, 2), "C2": (0, 3), "C3": (0, 4), "S1": (1, 2), "S2": (1, 3)},
	[("A", "F", 0), ("F", "C1", 0), ("C1", "C2", 0), ("C2", "C3", 0), ("F", "S1", 0), ("S1", "S2", 0), ("S2", "C3", 1)],
	seg ("a:A,F b:C1,C2,C3 c:S1,S2"), seg ("a:A,F,C1,C2,C3 c:S1,S2"), "F", [("F", "C1")])

DIAGRAMS["multiple_children"] = before_after (
	{"A": (0, 0), "F": (0, 1), "C1": (0, 2), "C2": (0, 3), "C3": (0, 4),
	 "S1": (1, 2), "T1": (2, 2), "T2": (2, 3)},
	[("A", "F", 0), ("F", "C1", 0), ("C1", "C2", 0), ("C2", "C3", 0),
	 ("F", "S1", 0), ("S1", "C2", 1), ("F", "T1", 0), ("T1", "T2", 0), ("T2", "C3", 1)],
	seg ("a:A,F b:C1,C2,C3 c:S1 d:T1,T2"), seg ("a:A,F,C1,C2,C3 c:S1 d:T1,T2"), "F", [("F", "C1")])

DIAGRAMS["repeat_merge"] = before_after (
	{"M0": (0, 1), "M1": (0, 2), "M2": (0, 3), "M3": (0, 4),
	 "X1": (1, 0), "X2": (1, 1), "L1": (1, 2), "L2": (1, 3)},
	[("M0", "M1", 0), ("M1", "M2", 0), ("M2", "M3", 0), ("X1", "X2", 0),
	 ("X2", "M1", 1), ("X2", "L1", 0), ("L1", "L2", 0), ("L2", "M3", 1)],
	seg ("a:M0,M1,M2,M3 b:X1,X2 c:L1,L2"), seg ("a:M0,M1,M2,M3 b:X1,X2,L1,L2"), "X2", [("X2", "L1")])

DIAGRAMS["merge_parent"] = before_after (
	{"R0": (0, 0), "R1": (0, 1), "R2": (0, 2), "R3": (0, 3), "R4": (0, 4),
	 "L1": (1, 1), "L2": (1, 2), "B": (1, 3)},
	[("R0", "R1", 0), ("R1", "R2", 0), ("R2", "R3", 0), ("R3", "R4", 0),
	 ("R0", "L1", 0), ("L1", "L2", 0), ("L2", "B", 0), ("R2", "B", 1), ("B", "R4", 1)],
	seg ("a:R0,R1,R2,R3,R4 b:L1,L2 c:B"), seg ("a:R0,R1,R2,R3,R4 b:L1,L2,B"), "B", [("L2", "B")])

DIAGRAMS["merge_pull_request"] = before_after (
	{"L0": (0, 0), "L1": (0, 1), "L2": (0, 2), "M": (0, 3), "N": (0, 4), "R1": (1, 1), "R2": (1, 2)},
	[("L0", "L1", 0), ("L1", "L2", 0), ("L2", "M", 0), ("M", "N", 0), ("L0", "R1", 0), ("R1", "R2", 0), ("R2", "M", 1)],
	seg ("a:L0,L1,L2 b:R1,R2 c:M,N"), seg ("a:L0,L1,L2,M,N b:R1,R2"), "M", [("L2", "M")])

DIAGRAMS["merge_out_merge_in"] = before_after (
	{"L1": (0, 0), "L2": (0, 1), "M": (0, 3), "N": (0, 4), "R1": (1, 0), "R2": (1, 2), "R3": (1, 3)},
	[("L1", "L2", 0), ("L2", "M", 0), ("M", "N", 0), ("R1", "R2", 0), ("L2", "R2", 1), ("R2", "R3", 0), ("R2", "M", 1)],
	seg ("a:L1,L2 b:R1,R2,R3 c:M,N"), seg ("a:L1,L2,M,N b:R1,R2,R3"), "M", [("L2", "M")])

DIAGRAMS["grand_parent_side_merge"] = before_after (
	{"G": (0, 0), "L1": (0, 1), "L2": (0, 2), "M": (0, 3), "N": (0, 4), "R1": (1, 1), "R2": (1, 2), "X": (2, 0)},
	[("G", "L1", 0), ("X", "L1", 1), ("L1", "L2", 0), ("L2", "M", 0), ("M", "N", 0),
	 ("G", "R1", 0), ("R1", "R2", 0), ("R2", "M", 1)],
	seg ("e:G b:L1,L2 c:R1,R2 d:M,N f:X"), seg ("e:G b:L1,L2,M,N c:R1,R2 f:X"), "M", [("L2", "M")])

DIAGRAMS["two_children_one_merge_parent"] = before_after (
	{"X1": (0, 0), "X2": (0, 1), "C": (0, 2), "D": (0, 3), "Q1": (1, 1), "Y": (1, 2), "Q3": (1, 3)},
	[("X1", "X2", 0), ("X2", "C", 0), ("C", "D", 0), ("Q1", "Y", 0), ("X2", "Y", 1), ("Y", "Q3", 0)],
	seg ("a:X1,X2 b:C,D c:Q1,Y,Q3"), seg ("a:X1,X2,C,D c:Q1,Y,Q3"), "X2", [("X2", "C")])

DIAGRAMS["parallel_parents"] = before_after (
	{"P0": (0, 0), "P": (0, 1), "C1": (0, 2), "C1b": (0, 3), "X1": (1, 0), "X2": (1, 1), "C2": (1, 2), "C2b": (1, 3)},
	[("P0", "P", 0), ("P", "C1", 0), ("X2", "C1", 1), ("C1", "C1b", 0), ("X1", "X2", 0), ("X2", "C2", 0), ("C2", "C2b", 0)],
	seg ("a:P0,P b:X1,X2 c:C1,C1b d:C2,C2b"), seg ("a:P0,P c:C1,C1b b:X1,X2,C2,C2b"), "X2", [("X2", "C2")])

DIAGRAMS["trust_parent_0"] = before_after (
	{"X1": (0, 0), "X2": (0, 1), "C": (0, 2), "C2": (0, 3), "Y": (1, 1), "D": (1, 2)},
	[("X1", "X2", 0), ("X2", "C", 0), ("C", "C2", 0), ("Y", "D", 0), ("X2", "D", 1)],
	seg ("a:X1,X2 b:C,C2 c:Y d:D"), seg ("a:X1,X2,C,C2 c:Y d:D"), "X2", [("X2", "C")])

# ---------------------------------------------------------------------------
# Phase 2, unsafe rules
# ---------------------------------------------------------------------------

DIAGRAMS["diamond_merge_left_parent"] = before_after (
	{"G": (1, 0), "L1": (0, 1), "L2": (0, 2), "R1": (2, 1), "R2": (2, 2), "M": (1, 3), "N": (1, 4)},
	[("G", "L1", 0), ("L1", "L2", 0), ("G", "R1", 0), ("R1", "R2", 0), ("L2", "M", 0), ("R2", "M", 1), ("M", "N", 0)],
	seg ("e:G b:L1,L2 c:R1,R2 d:M,N"), seg ("e:G b:L1,L2,M,N c:R1,R2"), "M", [("L2", "M")])

DIAGRAMS["side_branch_merge_child"] = before_after (
	{"L0": (0, 0), "L1": (0, 1), "L2": (0, 2), "L3": (0, 3), "M": (0, 4), "N": (0, 5), "R1": (1, 2), "R2": (1, 3)},
	[("L0", "L1", 0), ("L1", "L2", 0), ("L2", "L3", 0), ("L3", "M", 0), ("M", "N", 0),
	 ("L1", "R1", 0), ("R1", "R2", 0), ("R2", "M", 1)],
	seg ("a:L0,L1,L2,L3 b:R1,R2 c:M,N"), seg ("a:L0,L1,L2,L3,M,N b:R1,R2"), "M", [("L3", "M")])

DIAGRAMS["swap_parents_longer_chain"] = before_after (
	{"P0": (0, 0), "P1": (0, 1), "P2": (0, 2), "F": (1, 2), "S": (1, 3), "S2": (1, 4)},
	[("P0", "P1", 0), ("P1", "P2", 0), ("P1", "F", 0), ("F", "S", 0), ("P2", "S", 1), ("S", "S2", 0)],
	seg ("a:P0,P1,P2 b:F,S,S2"), seg ("a:P0,P1,P2,S,S2 b:F"), "F", [("P2", "S")],
	after_nodes = {"P0": (0, 0), "P1": (0, 1), "P2": (0, 2), "F": (1, 2), "S": (0, 3), "S2": (0, 4)},
	after_edges = [("P0", "P1", 0), ("P1", "P2", 0), ("P1", "F", 0), ("P2", "S", 0), ("F", "S", 1), ("S", "S2", 0)])

DIAGRAMS["diamond_swap_parents_two_long_chain"] = before_after (
	{"G": (1, 0), "L1": (0, 1), "L2": (0, 2), "O": (0, 3), "R1": (2, 1), "R2": (2, 2), "M": (1, 3), "N": (1, 4)},
	[("G", "L1", 0), ("L1", "L2", 0), ("L2", "O", 0), ("G", "R1", 0), ("R1", "R2", 0),
	 ("L2", "M", 0), ("R2", "M", 1), ("M", "N", 0)],
	seg ("e:G b:L1,L2 f:O c:R1,R2 d:M,N"), seg ("e:G b:L1,L2 f:O c:R1,R2,M,N"), "M", [("R2", "M")],
	after_edges = [("G", "L1", 0), ("L1", "L2", 0), ("L2", "O", 0), ("G", "R1", 0), ("R1", "R2", 0),
				   ("R2", "M", 0), ("L2", "M", 1), ("M", "N", 0)])


def main ():
	if not os.path.isdir (OUT_DIR):
		os.makedirs (OUT_DIR)
	for name, panels in DIAGRAMS.items ():
		with open (os.path.join (OUT_DIR, name + ".svg"), "w", newline = "\n") as f:
			f.write (svg (panels))
	print ("Wrote %d diagrams to %s" % (len (DIAGRAMS), os.path.normpath (OUT_DIR)))


if __name__ == "__main__":
	main ()
