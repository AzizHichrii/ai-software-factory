@echo off
cd /d "%~dp0"
if not exist logs mkdir logs
docker compose ps -a > logs\ps.log 2>&1
docker compose logs --no-color --tail 400 backend > logs\backend.log 2>&1
docker compose logs --no-color --tail 200 runner ai-service > logs\services.log 2>&1
