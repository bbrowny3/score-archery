@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo Archery Score App (Score) Test Runner and Auto Report
echo ========================================================
echo.

set "PATH=%PATH%;C:\Users\user\AppData\Local\Android\Sdk\emulator;C:\Users\user\AppData\Local\Android\Sdk\platform-tools"
set "REPORT_SCRIPT=%~dp0test\generate_report.ps1"
set "LOG_DIR=%~dp0test\logs"
set "LOG_FILE=%LOG_DIR%\latest-test-run.log"

if not exist "%LOG_DIR%" mkdir "%LOG_DIR%"

echo [1/2] Marking the start of this test run...
powershell -NoProfile -ExecutionPolicy Bypass -File "%REPORT_SCRIPT%" -StartRun
if errorlevel 1 (
    echo [ERROR] Could not initialize the test run marker.
    pause
    exit /b 1
)

echo [2/2] Running unit tests and instrumented Android tests...
echo Gradle output is being saved to test\logs\latest-test-run.log
call .\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest --rerun-tasks --console=plain > "%LOG_FILE%" 2>&1
set "TEST_EXIT_CODE=%ERRORLEVEL%"

echo.
echo Generating the report from results produced by this run...
powershell -NoProfile -ExecutionPolicy Bypass -File "%REPORT_SCRIPT%" -GradleExitCode %TEST_EXIT_CODE%
set "REPORT_EXIT_CODE=%ERRORLEVEL%"

echo.
echo ========================================================
if "%REPORT_EXIT_CODE%"=="0" if "%TEST_EXIT_CODE%"=="0" (
    echo [SUCCESS] All tests passed.
) else (
    echo [WARNING] Tests failed or the results are incomplete.
    echo Check test\テスト実行結果レポート.md and test\logs\latest-test-run.log
)
echo ========================================================
echo.
pause
exit /b %TEST_EXIT_CODE%
