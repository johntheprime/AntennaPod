# Upstream Sync and Fork Divergence Record

Purpose: preserve opinionated fork changes when merging `upstream/develop` into `opinionated`.

## Sync rules

1. Sync according to `AGENTS.md`: fast-forward `develop` to `upstream/develop`, then merge `develop` into `opinionated` with `--no-ff`.
2. Resolve conflicts manually. Never use `git checkout --theirs` or `git checkout --ours` for the files listed below. Keep upstream changes and re-apply the fork-specific additions.
3. Do not delete or replace fork-only files during conflict resolution.
4. Run the post-sync checklist below before committing the merge.

## Fork-only paths (must never be removed or overwritten)

- `opinionated/` (the fork Android library module: `build.gradle`, manifest, `OpinionatedBootstrap`, `autoplay/`, `feeds/`, `ui/`, `assets/opinionated-release-notes.json`, resources, and tests)
- `.agent/` (development skill index and skill files)
- `.github/workflows/release-opinionated.yml`
- `opinionated-version.txt`
- `NOTICE`
- `AGENTS.md`, `README.md`
- `docs/opinionated-architecture-en.md`, `docs/opinionated-architecture-zh.md`, `docs/opinionated-module-analysis.md`, `docs/opinionated-upstream-sync.md`
- `FEATURE_FIXES.md`, `FINDINGS.md`
- `ui/common/src/opinionatedRelease/res/` (orange release launcher icon backgrounds and legacy icons)
- `ui/common/src/opinionatedDebug/res/` (purple debug launcher icon backgrounds and legacy icons)
- `scripts/adb-wireless.sh`, `scripts/add_downloaded_episodes_to_queue.py`, `scripts/build-opinionated-release.sh`, `scripts/build-opinionated.sh`, `scripts/generate-keystore.sh`, `scripts/sync-release-secrets.sh`, `scripts/transfer_debug_to_release.py`, `scripts/transfer_downloads_to_debug.py`
- Xiaoyuzhou/Ximalaya sources and tests under `opinionated/src/main/java/de/danoeh/antennapod/opinionated/feeds/` and `opinionated/src/test/java/de/danoeh/antennapod/opinionated/feeds/`

## Upstream files with intentional fork changes

### GPL compliance and spin-off UI

| File | Fork change to preserve |
| --- | --- |
| `NOTICE` | GPL modification, copyright, and corresponding-source notice. |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java` | Remove upstream's package-hash check and red unofficial-package GPL warning. Delegate About/BugReport fragment creation and project documentation/Contribute/forum link customization to `OpinionatedUi`. Do not restore the `PREF_CATEGORY_PROJECT` warning branch. |

Fork About/BugReport fragments, fork link configuration, and fork-only strings live in `:opinionated`; upstream `AboutFragment.java`, `BugReportFragment.java`, `preferences_about.xml`, and `ui/i18n` should remain unmodified.

### Package ID, versioning, and release

| File | Fork change to preserve |
| --- | --- |
| `app/build.gradle` | Read `opinionated-version.txt` via `opinionatedSemver`; with `-PopinionatedSuffix=true`, set release `applicationIdSuffix ".opinionated"`, provider authority `de.danoeh.antennapod.opinionated.provider`, and versionName `<semver>+upstream.<upstream version>`. Depend on `:opinionated`. |
| `common.gradle` | With `-PopinionatedSuffix=true`, set app names `AntennaPod Opinionated` and `AntennaPod Opinionated Debug`. |
| `ui/common/build.gradle` | With `-PopinionatedSuffix=true`, add `src/opinionatedRelease/res` to release (orange icon) and replace debug res dirs with `src/opinionatedDebug/res` (purple icon instead of upstream's debug ray icon). Keep main adaptive foreground/monochrome. |
| `.github/workflows/release-opinionated.yml` | Validates current `opinionated-version.txt` and a non-empty matching entry in `opinionated/src/main/assets/opinionated-release-notes.json`, builds signed free/play release APKs with `-PopinionatedSuffix=true`, and publishes `opinionated-v<semver>` with the extracted notes. Does not bump or commit the version. |
| `opinionated-version.txt` | Independent SemVer source of truth; bump the patch manually for every code change and add the matching release-notes entry. |
| `.gitignore` | Ignore `release-keystore.jks`. |
| `scripts/adb-wireless.sh` | Release package is `de.danoeh.antennapod.opinionated`; debug package remains `de.danoeh.antennapod.debug`. |
| `scripts/transfer_debug_to_release.py`, `scripts/transfer_downloads_to_debug.py` | Transfer target package is `de.danoeh.antennapod.opinionated`. |

### Module seams, auto-play, and queue continuation

| File | Fork change to preserve |
| --- | --- |
| `settings.gradle` | `include ':opinionated'`. |
| `gradle/libs.versions.toml` | `androidx-lifecycle-process` entry used by `:opinionated`. |
| `app/src/main/java/de/danoeh/antennapod/PodcastApp.java` | Call `OpinionatedBootstrap.initialize(this, MainActivity.class, SplashActivity.class)` before `ClientConfigurator.initialize(this)`. |
| `app/src/main/java/de/danoeh/antennapod/activity/MainActivity.java` | Call `OpinionatedBootstrap.onMainActivityRestarting()` in `restartActivity()` and `OpinionatedBootstrap.onMainActivityStarted(this)` at the end of `onStart()`. |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/PlaybackPreferencesFragment.java` | Call `OpinionatedUi.addPlaybackPreferences(this)` in `onCreatePreferences`; auto-play category/preferences are added by the pack. |
| `playback/base/src/main/java/de/danoeh/antennapod/playback/base/QueueContinuationRegistry.java` | New generic provider registry with no-op default; no fork class names. |
| `playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java` | After upstream next-item lookup and `PlayableUtils.updateDatabaseAfterPlayback(...)`, call `QueueContinuationRegistry.getNextItem(item)` when there is no next item. Retain upstream cleanup; follow-queue wrap-around policy lives in the pack provider. |

