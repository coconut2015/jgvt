Build
=====

**jgvt** requries JDK8+ and `Maven <https://maven.apache.org/>`__ to build.
Building the documentation additionally requires `Sphinx <https://www.sphinx-doc.org/>`__
with the ``sphinx_rtd_theme`` theme.

Use ``make.cmd`` on Windows or ``make.sh`` on Linux.  Running it without any
parameters shows the help.

.. code-block:: shell

	make.sh package    # build the package and run the unit tests
	make.sh docs       # build the documentation (docs_src/build/html)
	make.sh full       # package, then docs
	make.sh help       # show the help

Alternatively, the package can be built with Maven directly.

.. code-block:: shell

	mvn clean package

The documentation is published automatically.  Whenever ``master`` is updated,
the ``Documentation`` GitHub workflow builds ``docs_src`` and commits the
generated HTML to the ``gh-pages`` branch, which GitHub Pages serves.
