#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEYSTORE="${KEYSTORE:-$ROOT/release-keystore.jks}"
KEY_ALIAS="${KEY_ALIAS:-opinionated}"
STORE_PASSWORD="${STORE_PASSWORD:-android}"
KEY_PASSWORD="${KEY_PASSWORD:-$STORE_PASSWORD}"
VALID_DAYS="${VALID_DAYS:-18250}"

if [ -f "$KEYSTORE" ] && [ "${FORCE:-0}" != "1" ]; then
  echo "Release keystore already exists: $KEYSTORE (set FORCE=1 to regenerate)"
else
  keytool -genkeypair \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -dname "cn=AntennaPod Opinionated, ou=Development, o=Fork, c=US" \
    -validity "$VALID_DAYS" \
    -keystore "$KEYSTORE" \
    -storepass "$STORE_PASSWORD" \
    -keypass "$KEY_PASSWORD" \
    -storetype JKS
fi

keytool -list -v -keystore "$KEYSTORE" -alias "$KEY_ALIAS" -storepass "$STORE_PASSWORD" -keypass "$KEY_PASSWORD"