### Xiaoyuzhou/Ximalaya URL subscription support

| File | Fork change to preserve |
| --- | --- |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/AddFeedFragment.java` | Call `OpinionatedUi.addFeedActions(this, viewBinding.searchPodcastIndexButton)` after wiring the search buttons. The pack owns the website URL button and dialog. |
| `net/common/src/main/java/de/danoeh/antennapod/net/common/AntennapodHttpClient.java` | Generic `addInterceptor(Interceptor)` API and extra-interceptor list; no fork class names. |
| `net/discovery/src/main/java/de/danoeh/antennapod/net/discovery/PodcastSearcherRegistry.java` | Generic `addSearchProvider(PodcastSearcher, float)` API and extra-provider list; no fork class names. |

## Post-sync checklist

Run from the repo root after resolving the merge and before committing:

```sh
git diff --name-status upstream/develop...HEAD
grep -n "packageHash\|PREF_CATEGORY_PROJECT" app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java
grep -RIn "johntheprime" opinionated/src/main/java/de/danoeh/antennapod/opinionated app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java
grep -n "OpinionatedBootstrap\|OpinionatedUi" app/src/main/java/de/danoeh/antennapod/PodcastApp.java app/src/main/java/de/danoeh/antennapod/activity/MainActivity.java app/src/main/java/de/danoeh/antennapod/ui/screen/AddFeedFragment.java app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/PlaybackPreferencesFragment.java
grep -n "addInterceptor\|addSearchProvider\|QueueContinuationRegistry" net/common/src/main/java/de/danoeh/antennapod/net/common/AntennapodHttpClient.java net/discovery/src/main/java/de/danoeh/antennapod/net/discovery/PodcastSearcherRegistry.java playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java
test -f playback/base/src/main/java/de/danoeh/antennapod/playback/base/QueueContinuationRegistry.java
grep -n "opinionated_" opinionated/src/main/res/values/strings.xml
! grep -RIn "Xiaoyuzhou\|Ximalaya\|opinionated" net/common/src/main net/discovery/src/main playback/service/src/main
grep -n "opinionatedSuffix\|opinionatedSemver\|applicationIdSuffix" app/build.gradle common.gradle
grep -n "opinionatedRelease\|opinionatedDebug" ui/common/build.gradle
test -d ui/common/src/opinionatedRelease/res && test -d ui/common/src/opinionatedDebug/res
grep -n "de.danoeh.antennapod.opinionated" scripts/adb-wireless.sh scripts/transfer_debug_to_release.py scripts/transfer_downloads_to_debug.py
test -f opinionated/build.gradle && test -d opinionated/src/main/java/de/danoeh/antennapod/opinionated
test -f opinionated/src/main/assets/opinionated-release-notes.json
test -f .agent/README.md && test -d .agent/skills
test -f NOTICE && test -f opinionated-version.txt && test -f .github/workflows/release-opinionated.yml
```

Expected results:

- `MainPreferencesFragment.java` has no `packageHash` / `PREF_CATEGORY_PROJECT` warning logic, and delegates fork links/fragments to `OpinionatedUi`.
- Fork repository links live in `:opinionated`; upstream `AboutFragment.java`, `BugReportFragment.java`, `preferences_about.xml`, and `ui/i18n` remain upstream.
- The app bootstrap, `MainActivity`, AddFeed, MainPreferences, and PlaybackPreferences still call the pack hooks.
- Upstream net/discovery/playback seam files contain only generic registration/continuation APIs and no fork names; `QueueContinuationRegistry` still exists.
- Fork-only strings remain in `opinionated/src/main/res/values/strings.xml` with `opinionated_` names.
- `app/build.gradle` and `common.gradle` still handle `-PopinionatedSuffix=true`, `.opinionated`, and `opinionatedSemver`; `ui/common/build.gradle` still switches to the opinionated release/debug icon resources, and both resource directories still exist.
- The three scripts still reference `de.danoeh.antennapod.opinionated`.
- The `:opinionated` module, release-notes asset, `.agent` skills, `NOTICE`, `opinionated-version.txt`, and the release workflow still exist, and the release workflow does not auto-bump the version.

Then verify the merge builds and tests:

```sh
./gradlew --console=plain :opinionated:testPlayDebugUnitTest
./gradlew --console=plain :app:assemblePlayDebug -PopinionatedSuffix=true
```

For a release build, also verify APK metadata:

```sh
aapt2 dump badging app/build/outputs/apk/play/release/app-play-release.apk | grep -E "^package:|application-label:"
```

Expected: package `de.danoeh.antennapod.opinionated`, label `AntennaPod Opinionated`, versionName `<semver>+upstream.<upstream version>`.
