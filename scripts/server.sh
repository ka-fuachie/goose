#!/usr/bin/env bash
# Puts the server on your own Cloudflare account and shows a code to scan with the phone. Run it again to update the server.
# The key it makes lets devices in. Keep the folder it is in, next to the key that signs releases.
set -eu
umask 077
KEEP=${KEEP:-$HOME/goose-key}
cd "$(dirname "$0")/../server"

command -v node >/dev/null || { echo "This needs Node 22 or newer, from https://nodejs.org"; exit 1; }
npm ci --no-audit --no-fund --loglevel=error
npx wrangler whoami 2>&1 | grep -q "You are logged in" || npx wrangler login

mkdir -p "$KEEP"
[ -s "$KEEP/server-key.txt" ] || openssl rand -hex 32 > "$KEEP/server-key.txt"

LOG=$(mktemp); trap 'rm -f "$LOG"' EXIT
npx wrangler deploy 2>&1 | tee "$LOG"
ADDRESS=$(grep -oE 'https://[a-z0-9.-]+\.workers\.dev' "$LOG" | head -1)
tr -d '\n' < "$KEEP/server-key.txt" | npx wrangler secret put KEY
[ -n "$ADDRESS" ] || { echo "It is there, but its address did not show. Look on https://dash.cloudflare.com under Workers"; exit 1; }

LINK="$ADDRESS/join#key=$(tr -d '\n' < "$KEEP/server-key.txt")"
echo
node -e 'require("qrcode-terminal").generate(process.argv[1], { small: true })' "$LINK"
echo "Scan this with the phone, or open it there:"
echo "$LINK"
echo
echo "Anyone with this link can see your history, so do not share it."
