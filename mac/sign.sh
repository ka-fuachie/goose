#!/bin/bash
# mac/sign.sh [app]: signs mac/build/Goose.app with the owner's key, from SIGNING_KEY (a .p12 file in base64) and SIGNING_PASSWORD.
# macOS remembers what Goose may do by who signed it, so every version has to be signed with the same certificate. The one in the
# .p12 file does not say it is for code, and macOS wants that. So one that does is made here from the same key. Nothing in it is
# left to chance, not even the dates, so it comes out the same every time.
set -euo pipefail
APP=${1:-build/Goose.app}
cd "$(dirname "$0")"
: "${SIGNING_KEY:?is not set}" "${SIGNING_PASSWORD:?is not set}"
export SIGNING_PASSWORD
ID=dev.kwabena.goose
WORK=$(mktemp -d) CHAIN=goose-$$.keychain
trap 'security delete-keychain $CHAIN 2>/dev/null; rm -rf "$WORK"' EXIT
umask 077
# macOS only takes what its own openssl wrote, but the key can come from a newer one.
NEWER=$(ls /opt/homebrew/opt/openssl@3/bin/openssl /usr/local/opt/openssl@3/bin/openssl 2>/dev/null | head -1 || true)
openssl() { /usr/bin/openssl "$@"; }

echo "$SIGNING_KEY" | base64 -d > "$WORK/key.p12"
for tool in /usr/bin/openssl $NEWER; do "$tool" pkcs12 -in "$WORK/key.p12" -passin env:SIGNING_PASSWORD -nocerts -nodes -out "$WORK/key.pem" 2>/dev/null && break; done

mkdir "$WORK/ca"; touch "$WORK/ca/index.txt"; echo 01 > "$WORK/ca/serial"
cat > "$WORK/ca.cnf" <<C
[ca]
default_ca = goose
[goose]
database = $WORK/ca/index.txt
serial = $WORK/ca/serial
new_certs_dir = $WORK/ca
default_md = sha256
policy = any
x509_extensions = code
[any]
commonName = supplied
[req]
distinguished_name = name
prompt = no
[name]
CN = Goose
[code]
basicConstraints = critical,CA:FALSE
keyUsage = critical,digitalSignature
extendedKeyUsage = critical,codeSigning
C
openssl req -new -key "$WORK/key.pem" -config "$WORK/ca.cnf" -out "$WORK/ask.pem"
openssl ca -batch -notext -selfsign -config "$WORK/ca.cnf" -keyfile "$WORK/key.pem" -in "$WORK/ask.pem" -out "$WORK/cert.pem" -startdate 20260101000000Z -enddate 20760101000000Z 2>/dev/null
CERT=$(openssl x509 -in "$WORK/cert.pem" -outform der | shasum | cut -d' ' -f1 | tr a-f A-F)
openssl pkcs12 -export -name Goose -inkey "$WORK/key.pem" -in "$WORK/cert.pem" -out "$WORK/code.p12" -passout pass:here
rm "$WORK/key.pem"

security create-keychain -p here $CHAIN
security set-keychain-settings $CHAIN
security unlock-keychain -p here $CHAIN
security import "$WORK/code.p12" -k $CHAIN -P here -f pkcs12 -T /usr/bin/codesign >/dev/null
security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k here $CHAIN >/dev/null
BEFORE=$(security list-keychains -d user | tr -d '"')
security list-keychains -d user -s $CHAIN $BEFORE
# Another certificate would make macOS forget what Goose may do.
[ -n "${TEST_KEY:-}" ] || [ "$(cat cert.txt)" = "$CERT" ] || { echo "The certificate came out as $CERT, and not as before"; exit 1; }
RULE="identifier \"$ID\" and certificate leaf = H\"$CERT\""
codesign --force --timestamp=none --sign "$CERT" --identifier $ID -r="designated => $RULE" $APP
security list-keychains -d user -s $BEFORE

codesign --verify --strict -R="$RULE" $APP
codesign -d -r- $APP 2>&1 | grep designated
