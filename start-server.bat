@echo off
setlocal
cd /d "%~dp0"
if errorlevel 1 goto failed
title Lyixi-Official
echo Project directory: "%CD%"

rem A pull can replace this batch file. Reopen it before reading the build steps.
if /i not "%~1"=="--build-local" (
    if not exist ".git" (
        echo [WARN] No Git checkout here. Building local files.
    ) else (
        set "GIT_TERMINAL_PROMPT=0"
        set "GCM_INTERACTIVE=Never"
        echo Updating from the current branch's upstream...
        call git pull --ff-only
        if errorlevel 1 (
            echo [WARN] Git pull failed. Continuing with local files. Check the Git error above.
        ) else (
            call "%~f0" --build-local
            exit /b
        )
    )
)
if exist ".git" call git log -1 --oneline 2>nul

echo Using the repository configuration. Optional environment variables can override it.
if not defined SPRING_PROFILES_ACTIVE set "SPRING_PROFILES_ACTIVE=prod"
if not defined SPRING_DATASOURCE_URL set "SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/lianpayhub?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai"

rem Use the website JDK when installed. Otherwise follow the default java on PATH.
set "JAVA_CMD=D:\DevKits\Java\bin\java.exe"
if not exist "%JAVA_CMD%" set "JAVA_CMD=java"

rem Keep Maven and the application on the same JDK, regardless of global JAVA_HOME.
set "JAVA_HOME="
set "JAVA_SPEC="
for /f "tokens=1,2,*" %%A in ('%JAVA_CMD% -XshowSettings:properties -version 2^>^&1') do (
    if "%%A"=="java.home" set "JAVA_HOME=%%C"
    if "%%A"=="java.specification.version" set "JAVA_SPEC=%%C"
)
if not "%JAVA_SPEC%"=="21" goto badjdk
if not defined JAVA_HOME goto badjdk
if not exist "%JAVA_HOME%\bin\javac.exe" goto badjdk
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo Using website JDK at "%JAVA_HOME%"

where mvn >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Maven was not found. Install Maven 3.6.3+ and add mvn to PATH.
    echo [ERROR] This repository's mvnw.cmd cannot be used because its wrapper files are missing.
    goto failed
)

echo.
echo Building the production server...
call mvn -B -Dmaven.test.skip=true clean package
if errorlevel 1 goto failed

if not exist "target\lianpayhub-server-0.1.0-SNAPSHOT.jar" (
    echo [ERROR] The server JAR was not created.
    goto failed
)

echo.
echo Starting the production server at http://localhost:8888/
echo Keep this window open while the server is running. Press Ctrl+C to stop it.
echo.
"%JAVA_CMD%" -jar "target\lianpayhub-server-0.1.0-SNAPSHOT.jar"
if errorlevel 1 goto failed
echo.
echo Server stopped.
pause
exit /b 0

:badjdk
echo [ERROR] Install JDK 21 in D:\DevKits\Java or provide JDK 21 as the default java on PATH.
goto failed

:failed
echo.
echo Startup failed. Check the messages above, then press any key to close.
pause >nul
exit /b 1
