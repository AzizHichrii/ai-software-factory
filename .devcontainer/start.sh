#!/usr/bin/env bash
# Starts the whole platform inside a GitHub Codespace and makes port 4200 public.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  # GEMINI_API_KEY and AIF_ADMIN_PASSWORD come from Codespaces secrets (GitHub Settings > Codespaces).
  if [ -n "${GEMINI_API_KEY:-}" ]; then PROVIDER=gemini; else PROVIDER=mock; fi
  ADMINPW="${AIF_ADMIN_PASSWORD:-$(openssl rand -hex 8)}"
  cat > .env <<ENV
LLM_PROVIDER=$PROVIDER
LLM_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai
LLM_API_KEY=${GEMINI_API_KEY:-not-set}
LLM_CHAT_MODEL=gemini-3.5-flash-lite
LLM_EMBEDDING_MODEL=gemini-embedding-001
RAG_EMBEDDINGS=$([ "$PROVIDER" = gemini ] && echo provider || echo hash)
DB_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -hex 32)
INTERNAL_TOKEN=$(openssl rand -hex 24)
ADMIN_EMAIL=admin@aifactory.local
ADMIN_PASSWORD=$ADMINPW
ENV
  chmod 600 .env
  echo "LLM: $PROVIDER | admin@aifactory.local / $ADMINPW"
fi

echo "Building and starting (first start: 10-20 min)..."
docker compose up -d --build

echo "Waiting for the platform..."
for i in $(seq 1 90); do
  curl -fs http://localhost:4200 >/dev/null && curl -fs http://localhost:8080/actuator/health >/dev/null && break
  sleep 10
done

gh codespace ports visibility 4200:public -c "$CODESPACE_NAME" >/dev/null 2>&1 \
  || echo "Make port 4200 public by hand: PORTS tab > right-click 4200 > Port Visibility > Public"

echo
echo "Public link: https://${CODESPACE_NAME:-?}-4200.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}"
echo "Admin login: admin@aifactory.local / $(grep ^ADMIN_PASSWORD= .env | cut -d= -f2)"
