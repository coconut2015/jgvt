# Java Git Version Tree [![Apache License, Version 2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](http://www.apache.org/licenses/LICENSE-2.0)

`jgvt` is a [git](https://git-scm.com/) version tree viewer with more
of a ClearCase version tree look-n-feel.  It is written in Java using Swing
to be very portable.

A text graph (`git log --graph`) becomes hard to follow once a history has many
branches and merges.  jgvt draws each branch in its own column, so you can see
where a branch started, where it was merged, and which commits belong to it.
This also shows how a team works, such as the stable commits that many
features start from and the merges that follow.  A solo project usually has few
side branches, since keeping several branches up to date is more work than it
is worth.

Blame and the graph together also help you understand why code was written the
way it is.  Find where a function was first written and the changes nearby, to
find the root cause of a bug and fix it in the right place.

See https://coconut2015.github.io/jgvt/ for documentation.

![jgvt](docs_src/_static/images/jgvt.png)

# Other Similar Tools

* [gitk](https://git-scm.com/docs/gitk)
* [GitVersionTree](https://github.com/crc8/GitVersionTree)
