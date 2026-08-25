@echo off
setlocal

echo ============================================
echo   Distributed Job Scheduler - Startup
echo ============================================
echo.

REM Move to the folder this .bat file lives in (so it works no matter
REM where the project folder is, as long as this file sits at its root)
cd /d "%~dp0"

REM Check Docker is available
where docker >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Docker was not found on PATH.
    echo Please install Docker Desktop and make sure it is running:
    echo https://www.docker.com/products/docker-desktop
    pause
    exit /b 1
)

REM Check the Docker engine (Docker Desktop) is actually running, not just installed
docker info >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Docker is installed but Docker Desktop does not appear to be running.
    echo Please open Docker Desktop from the Start menu, wait until it says
    echo "Docker Desktop is running", then run this script again.
    pause
    exit /b 1
)

echo Starting containers (this can take a few minutes on first run)...
docker compose up --build -d

if errorlevel 1 (
    echo.
    echo [ERROR] docker compose failed to start. Scroll up for details.
    pause
    exit /b 1
)

echo.
echo Waiting for the backend to come up...

REM Poll the backend health endpoint until it responds, or give up after ~60s
set count=0
:waitloop
curl -s -o nul -w "%%{http_code}" http://localhost:8080/actuator/health > "%temp%\jobsched_status.txt" 2>nul
set /p status=<"%temp%\jobsched_status.txt"
if "%status%"=="200" goto ready
set /a count+=1
if %count% GEQ 30 goto timeout
timeout /t 2 >nul
goto waitloop

:timeout
echo.
echo Backend did not report healthy in time, opening the browser anyway.
echo If the page does not load yet, just refresh in a few seconds.

:ready
echo.
echo Opening the dashboard in your browser...
start "" "http://localhost:5173"

echo.
echo ============================================
echo   Frontend: http://localhost:5173
echo   Backend:  http://localhost:8080
echo ============================================
echo.
echo Containers are running in the background.
echo To stop everything, run stop.bat in this folder.
echo.
pause
