@echo off
rem Minimal Maven launcher for Windows. To use the official wrapper instead, run: mvn wrapper:wrapper
setlocal
set "BASE=%~dp0"
set "NAME=apache-maven-3.9.9"
set "DEST=%USERPROFILE%\.m2\repomind-wrapper"
if not exist "%DEST%\%NAME%\bin\mvn.cmd" (
  powershell -NoProfile -Command "$ErrorActionPreference='Stop'; New-Item -ItemType Directory -Force '%DEST%' | Out-Null; Invoke-WebRequest 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip' -OutFile '%DEST%\%NAME%.zip'; Expand-Archive -Force '%DEST%\%NAME%.zip' '%DEST%'" || exit /b 1
)
"%DEST%\%NAME%\bin\mvn.cmd" -f "%BASE%pom.xml" %*
