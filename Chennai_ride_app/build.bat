@echo off
rem Compiles with javac --release 17, runs the simulated day and the self-check, and saves both outputs in output.txt.
setlocal
cd /d "%~dp0"
chcp 65001 >nul
if exist out rmdir /s /q out
rem -sourcepath pulls in every class the two entry points use; relative paths keep folders with spaces working
javac --release 17 -encoding UTF-8 -d out -sourcepath src src\com\ridehailing\app\ChennaiRideApp.java src\com\ridehailing\check\SelfCheck.java
if errorlevel 1 exit /b 1
java -Dstdout.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp > output.txt
echo.>> output.txt
java -Dstdout.encoding=UTF-8 -cp out com.ridehailing.check.SelfCheck >> output.txt
set STATUS=%ERRORLEVEL%
type output.txt
exit /b %STATUS%
