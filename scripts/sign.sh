#!/usr/bin/env bash
# sign.sh <in> <out>: signs a release with the owner's key, from SIGNING_KEY (a .p12 file in base64) and SIGNING_PASSWORD.
# Up to v0.3.0 the app was signed with app/debug.keystore, which everyone can see. A phone only takes an update from another key
# when the old key vouches for the new one, so that is added here. The old key alone is refused from then on.
set -eu
IN=$1 OUT=$2
: "${SIGNING_KEY:?is not set. Run scripts/key.sh once, or see the README}" "${SIGNING_PASSWORD:?is not set}"
export SIGNING_PASSWORD
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
SIGNER=${SIGNER:-$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/apksigner}

(umask 077; echo "$SIGNING_KEY" | base64 -d > "$WORK/key.p12")
WAS=(--ks app/debug.keystore --ks-pass pass:android --ks-key-alias androiddebugkey)
NOW=(--ks "$WORK/key.p12" --ks-pass env:SIGNING_PASSWORD)

"$SIGNER" rotate --out "$WORK/lineage" --old-signer "${WAS[@]}" --new-signer "${NOW[@]}"
# From Android 9, so on every phone the app runs on. Left out, it would only count from Android 13.
"$SIGNER" sign --rotation-min-sdk-version 28 --lineage "$WORK/lineage" --out "$OUT" "${WAS[@]}" --next-signer "${NOW[@]}" "$IN"
"$SIGNER" verify --min-sdk-version 29 --print-certs "$OUT"
