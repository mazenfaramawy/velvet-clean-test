#!/usr/bin/env bash
# Starts Velvet's backend inside a GitHub Codespace. Runs by itself every time the codespace starts.
# First start builds everything (15-25 minutes); later starts take 2-3 minutes.
set -euo pipefail
cd "$(dirname "$0")/.."

for _ in $(seq 1 60); do docker info >/dev/null 2>&1 && break; sleep 2; done

# Logins: taken from your Codespaces secrets when set; otherwise strong random ones are made once
# and kept in ~/velvet-logins.txt (inside this codespace only, never in git).
logins="$HOME/velvet-logins.txt"
if [ ! -f "$logins" ]; then
  ( umask 077
    pw() { openssl rand -base64 24 | tr -d '/+=' | cut -c1-20; }
    { echo "VELVET_SUPERADMIN_EMAIL=superadmin@velvet.test"
      echo "VELVET_SUPERADMIN_PASSWORD=$(pw)"
      echo "VELVET_DEMO_PASSWORD=$(pw)"; } > "$logins" )
fi
from_file() { grep "^$1=" "$logins" | cut -d= -f2-; }
export VELVET_SUPERADMIN_EMAIL="${VELVET_SUPERADMIN_EMAIL:-$(from_file VELVET_SUPERADMIN_EMAIL)}"
export VELVET_SUPERADMIN_PASSWORD="${VELVET_SUPERADMIN_PASSWORD:-$(from_file VELVET_SUPERADMIN_PASSWORD)}"
export VELVET_DEMO_PASSWORD="${VELVET_DEMO_PASSWORD:-$(from_file VELVET_DEMO_PASSWORD)}"

# Reached through Vercel over HTTPS.
export VELVET_COOKIE_SECURE=true
export VELVET_CORS_ORIGINS="${VELVET_CORS_ORIGINS:-https://velvet-murex-nine.vercel.app,http://localhost:3000}"
export VELVET_PUBLIC_BASE_URL="${VELVET_PUBLIC_BASE_URL:-https://velvet-murex-nine.vercel.app}"
export VELVET_SEED_DEMO="${VELVET_SEED_DEMO:-true}"

compose=(docker compose -f docker-compose.yml -f .devcontainer/compose.codespace.yml)
# Two image builds at a time, so 8 GB is never exceeded.
COMPOSE_BAKE=false COMPOSE_PARALLEL_LIMIT=2 "${compose[@]}" build
"${compose[@]}" up -d --remove-orphans

url="https://${CODESPACE_NAME:-localhost}-8080.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}"
gh codespace ports visibility 8080:public -c "${CODESPACE_NAME:-}" >/dev/null 2>&1 \
  && note="Port 8080 is public." \
  || note="Make port 8080 Public: Ports tab → right-click 8080 → Port Visibility → Public."
echo
echo "Velvet API: $url"
echo "$note"
echo "On Vercel, VELVET_BACKEND_URL must be: $url"
echo "Logins (if you didn't set Codespaces secrets): cat ~/velvet-logins.txt"
