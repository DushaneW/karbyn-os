@echo off
rem Double-click to try Karbyn on two emulated phones. See docs/install.
cd /d "%~dp0"
for %%p in (py python python3) do (
    %%p -c "import sys; sys.exit(sys.version_info < (3, 12))" >nul 2>nul && (
        %%p tools\start.py %*
        goto end
    )
)
echo Python 3.12 or newer is missing. Install it with this command and start again:
echo.
echo     winget install Python.Python.3.12
echo.
:end
if "%~1"=="" pause
