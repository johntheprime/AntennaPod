#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEYSTORE="${RELEASE_STORE_FILE:-$ROOT/release-keystore.jks}"
KEY_ALIAS="${RELEASE_KEY_ALIAS:-opinionated}"
STORE_PASSWORD="${RELEASE_STORE_PASSWORD:-android}"
KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-android}"
REPO="${GITHUB_REPO:-johntheprime/AntennaPod}"

if [ ! -f "$KEYSTORE" ]; then
  echo "Release keystore not found: $KEYSTORE" >&2
  echo "Run scripts/generate-keystore.sh first." >&2
  exit 1
fi

if ! command -v gh >/dev/null 2>&1; then
  echo "GitHub CLI (gh) is required." >&2
  exit 1
fi

BASE64_KEYSTORE="$(base64 < "$KEYSTORE" | tr -d '\n')"
printf '%s' "$BASE64_KEYSTORE" | gh secret set RELEASE_KEYSTORE_BASE64 -R "$REPO"
gh secret set RELEASE_STORE_PASSWORD --body "$STORE_PASSWORD" -R "$REPO"
gh secret set RELEASE_KEY_ALIAS --body "$KEY_ALIAS" -R "$REPO"
gh secret set RELEASE_KEY_PASSWORD --body "$KEY_PASSWORD" -R "$REPO"

echo "Updated release secrets for $REPO from $KEYSTORE"
