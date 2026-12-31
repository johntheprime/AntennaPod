#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ -z "${JAVA_HOME:-}" ]; then
  JBR="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  if [ -x "$JBR/bin/java" ]; then
    export JAVA_HOME="$JBR"
    export PATH="$JAVA_HOME/bin:$PATH"
  fi
fi

KEYSTORE="${RELEASE_STORE_FILE:-$ROOT/release-keystore.jks}"
if [ ! -f "$KEYSTORE" ]; then
  echo "Release keystore not found: $KEYSTORE" >&2
  echo "Run scripts/generate-keystore.sh first or set RELEASE_STORE_FILE." >&2
  exit 1
fi

./gradlew --console=plain :app:assembleRelease \
  -PopinionatedSuffix=true \
  -PreleaseStoreFile="$KEYSTORE" \
  -PreleaseStorePassword="${RELEASE_STORE_PASSWORD:-android}" \
  -PreleaseKeyAlias="${RELEASE_KEY_ALIAS:-opinionated}" \
  -PreleaseKeyPassword="${RELEASE_KEY_PASSWORD:-android}"
