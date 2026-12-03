@echo off
REM Aeroline Travels — Dev Startup Script (CMD / Windows Batch)
REM Usage: start-dev.bat
REM Opens two separate terminal windows: backend + frontend

echo.
echo =====================================================
echo   AEROLINE TRAVELS — Dev Server Startup
echo =====================================================
echo.

set ROOT=%~dp0
set MVN=C:\Users\SOHAM BAHIRAT\.tools\apache-maven-3.9.9\bin\mvn.cmd

echo [1/2] Starting Spring Boot backend in a new window...
start "Aeroline Backend - port 8080" cmd /k "cd /d "%ROOT%backend" && "%MVN%" spring-boot:run"

echo [2/2] Starting Vite frontend in a new window...
start "Aeroline Frontend - port 5173" cmd /k "cd /d "%ROOT%frontend" && npm run dev"

echo.
echo =====================================================
echo   Both servers are starting in separate windows.
echo.
echo   Backend  -^> http://localhost:8080
echo   Frontend -^> http://localhost:5173
echo.
echo   Wait ~30 seconds for the backend to fully start,
echo   then open http://localhost:5173 in your browser.
echo =====================================================
echo.
pause
