@echo off
title XploitLauncher
echo ====================================================
echo Starting XploitLauncher...
echo ====================================================
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"

rem Launcher version: single source of truth is launcher\gradle.properties
set "LAUNCHER_VERSION="
for /f "usebackq tokens=2 delims==" %%A in (`findstr /b /c:"version=" "%~dp0launcher\gradle.properties" 2^>nul`) do set "LAUNCHER_VERSION=%%A"
if not defined LAUNCHER_VERSION (
    echo [ERROR] Could not read version= from launcher\gradle.properties
    pause
    exit /b 1
)

set "LL_LAUNCHER_JAR=%~dp0launcher\build\libs\launcher-%LAUNCHER_VERSION%.jar"
set "LL_LIBRARIES_DIR=%~dp0bootstrap\build\launcherLibs"

cd /d "%~dp0"
rem slf4j.internal.verbosity=ERROR hides SLF4J's own informational notices (the
rem bootstrap provider wraps slf4j-simple on purpose, so two are registered) but
rem still prints internal errors.
"%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 -Dslf4j.internal.verbosity=ERROR -cp "@run_classpath.txt" net.xploitlauncher.bootstrap.BootstrapDebug --debug
pause
