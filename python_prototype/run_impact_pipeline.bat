@echo off
setlocal
cd /d "%~dp0"
if not exist "%~dp0run_impact_pipeline.py" (
    echo ERROR: run_impact_pipeline.py was not found.
    echo Put all Python files and this BAT file in the same folder.
    pause
    exit /b 1
)
python3 "%~dp0run_impact_pipeline.py" %*
if errorlevel 1 (
    echo.
    echo ERROR: Pipeline failed. Check pipeline_runs folder for pipeline.log.
    pause
    exit /b 1
)
echo.
echo Pipeline finished. Check the pipeline_runs folder.
pause
