@echo off
REM Starts the whole AI Software Factory stack on Windows (Docker Desktop required).
cd /d "%~dp0\.."
if not exist .env (
  copy .env.example .env >nul
  echo A .env file was created from .env.example - put your GEMINI_API_KEY in it, then run this script again.
  notepad .env
  exit /b 1
)
docker compose up --build -d
echo.
echo Platform: http://localhost:4200   API docs: http://localhost:8080/swagger-ui.html
