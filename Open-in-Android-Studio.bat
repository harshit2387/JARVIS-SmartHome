@echo off
setlocal
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "STUDIO=C:\Program Files\Android\Android Studio\bin\studio64.exe"
set "PROJECT=%~dp0"
if not exist "%STUDIO%" (
  echo Android Studio was not found at:
  echo   %STUDIO%
  pause
  exit /b 1
)
start "" "%STUDIO%" "%PROJECT%"
exit /b 0
