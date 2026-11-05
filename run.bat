@echo off
title XploitLauncher
echo ====================================================
echo Starting XploitLauncher...
echo ====================================================
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"

set "LL_LAUNCHER_JAR=%~dp0launcher\build\libs\launcher-1.169.4.jar"
set "LL_LIBRARIES_DIR=%~dp0bootstrap\build\launcherLibs"

cd /d "%~dp0"
"%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 -cp "@run_classpath.txt" net.xploitlauncher.bootstrap.BootstrapDebug --debug
pause
