@echo off
chcp 65001 > NUL
setlocal enabledelayedexpansion

echo ===================================================
echo   Archery Score App - Release APK Build (with Git Tag)
echo ===================================================
echo.

cd /d "%~dp0"

echo [0/3] Fetching Git Version Tag...
for /f "tokens=*" %%i in ('git describe --tags --always') do set "GIT_TAG=%%i"
if "%GIT_TAG%"=="" set "GIT_TAG=v0.1.9"
echo Detected Version: %GIT_TAG%
echo.

echo [1/3] Cleaning previous build cache...
call gradlew.bat clean
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Gradle clean failed.
    pause
    exit /b %ERRORLEVEL%
)

echo.
echo [2/3] Building Release APK (R8 Code Shrinking Enabled)...
call gradlew.bat :app:assembleRelease --stacktrace
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Release APK build failed. Please check build logs above.
    pause
    exit /b %ERRORLEVEL%
)

set "APK_SRC=app\build\outputs\apk\release\app-release.apk"
set "OUT_DIR=release_output"

if not exist "%APK_SRC%" (
    echo.
    echo [ERROR] Generated Release APK not found at %APK_SRC%
    pause
    exit /b 1
)

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd"') do set "TODAY=%%i"
set "YYYY=%TODAY:~0,4%"
set "MM=%TODAY:~4,2%"
set "DD=%TODAY:~6,2%"
set "APK_DST=%OUT_DIR%\Score_release_%GIT_TAG%_%YYYY%%MM%%DD%.apk"

copy /Y "%APK_SRC%" "%APK_DST%" > NUL

echo.
echo ===================================================
echo   SUCCESS! Release APK created successfully.
echo ===================================================
echo Output File: %APK_DST%
echo.
echo Opening output directory...
explorer "%OUT_DIR%"

pause
