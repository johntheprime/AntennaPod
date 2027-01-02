---
name: build-test-device
description: Build, test, install, and debug AntennaPod Opinionated on the local phone using wireless ADB.
---

# Build, Test, and Device

## Purpose

Use this skill for local compilation, unit tests, static checks, wireless ADB installation, and runtime debugging.

## Gradle commands

- Compile app debug: `./gradlew --console=plain :app:assembleDebug`
- Build suffixed debug APK: `./gradlew --console=plain :app:assemblePlayDebug -PopinionatedSuffix=true`
- Opinionated unit tests: `./gradlew --console=plain :opinionated:testPlayDebugUnitTest`
- Module static checks: `./gradlew --console=plain :opinionated:checkstyle :opinionated:lintPlayDebug`
- Repo style before PR: `./gradlew checkstyle lint`
- Java 21 is required. Compiler uses `-Xlint:all` with `-Werror` and excludes only a few warning classes; new warnings break compilation.

## APKs and package IDs

- Debug APK: `app/build/outputs/apk/play/debug/app-play-debug.apk`
- Release APK: `app/build/outputs/apk/play/release/app-play-release.apk`
- Debug package: `de.danoeh.antennapod.debug` (label `AntennaPod Opinionated Debug` when suffixed)
- Opinionated release package: `de.danoeh.antennapod.opinionated` (label `AntennaPod Opinionated` when suffixed; installs alongside official `de.danoeh.antennapod`)
- `-PopinionatedSuffix=true` sets app names, `.opinionated` release application ID/provider authority, and versionName `<opinionated semver>+upstream.<upstream version>`.

## Wireless ADB pipeline (`scripts/adb-wireless.sh`)

Use the script rather than raw `adb install` for local installs:

- First time pair: `./scripts/adb-wireless.sh pair <pairing-ip:port> <6-digit-code>`
- Connect/discover: `./scripts/adb-wireless.sh connect [IP[:PORT]]` (mDNS, cached host/port scan, legacy `:5555` subnet scan)
- Status: `./scripts/adb-wireless.sh status`
- Tests: `./scripts/adb-wireless.sh test`
- Debug install (build + install + launch): `./scripts/adb-wireless.sh install-debug`
- Release install (build signed release + install + launch): `./scripts/adb-wireless.sh install-release`
- Full pipelines: `./scripts/adb-wireless.sh pipeline-debug` / `pipeline-release`
- Logs/crash: `./scripts/adb-wireless.sh logcat` / `crash`
- If release install hits signature/version mismatch: `ALLOW_UNINSTALL=1 ./scripts/adb-wireless.sh install-release` (only uninstalls `de.danoeh.antennapod.opinionated`; debug data untouched)
- Cache: `~/.cache/antennapod-adb/last_target`
- `scripts/build-opinionated.sh` delegates to `pipeline-debug`; `scripts/build-opinionated-release.sh` builds signed `:app:assembleRelease`.

Default local verification for code changes: compile, run relevant tests, build release, then install the release APK with `./scripts/adb-wireless.sh install-release` unless the user asks for debug.

## Device UI checks

- Dump screen: `adb shell uiautomator dump /sdcard/ui.xml; adb shell cat /sdcard/ui.xml`
- Tap/swipe: `adb shell input tap <x> <y>`; `adb shell input swipe <x1> <y1> <x2> <y2> <ms>`
- App logs: `adb logcat -d | grep "de.danoeh.antennapod" | tail -20`
- Launch package manually: `adb shell monkey -p <package> 1`

Example: verify What's new by launching fresh/cleared prefs or deleting `opinionated_whats_new` prefs, checking dialog title/message, closing, then confirming it does not reappear on next launch and remains clickable from About.

## Maintenance

Update when Gradle tasks, script commands, package IDs, APK paths, or phone install conventions change.

See also: [Release and Versioning](../release-versioning/SKILL.md), [Device Data Scripts](../device-data-scripts/SKILL.md).
