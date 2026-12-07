@echo off
setlocal
cd /d "%~dp0"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist build mkdir build
(for %%f in (src\uvm\*.java tests\uvm\*.java) do @echo %%f) > build\tests.txt
javac --release 17 -encoding UTF-8 -d build @build\tests.txt
if errorlevel 1 exit /b 1
java -cp build uvm.AssemblerTests
exit /b %errorlevel%
