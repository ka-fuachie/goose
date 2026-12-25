#!/usr/bin/env bash
# Has GitHub put the server on your own Cloudflare account, and opens a page with a code for the first device.
# After that GitHub updates the server whenever its code changes. It keeps the key that lets devices in next to the key that
# signs releases, so keep that folder. Run it again for a new code, like when no device is left to give one. With "new" it sets
# the server up again.
set -eu
umask 077
REPO=${REPO:-ka-fuachie/goose}
KEEP=${KEEP:-$HOME/goose-key}
API=${API:-https://api.cloudflare.com/client/v4}
NAME=goose-share

# The page asks for a code itself, with the key.
page() {
  local link="$1/join#key=$(tr -d '\n' < "$KEEP/server-key.txt")"
  if command -v open >/dev/null; then open "$link"; else echo "$link"; fi
  echo "Scan the code in the browser with your phone, or type it. On a Mac, the page can also open Goose."
  echo "Do not show that page to anyone, because it lets a device in."
}
if [ "${1:-}" != new ] && [ -s "$KEEP/server-address.txt" ] && [ -s "$KEEP/server-key.txt" ]; then
  page "$(cat "$KEEP/server-address.txt")"
  exit
fi

command -v gh >/dev/null && gh auth status >/dev/null 2>&1 || { echo "This needs gh, signed in: https://cli.github.com"; exit 1; }

echo "Make a token on https://dash.cloudflare.com/profile/api-tokens"
echo "  Create Token, then the template Edit Cloudflare Workers, then your account and All zones"
printf "Paste it here, it will not show: "
read -rs TOKEN; echo

# The token goes in through a file, so it is not in the list of running programs.
ask() { printf 'header = "Authorization: Bearer %s"\n' "$TOKEN" | curl -sS --max-time 30 -K - "$API$1"; }
one() { tr -d '\n' | grep -oE "\"$1\" *: *\"[^\"]*\"" | sed -E 's/.*: *"(.*)"/\1/'; }

ACCOUNTS=$(ask /accounts | one id | grep -E '^[0-9a-f]{32}$' | sort -u || true)
case $(echo "$ACCOUNTS" | grep -c .) in
  0) echo "Cloudflare did not take that token. Check that it was made with the template Edit Cloudflare Workers."; exit 1 ;;
  1) ACCOUNT=$ACCOUNTS ;;
  *) echo "That token is for more than one account. Make one for only the account you want to use."; exit 1 ;;
esac
SUBDOMAIN=$(ask "/accounts/$ACCOUNT/workers/subdomain" | one subdomain | head -1 || true)
[ -n "$SUBDOMAIN" ] || { echo "Open https://dash.cloudflare.com/$ACCOUNT/workers-and-pages once, so Cloudflare gives you an address. Then run this again."; exit 1; }

mkdir -p "$KEEP"
[ -s "$KEEP/server-key.txt" ] || openssl rand -hex 32 > "$KEEP/server-key.txt"
printf %s "$TOKEN" | gh secret set CLOUDFLARE_API_TOKEN -R "$REPO"
printf %s "$ACCOUNT" | gh secret set CLOUDFLARE_ACCOUNT_ID -R "$REPO"
tr -d '\n' < "$KEEP/server-key.txt" | gh secret set SERVER_KEY -R "$REPO"

ADDRESS="https://$NAME.$SUBDOMAIN.workers.dev"
gh workflow run server.yml -R "$REPO" --ref main
echo "GitHub is putting it there. That takes a minute or two."
for _ in $(seq 1 60); do
  # The page only shows up once there is a key too.
  if curl -sf --max-time 10 "$ADDRESS/join" 2>/dev/null | grep -q "Share your limits"; then UP=1; break; fi
  sleep 5
done
[ -n "${UP:-}" ] || { echo "It is not there yet. See what happened on https://github.com/$REPO/actions/workflows/server.yml"; exit 1; }

echo "$ADDRESS" > "$KEEP/server-address.txt"
echo "It is there."
page "$ADDRESS"
