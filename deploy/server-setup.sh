#!/usr/bin/env bash
# Runs ON the server (Ubuntu 24.04 on Oracle Cloud). Safe to run again: each step only does what's missing.
# You normally don't call it yourself: deploy/push.sh copies the project over and runs it.
set -euo pipefail
cd "$(dirname "$0")/.."

# 1. Docker
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
fi

# 2. Swap, so building seven Java images never runs out of memory
if ! sudo swapon --show | grep -q /swapfile; then
  sudo fallocate -l 4G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile >/dev/null && sudo swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

# 3. Oracle's Ubuntu image rejects everything except SSH: let web traffic (80, 443) in
for port in 80 443; do
  if ! sudo iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null; then
    at=$(sudo iptables -L INPUT --line-numbers | awk '/REJECT/ {print $1; exit}')
    sudo iptables -I INPUT "${at:-1}" -p tcp --dport "$port" -j ACCEPT
  fi
done
sudo apt-get install -y -qq netfilter-persistent >/dev/null 2>&1 || true
sudo netfilter-persistent save >/dev/null 2>&1 || true

# 4. The server's own address and secrets, made once and kept only here (never in git)
if [ ! -f .env.server ]; then
  ip=$(curl -fsS https://api.ipify.org)
  secret() { openssl rand -hex 24; }
  umask 077
  cat > .env.server <<ENV
# Made by deploy/server-setup.sh on $(date -u +%F). Lives only on this server.
VELVET_HOST=${ip//./-}.sslip.io
POSTGRES_PASSWORD=$(secret)
IDENTITY_DB_PASSWORD=$(secret)
VENUE_DB_PASSWORD=$(secret)
GUEST_DB_PASSWORD=$(secret)
RESERVATION_DB_PASSWORD=$(secret)
EVENT_DB_PASSWORD=$(secret)
VELVET_SERVICE_SECRET_RESERVATION=$(secret)
VELVET_SERVICE_SECRET_EVENT=$(secret)
VELVET_COOKIE_SECURE=true
VELVET_TRUSTED_PROXIES=2
VELVET_PUBLIC_BASE_URL=${VELVET_PUBLIC_BASE_URL:-https://velvet-murex-nine.vercel.app}
ENV
fi

# 5. Build and start (first run: 15-25 minutes; later runs only rebuild what changed)
sudo docker compose --env-file .env --env-file .env.server \
  -f docker-compose.yml -f deploy/docker-compose.server.yml up -d --build --remove-orphans

host=$(grep '^VELVET_HOST=' .env.server | cut -d= -f2)
echo
echo "Velvet API is starting at:  https://$host"
echo "Check it in a minute:       curl https://$host/actuator/health"
echo "On Vercel, set VELVET_BACKEND_URL to https://$host and redeploy."
