#!/usr/bin/env sh
# Starts the whole AI Software Factory stack (Docker required).
cd "$(dirname "$0")/.." || exit 1
if [ ! -f .env ]; then
  cp .env.example .env
  echo "A .env file was created from .env.example: set GEMINI_API_KEY, then run again."
  exit 1
fi
docker compose up --build -d
echo "Platform: http://localhost:4200   API docs: http://localhost:8080/swagger-ui.html"
