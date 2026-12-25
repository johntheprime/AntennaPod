#!/usr/bin/env bash
set -euo pipefail

./gradlew --console=plain :app:assembleDebug -PopinionatedSuffix=true
apk=$(find app/build/outputs/apk -name "*.apk" | head -n 1)
adb install -r "$apk"
