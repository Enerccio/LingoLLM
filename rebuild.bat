@echo off
setlocal

rem Usage: rebuild.bat [--force]
rem --force rebuilds and restarts even when there are no new commits.
set FORCE=0
if "%~1"=="--force" (
    set FORCE=1
) else if not "%~1"=="" (
    echo Usage: %~nx0 [--force]
    exit /b 1
)

rem Windows version of rebuild.sh: updates the checkout, builds the extensions and the image, restarts the container.
rem Run it from the repository root.

rem Fetch the latest commit info from the remote repository
git fetch origin || goto :fail_fetch

rem Compare current local commit with remote upstream commit
for /f %%i in ('git rev-parse HEAD') do set LOCAL=%%i
for /f %%i in ('git rev-parse @{u}') do set REMOTE=%%i

if "%LOCAL%"=="%REMOTE%" if "%FORCE%"=="0" (
    echo No updates found in Git repository. Containers remain running.
    exit /b 0
)

if "%FORCE%"=="1" (
    echo Forced rebuild. Updating services...
) else (
    echo New changes detected. Updating services...
)

rem Pull the new code
rem The pull may change this file, and cmd reads a batch file line by line while it runs: the pull and the restart of
rem a changed script are one block, which cmd reads whole before running it
for /f %%i in ('git rev-parse HEAD:rebuild.bat') do set OLD_SCRIPT=%%i
(
    git pull || goto :fail_pull
    for /f %%i in ('git rev-parse HEAD:rebuild.bat') do if not "%%i"=="%OLD_SCRIPT%" (
        echo rebuild.bat changed, restarting it
        "%~f0" --force
    )
)
rem the platform and the extensions are submodules, the image is built from them
git submodule update --init || goto :fail_pull

rem Build the extensions that come with LingoLLM in a container (the JARs end up in build\extensions)
docker compose -f docker-compose.extensions.yml build || goto :fail_extensions
docker compose -f docker-compose.extensions.yml run --rm extensions || goto :fail_extensions

rem Build the image of the application; the old container still runs
docker compose build || goto :fail_image

rem Stop the old container, replace the installed extensions (they are loaded when the application starts: the older
rem versions of the built ones are removed, the extensions installed by hand stay) and start the new one
docker compose down
if not exist data\extensions mkdir data\extensions
powershell -NoProfile -Command "$ErrorActionPreference = 'Stop'; Get-ChildItem build/extensions/*.jar | ForEach-Object { $stem = $_.BaseName -replace '-[0-9][^-]*$', ''; Remove-Item -Path (Join-Path 'data/extensions' ($stem + '-[0-9]*.jar')) -ErrorAction SilentlyContinue; Copy-Item $_.FullName 'data/extensions/' -Force }" || goto :fail_copy
docker compose up -d
exit /b %errorlevel%

:fail_extensions
echo Extension build failed
exit /b 1

:fail_image
echo Image build failed
exit /b 1

:fail_copy
echo Copying extensions failed
exit /b 1

:fail_fetch
echo Git fetch failed
exit /b 1

:fail_pull
echo Git pull failed
exit /b 1

