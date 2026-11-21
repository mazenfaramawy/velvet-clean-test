#!/usr/bin/env bash
# Run on your Mac: copies Velvet to your Oracle server and (re)starts it there.
#   deploy/push.sh <server-public-ip> [path-to-ssh-key]
# Use it the first time and after every change you want online.
set -euo pipefail
ip="${1:?usage: deploy/push.sh <server-public-ip> [ssh-key]}"
key="${2:-$HOME/.ssh/velvet-oracle.key}"
cd "$(dirname "$0")/.."
[ -f .env ] || { echo "No .env here: create it first (see .env.example)"; exit 1; }
chmod 600 "$key"
ssh_opts=(-i "$key" -o StrictHostKeyChecking=accept-new)

echo "Copying Velvet to $ip ..."
rsync -az --delete -e "ssh ${ssh_opts[*]}" \
  --exclude .git --exclude node_modules --exclude target --exclude .next --exclude .env.server \
  ./ "ubuntu@$ip:velvet/"

echo "Starting it on the server (the first time takes 15-25 minutes) ..."
ssh "${ssh_opts[@]}" "ubuntu@$ip" 'bash velvet/deploy/server-setup.sh'
