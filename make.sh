#!/usr/bin/env bash
#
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
#
# Build script for jgvt.
#
# Environment variables:
#   MVN          Maven command (default: mvn)
#   SPHINXBUILD  Sphinx build command (default: sphinx-build)
#

set -e

cd "$(dirname "$0")"

MVN="${MVN:-mvn}"
SPHINXBUILD="${SPHINXBUILD:-sphinx-build}"

show_help ()
{
	cat <<EOF
Usage: ./make.sh <command>

Commands:
  package   Build all modules and run the unit tests.
  docs      Build the documentation (docs_src/build/html).
  full      Build everything: package, then docs.
  help      Show this help.
EOF
}

require ()
{
	if ! command -v "$1" > /dev/null 2>&1; then
		echo "Error: '$1' is not found.  $2" >&2
		exit 1
	fi
}

do_package ()
{
	require "$MVN" "Maven is required to build the package."
	echo "==== Building package and running unit tests ===="
	"$MVN" clean package
}

do_docs ()
{
	require "$SPHINXBUILD" "Sphinx is required to build the documentation (pip install sphinx sphinx_rtd_theme)."
	echo "==== Building documentation ===="
	(
		cd docs_src
		"$SPHINXBUILD" -M clean . build
		"$SPHINXBUILD" -M html . build
	)
	echo "Documentation is built in docs_src/build/html"
}

if [ $# -eq 0 ]; then
	show_help
	exit 0
fi

for cmd in "$@"; do
	case "$cmd" in
		package)
			do_package
			;;
		docs)
			do_docs
			;;
		full)
			do_package
			do_docs
			;;
		help|-h|--help)
			show_help
			;;
		*)
			echo "Error: unknown command '$cmd'." >&2
			echo >&2
			show_help >&2
			exit 1
			;;
	esac
done
