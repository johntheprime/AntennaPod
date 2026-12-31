# Auto-play-on-launch fix findings

## What was wrong

The auto-play logic relied on a per-instance `firstStart` flag plus a `pendingForegroundAutoPlay` flag that could remain true after the activity was recreated (e.g. toggling the setting in Settings and returning). This caused spurious auto-play later. The launcher path (`SplashActivity` → `MainActivity`) also consumed the "first start" flag on the wrong activity.

## Fix (`MainActivity.java`)

- Track background state at the process level with `ProcessLifecycleOwner`: mark the process stopped on `ON_STOP` (`processStopped = true`).
- `MainActivity.onStart()` auto-plays only if the app is returning from the background (`processStopped`) and the auto-play-on-launch setting is on, then resets `processStopped`/`suppressForegroundAutoPlay` so it fires once.
- Navigating to Settings (`PreferenceActivity`) keeps the process in the foreground, so returning to the Queue does not auto-play.
- Returning directly to a non-main screen (or via config change / theme restart) is suppressed so it won't auto-play later.
- Replaced the leaky `firstStart`/`pendingForegroundAutoPlay` fields with `processStopped`/`suppressForegroundAutoPlay`.

## Gradle changes

- `app/build.gradle`: added explicit `implementation libs.androidx.lifecycle.process` dependency; bumped `versionCode` to `3130004` / `versionName` to `3.13.0-beta4`.
- `gradle/libs.versions.toml`: added `androidx-lifecycle-process = { module = "androidx.lifecycle:lifecycle-process", version = "2.6.2" }`.

## Verification (Android 13)

- Cold start, setting ON → auto-plays
- Cold start, setting OFF → stays paused
- Home → launcher icon → auto-plays
- Home → recents → auto-plays
- Settings → back to Queue → does not auto-play
- Disable → cold start → enable in Settings → return → does not auto-play

## Files changed

- `app/build.gradle`
- `app/src/main/java/de/danoeh/antennapod/activity/MainActivity.java`
- `gradle/libs.versions.toml`
