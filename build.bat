@echo off
setlocal
echo ============================================================
echo   Aeroline Travels - Build Unified Application
echo ============================================================

cd /d "%~dp0"
echo 1/2: Building React Frontend...
cd frontend
call npm run build
if %ERRORLEVEL% NEQ 0 (
    echo Frontend build failed!
    exit /b %ERRORLEVEL%
)

cd ..
echo 2/2: Copying Frontend into Spring Boot Static Resources...
if not exist "backend\src\main\resources\static" mkdir "backend\src\main\resources\static"
robocopy frontend\dist backend\src\main\resources\static /MIR /NFL /NDL /NJH /NJS

echo Packaging Spring Boot Unified JAR...
call mvn -f backend\pom.xml clean package -DskipTests
if %ERRORLEVEL% NEQ 0 (
    echo Backend build failed!
    exit /b %ERRORLEVEL%
)

echo ============================================================
echo   SUCCESS! Unified artifact ready:
echo   backend\target\aeroline-backend-1.0.0.jar
echo ============================================================
pause
