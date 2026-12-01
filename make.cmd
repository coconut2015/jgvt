@echo off
rem
rem Copyright (c) 2026 Heng Yuan
rem
rem Licensed under the Apache License, Version 2.0 (the "License");
rem you may not use this file except in compliance with the License.
rem You may obtain a copy of the License at
rem
rem     http://www.apache.org/licenses/LICENSE-2.0
rem
rem Unless required by applicable law or agreed to in writing, software
rem distributed under the License is distributed on an "AS IS" BASIS,
rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
rem See the License for the specific language governing permissions and
rem limitations under the License.
rem
rem Build script for jgvt.
rem
rem Environment variables:
rem   MVN          Maven command (default: mvn)
rem   SPHINXBUILD  Sphinx build command (default: sphinx-build)
rem

setlocal
pushd "%~dp0"

if not defined MVN set MVN=mvn
if not defined SPHINXBUILD set SPHINXBUILD=sphinx-build

if "%~1" == "" (
	call :help
	goto :done
)

:loop
if "%~1" == "" goto :done
if /i "%~1" == "package" (
	call :package || goto :fail
) else if /i "%~1" == "docs" (
	call :docs || goto :fail
) else if /i "%~1" == "full" (
	call :package || goto :fail
	call :docs || goto :fail
) else if /i "%~1" == "help" (
	call :help
) else if /i "%~1" == "-h" (
	call :help
) else if /i "%~1" == "/?" (
	call :help
) else (
	>&2 echo Error: unknown command '%~1'.
	echo.
	call :help
	goto :fail
)
shift
goto :loop

:help
echo Usage: make.cmd ^<command^>
echo.
echo Commands:
echo   package   Build all modules and run the unit tests.
echo   docs      Build the documentation (docs_src\build\html).
echo   full      Build everything: package, then docs.
echo   help      Show this help.
exit /b 0

:package
where %MVN% >nul 2>&1
if errorlevel 1 (
	>&2 echo Error: '%MVN%' is not found.  Maven is required to build the package.
	exit /b 1
)
echo ==== Building package and running unit tests ====
call %MVN% clean package
if errorlevel 1 exit /b 1
exit /b 0

:docs
where %SPHINXBUILD% >nul 2>&1
if errorlevel 1 (
	>&2 echo Error: '%SPHINXBUILD%' is not found.  Sphinx is required to build the documentation ^(pip install sphinx sphinx_rtd_theme^).
	exit /b 1
)
echo ==== Building documentation ====
pushd docs_src
%SPHINXBUILD% -M clean . build
if errorlevel 1 (
	popd
	exit /b 1
)
%SPHINXBUILD% -M html . build
if errorlevel 1 (
	popd
	exit /b 1
)
popd
echo Documentation is built in docs_src\build\html
exit /b 0

:fail
popd
endlocal
exit /b 1

:done
popd
endlocal
exit /b 0
