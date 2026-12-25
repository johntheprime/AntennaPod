#!/usr/bin/env bash
set -euo pipefail

./gradlew --console=plain :app:assembleRelease \
  -PopinionatedSuffix=true \
  -PreleaseStoreFile="${RELEASE_STORE_FILE:-keystore}" \
  -PreleaseStorePassword="${RELEASE_STORE_PASSWORD:-password}" \
  -PreleaseKeyAlias="${RELEASE_KEY_ALIAS:-alias}" \
  -PreleaseKeyPassword="${RELEASE_KEY_PASSWORD:-password}"
