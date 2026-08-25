@echo off
cd /d "%~dp0"
echo Stopping Job Scheduler containers...
docker compose down
echo.
echo Stopped. Press any key to close.
pause >nul
