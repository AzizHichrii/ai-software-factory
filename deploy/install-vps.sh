#!/usr/bin/env bash
# One-command install on a fresh Ubuntu 22.04/24.04 server (2 vCPU / 4 GB RAM minimum).
#   curl -fsSL https://raw.githubusercontent.com/AzizHichrii/ai-software-factory/main/deploy/install-vps.sh | sudo bash
set -euo pipefail
REPO=https://github.com/AzizHichrii/ai-software-factory.git
DIR=/opt/ai-software-factory

echo "== 1/5 Docker"
command -v docker >/dev/null || curl -fsSL https://get.docker.com | sh

echo "== 2/5 Swap (Maven builds need memory)"
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "== 3/5 Code"
if [ -d "$DIR/.git" ]; then git -C "$DIR" pull --ff-only; else git clone "$REPO" "$DIR"; fi
cd "$DIR"

echo "== 4/5 Configuration"
if [ ! -f .env ]; then
  IP=$(curl -fsS https://api.ipify.org)
  DOMAIN="${DOMAIN:-${IP//./-}.sslip.io}"
  read -rp "Gemini API key: " KEY </dev/tty
  read -rsp "Admin password (min 8 chars): " ADMINPW </dev/tty; echo
  cat > .env <<ENV
DOMAIN=$DOMAIN
LLM_PROVIDER=gemini
LLM_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai
LLM_API_KEY=$KEY
LLM_CHAT_MODEL=gemini-3.5-flash-lite
LLM_EMBEDDING_MODEL=gemini-embedding-001
RAG_EMBEDDINGS=provider
DB_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -hex 32)
INTERNAL_TOKEN=$(openssl rand -hex 24)
ADMIN_EMAIL=admin@aifactory.local
ADMIN_PASSWORD=$ADMINPW
ENV
  chmod 600 .env
fi

echo "== 5/5 Build and start (first time: 10-20 min)"
docker compose -f docker-compose.yml -f deploy/docker-compose.prod.yml up -d --build
echo
echo "Ready: https://$(grep ^DOMAIN= .env | cut -d= -f2)"
