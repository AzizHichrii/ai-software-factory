@echo off
REM Builds and starts the stack, writing all output to logs\ so it can be inspected.
cd /d "%~dp0"
if not exist logs mkdir logs
echo [%date% %time%] docker version > logs\compose.log
docker version >> logs\compose.log 2>&1
echo [%date% %time%] compose build+up >> logs\compose.log
docker compose up --build -d >> logs\compose.log 2>&1
echo EXIT=%ERRORLEVEL% >> logs\compose.log
timeout /t 60 /nobreak > nul
docker compose ps -a > logs\ps.log 2>&1
docker compose logs --no-color --tail 300 backend > logs\backend.log 2>&1
docker compose logs --no-color --tail 100 runner ai-service frontend > logs\services.log 2>&1
echo DONE >> logs\compose.log
