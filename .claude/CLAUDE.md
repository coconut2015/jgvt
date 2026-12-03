# jgvt project notes for Claude

Java Gui Version Tree: a Swing viewer for git history (JDK 8, Maven).

## Sensitive information

- Never put personal details or machine-specific information (local paths,
  user names, emails other than the published developer info in `pom.xml`,
  credentials) in tracked files.
- Keep such information in `SENSITIVE.md` at the repository root.  It is
  ignored by git and may not exist on every machine.  Read it for local
  environment details (tool locations, WSL path mapping).
- Personal Claude settings go in `.claude/settings.local.json` (git ignored),
  not in `.claude/settings.json`.

## Conventions

- **Copyright headers:** when a file is modified, update its copyright to
  include the current year.  An existing `Copyright (c) 2019 Heng Yuan`
  becomes `Copyright (c) 2019-<year> Heng Yuan`; a new file gets
  `Copyright (c) <year> Heng Yuan`.  This also applies to non-Java files with
  a copyright line (`pom.xml`, `make.cmd`, `make.sh`, workflows,
  `docs_src/license.rst`, `about.html`).  Files without a copyright line are
  left alone.
- **Line endings:** all text files use LF, except `make.cmd`, which keeps
  CRLF so that `cmd` parses it reliably.  A line-ending-only change is not a
  code change: do not update copyright years for it, and keep it in its own
  commit listed in `.git-blame-ignore-revs`.
- **Code style:** tabs for indentation, a space before the parenthesis in
  method declarations and calls (`foo (x)`), `m_` prefix for fields, braces on
  their own lines.
- **Third-party libraries:** any new dependency must have a license compatible
  with Apache 2.0.  When a bundled library (including transitive ones) is
  added, removed or upgraded, update `about.html`, `licenses.html` (copyright
  notices and license texts; the shade plugin drops the libraries' own
  LICENSE files) and `docs_src/license.rst`.

## Look and feel

- FlatLaf themes, chosen in Preferences ("Light" by default); see `gui.Theme`.
  Theme changes apply at runtime via `FlatLaf.updateUI ()`.
- jgvt's own drawing must not hard-code light colors: the graph uses
  `GVTPalette.current ()`, HTML panes use `jgvt.css` / `jgvt-dark.css`, other
  colors come from `Theme` or `UIManager`.  Components pick up a new theme in
  `updateUI ()`.  Exports (SVG) always use the light colors.
- Icons are drawn in code, not loaded from images: `gui.Icons` (toolbar and
  menus, FlatLaf `Actions.*` colors) and `gui.AppIcon` (window icon).

## Build and test

- `make.cmd` (Windows) / `./make.sh` (Linux): no argument shows help;
  `package` builds and runs the unit tests; `docs` builds the Sphinx docs into
  `docs_src/build/html`; `full` does both.
- `TestMain` is a GUI launcher disguised as a test and is excluded from test
  runs in `pom.xml`.  Do not run it in automated checks; it opens a window.
- `TestGitRepo` and `TestMain` expect sibling repositories next to this
  checkout (see `SENSITIVE.md`).

## Documentation

- Sources are in `docs_src` (Sphinx, `sphinx_rtd_theme`).  There is no `docs/`
  directory on `master`.
- `.github/workflows/docs.yml` builds the docs on pushes to `master` that touch
  `docs_src` and commits the HTML to the `gh-pages` branch.

## Loading

- Trees are built off the event dispatch thread: `Controller.startLoad` runs one
  load at a time on the "jgvt-load" thread (a request during a load is queued)
  and installs the result on the EDT.  Never build trees on the EDT.
- At startup `Main` starts the load before building the window, so both run in
  parallel.  The graph panel is covered by `LoadingLayerUI` (dimmed, input
  blocked) which polls `Controller.LoadProgress`; tree building reports phases
  through `relation.ProgressListener`.  Reloads show it after 300 ms only.

## Fetching

- Network access happens only in `GitRepo.fetchAll`, which fetches every
  remote with a timeout, and `GitRepo.cloneUrl` (File > Open URL), which
  clones into a temporary directory on a background thread.  Everything else
  (history, branches, tags) reads the local repository only.  Do not add
  fetches or clones to the load path.
- File > Open URL clones with all branches and tags but no working tree.  The
  temporary copy is deleted when the repository is closed.  Edit list and
  preference changes for such a repository are kept in that copy and are lost.
- `Controller.startFetch` runs the fetch on a background thread (one at a
  time) and rebuilds the tree only when a ref changed.  The "Fetch
  automatically" preference controls fetching at startup and on Refresh.

## Filtering

- Graph > Filter... (`gui.FilterDialog`) calls `Controller.setFilter`.  The
  `CommitFilter` is passed to `GitRepo.getCommitLogs (file, filter)`, so the
  tree is built from the selected commits only.
- The filter is kept for the session only: it is not saved, and `openRepo`
  clears it.  The title shows "(filtered)" while it is in effect.
- Semantics follow gitk: fields are ANDed, patterns in one field are ORed,
  message patterns are basic regular expressions, matching is case sensitive,
  and "matches no" inverts only the message.  This is the one deliberate
  difference: gitk leaves the selected commits unconnected, but jgvt links each
  selected commit to its nearest selected ancestors (`RelationTree.addNodes`,
  `findNearest`), so the filtered tree stays connected.

## Graph rendering

- The graph view (`org.yuanheng.jgvt.gui.graph`) is a custom Java2D renderer;
  mxGraph / JGraphX was removed for performance.  `GVTGraph` stores nodes and
  edges in flat arrays with a grid spatial index, and `GVTGraphCanvas` paints
  only the visible region.  Keep painting and hit testing independent of the
  total number of nodes.
- `BranchLayoutAlgorithm` puts each branch in one column (main branch in column
  0), assigns columns by sweeping branches by first row (lowest free column),
  and rows either ordered (default, every arrow points down) or compact
  (ClearCase style).  Branch / tag labels (`GVTLabel`) use gitk colors and are
  drawn below the nodes.

## Branch discovery

- `relation.BranchDiscoveryAlgorithm` builds the main branch and segments,
  then the rules in `relation.discovery` join segments (safe rules first,
  then safe + unsafe).  Each rule is documented, with a before / after
  diagram, in `docs_src/heuristics.rst`; keep that page in sync with the
  code.  The diagrams are generated by `docs_src/tools/heuristic_diagrams.py`.
- `relation.MergeHint` reads Git, GitHub and GitLab merge messages and
  records the main line parent (`RelationNode.getMainParent`).  The unsafe
  rules check it through `DiscoveryUtils.mayJoinLeft` / `mayJoinRight`.
- A join that does not fit the graph returns false (`RelationBranch.mergeParent`
  / `mergeChild`) and must never stop a load.
