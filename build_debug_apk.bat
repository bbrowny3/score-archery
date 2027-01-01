@echo off
chcp 65001 > NUL
setlocal enabledelayedexpansion

echo ===================================================
echo   Archery Score App - Debug APK Build
echo ===================================================
echo.

cd /d "%~dp0"

echo [1/3] Cleaning previous build cache...
call gradlew.bat clean
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Gradle clean failed.
    pause
    exit /b %ERRORLEVEL%
)

echo.
echo [2/3] Building Debug APK (Fast Compilation)...
call gradlew.bat :app:assembleDebug --stacktrace
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Debug APK build failed. Please check build logs above.
    pause
    exit /b %ERRORLEVEL%
)

set "APK_SRC=app\build\outputs\apk\debug\app-debug.apk"
set "OUT_DIR=debug_output"

if not exist "%APK_SRC%" (
    echo.
    echo [ERROR] Generated Debug APK not found at %APK_SRC%
    pause
    exit /b 1
)

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd"') do set "TODAY=%%i"
set "YYYY=%TODAY:~0,4%"
set "MM=%TODAY:~4,2%"
set "DD=%TODAY:~6,2%"
set "APK_DST=%OUT_DIR%\Score_debug_APK_%YYYY%%MM%%DD%.apk"

copy /Y "%APK_SRC%" "%APK_DST%" > NUL

echo.
echo ===================================================
echo   SUCCESS! Debug APK created successfully.
echo ===================================================
echo Output File: %APK_DST%
echo.
echo Opening output directory...
explorer "%OUT_DIR%"

pause
