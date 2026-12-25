#!/bin/bash
# Puts the latest Goose in Applications and opens it. Run it again to update. The newest release always has a Mac app.
set -euo pipefail
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
APPS=/Applications; [ -w $APPS ] || { APPS=$HOME/Applications; mkdir -p "$APPS"; }
echo "Downloading"
curl -fL --progress-bar -o "$WORK/goose.zip" https://github.com/ka-fuachie/goose/releases/latest/download/goose-mac.zip
ditto -x -k "$WORK/goose.zip" "$WORK"
codesign --verify --strict "$WORK/Goose.app"
launchctl bootout "gui/$(id -u)/dev.kwabena.goose" 2>/dev/null || true
pkill -x Goose 2>/dev/null || true
rm -rf "$APPS/Goose.app"
mv "$WORK/Goose.app" "$APPS/Goose.app"
open "$APPS/Goose.app"
echo "Goose $(defaults read "$APPS/Goose.app/Contents/Info" CFBundleShortVersionString) is in your menu bar"
