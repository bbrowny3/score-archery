@echo off
chcp 65001 > NUL
setlocal enabledelayedexpansion

echo ===================================================
echo   Archery Score App - Google Play Release AAB Build
echo ===================================================
echo.

cd /d "%~dp0"

echo [1/3] Cleaning previous build cache...
call gradlew.bat clean
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Gradle clean failed. Please check build logs.
    pause
    exit /b %ERRORLEVEL%
)

echo.
echo [2/3] Building Android App Bundle (AAB) for Google Play Store...
call gradlew.bat :app:bundleRelease --stacktrace
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] AAB build failed. Please check build logs above.
    pause
    exit /b %ERRORLEVEL%
)

set "AAB_SRC=app\build\outputs\bundle\release\app-release.aab"
set "OUT_DIR=release_output"

if not exist "%AAB_SRC%" (
    echo.
    echo [ERROR] Generated AAB file not found at %AAB_SRC%
    pause
    exit /b 1
)

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd"') do set "TODAY=%%i"
set "YYYY=%TODAY:~0,4%"
set "MM=%TODAY:~4,2%"
set "DD=%TODAY:~6,2%"
set "AAB_DST=%OUT_DIR%\Score_release_%YYYY%%MM%%DD%.aab"

copy /Y "%AAB_SRC%" "%AAB_DST%" > NUL

echo.
echo ===================================================
echo   SUCCESS! Release AAB created successfully.
echo ===================================================
echo Output File: %AAB_DST%
echo.
echo Opening output directory...
explorer "%OUT_DIR%"

pause
