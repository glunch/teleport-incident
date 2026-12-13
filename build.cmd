@echo off
setlocal
pushd "%~dp0"
for /d %%D in ("%~dp0..\tools\jdk-25*") do set "JAVA_HOME=%%~fD"
if "%~1"=="" (
    call gradlew.bat build
) else (
    call gradlew.bat %*
)
set "RESULT=%ERRORLEVEL%"
popd
exit /b %RESULT%
