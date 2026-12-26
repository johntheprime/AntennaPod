#!/usr/bin/env bash
set -euo pipefail

./gradlew --console=plain :app:installPlayDebug -PopinionatedSuffix=true
