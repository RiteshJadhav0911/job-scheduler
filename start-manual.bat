@echo off
setlocal

echo ============================================
echo   Distributed Job Scheduler - Manual Startup
echo   (backend via Maven, frontend via npm - no Docker)
echo ============================================
echo.

cd /d "%~dp0"

REM --- Check prerequisites -----------------------------------------------
where mvn >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Maven ^(mvn^) was not found on PATH.
    echo Install it from https://maven.apache.org/download.cgi
    pause
    exit /b 1
)

where npm >nul 2>nul
if errorlevel 1 (
    echo [ERROR] npm was not found on PATH.
    echo Install Node.js from https://nodejs.org/
    pause
    exit /b 1
)

REM --- MySQL reminder ------------------------------------------------------
echo This script assumes MySQL is already running locally with:
echo   database: job_scheduler
echo   user:     scheduler_user
echo   password: scheduler_pass
echo.
echo If you have not created these yet, run in MySQL:
echo   CREATE DATABASE job_scheduler;
echo   CREATE USER 'scheduler_user'@'%%' IDENTIFIED BY 'scheduler_pass';
echo   GRANT ALL ON job_scheduler.* TO 'scheduler_user'@'%%';
echo.
pause

REM --- Start backend in its own window -------------------------------------
echo Starting backend (new window)...
start "Job Scheduler - Backend" cmd /k "cd /d "%~dp0backend" && set DB_HOST=localhost&& set DB_USER=scheduler_user&& set DB_PASSWORD=scheduler_pass&& mvn spring-boot:run"

REM --- Wait for backend health ----------------------------------------------
echo Waiting for backend to come up (this can take ~30-60s the first time)...
set count=0
:waitloop
curl -s -o nul -w "%%{http_code}" http://localhost:8080/actuator/health > "%temp%\jobsched_status.txt" 2>nul
set /p status=<"%temp%\jobsched_status.txt"
if "%status%"=="200" goto backend_ready
set /a count+=1
if %count% GEQ 60 goto backend_timeout
timeout /t 2 >nul
goto waitloop

:backend_timeout
echo.
echo Backend did not report healthy within the wait window.
echo Check the "Job Scheduler - Backend" window for errors.
echo Continuing to start the frontend anyway...
goto start_frontend

:backend_ready
echo Backend is up.

:start_frontend
REM --- Install frontend deps if needed, then start in its own window -------
if not exist "%~dp0frontend\node_modules" (
    echo Installing frontend dependencies (first run only)...
    pushd "%~dp0frontend"
    call npm install
    popd
)

echo Starting frontend (new window)...
start "Job Scheduler - Frontend" cmd /k "cd /d "%~dp0frontend" && npm run dev"

REM --- Wait for frontend to be reachable, then open browser -----------------
echo Waiting for frontend dev server...
set count=0
:waitloop2
curl -s -o nul -w "%%{http_code}" http://localhost:5173 > "%temp%\jobsched_status2.txt" 2>nul
set /p status2=<"%temp%\jobsched_status2.txt"
if not "%status2%"=="" goto frontend_ready
set /a count+=1
if %count% GEQ 30 goto frontend_timeout
timeout /t 1 >nul
goto waitloop2

:frontend_timeout
echo Frontend did not respond in time, opening the browser anyway.

:frontend_ready
start "" "http://localhost:5173"

echo.
echo ============================================
echo   Frontend: http://localhost:5173
echo   Backend:  http://localhost:8080
echo ============================================
echo.
echo Backend and frontend are running in their own windows.
echo Close those windows (or Ctrl+C inside them) to stop everything.
echo.
pause
