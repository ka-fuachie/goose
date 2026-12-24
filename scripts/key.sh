#!/usr/bin/env bash
# Makes the key that signs releases and gives it to GitHub. Run it once, on your own computer.
# Keep a copy of the folder it makes. Without the key, no update installs over the app, and starting over loses the history.
set -eu
umask 077
REPO=${REPO:-ka-fuachie/goose}
KEEP=${KEEP:-$HOME/goose-key}

if [ -e "$KEEP/goose.p12" ]; then
  echo "Using the key that is already in $KEEP"
else
  mkdir -p "$KEEP"
  WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
  openssl rand -hex 24 > "$WORK/password.txt"
  openssl req -x509 -newkey rsa:4096 -sha256 -nodes -days 18250 -subj "/CN=Goose" -keyout "$WORK/key.pem" -out "$WORK/cert.pem" 2>/dev/null
  openssl pkcs12 -export -name goose -inkey "$WORK/key.pem" -in "$WORK/cert.pem" -out "$WORK/goose.p12" -passout "file:$WORK/password.txt"
  mv "$WORK/goose.p12" "$WORK/password.txt" "$KEEP/"
  echo "Made a key in $KEEP"
fi

if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  openssl base64 -A -in "$KEEP/goose.p12" | gh secret set SIGNING_KEY -R "$REPO"
  tr -d '\n' < "$KEEP/password.txt" | gh secret set SIGNING_PASSWORD -R "$REPO"
else
  openssl base64 -A -in "$KEEP/goose.p12" > "$KEEP/key-for-github.txt"
  echo "Add two secrets on https://github.com/$REPO/settings/secrets/actions"
  echo "  SIGNING_KEY       what is in $KEEP/key-for-github.txt"
  echo "  SIGNING_PASSWORD  what is in $KEEP/password.txt"
fi
echo "Now copy $KEEP somewhere safe, like a password manager. GitHub never shows it again."
