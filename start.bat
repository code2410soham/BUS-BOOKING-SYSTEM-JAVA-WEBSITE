@echo off
setlocal
echo ============================================================
echo   Aeroline Travels - Unified Bus Reservation System
echo   Port: http://localhost:8080
echo ============================================================

cd /d "%~dp0"
java -jar backend\target\aeroline-backend-1.0.0.jar
pause
