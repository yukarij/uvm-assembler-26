@echo off
setlocal
cd /d "%~dp0"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist build mkdir build
(for %%f in (src\uvm\*.java) do @echo src/uvm/%%~nxf) > build\sources.txt
javac --release 17 -encoding UTF-8 -d build @build\sources.txt
if errorlevel 1 exit /b 1
java -cp build uvm.Main %*
exit /b %errorlevel%
