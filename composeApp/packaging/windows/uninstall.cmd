@echo off
rem Leave the install folder first: Windows cannot delete a folder that is some program's current folder.
cd /d "%TEMP%"
rem The install folder, including this file, is deleted while the script runs, and cmd re-reads a batch file line by line.
rem So the powershell call, the pause and the exit are all on one line.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0uninstall.ps1" & pause & exit /b
