# Upstream Sync and Fork Divergence Record

Purpose: preserve opinionated fork changes when merging `upstream/develop` into `opinionated`.

## Sync rules

1. Sync according to `AGENTS.md`: fast-forward `develop` to `upstream/develop`, then merge `develop` into `opinionated` with `--no-ff`.
2. Resolve conflicts manually. Never use `git checkout --theirs` or `git checkout --ours` for the files listed below. Keep upstream changes and re-apply the fork-specific additions.
3. Do not delete or replace fork-only files during conflict resolution.
4. Run the post-sync checklist below before committing the merge.

## Fork-only paths (must never be removed or overwritten)

- `.github/workflows/release-opinionated.yml`
- `opinionated-version.txt`
- `NOTICE`
- `AGENTS.md`, `README.md`
- `docs/opinionated-architecture-en.md`, `docs/opinionated-architecture-zh.md`, `docs/opinionated-upstream-sync.md`
- `FEATURE_FIXES.md`, `FINDINGS.md`
- `ui/common/src/opinionatedRelease/res/` (orange release launcher icon backgrounds and legacy icons)
- `ui/common/src/opinionatedDebug/res/` (purple debug launcher icon backgrounds and legacy icons)
- `scripts/adb-wireless.sh`, `scripts/add_downloaded_episodes_to_queue.py`, `scripts/build-opinionated-release.sh`, `scripts/build-opinionated.sh`, `scripts/generate-keystore.sh`, `scripts/sync-release-secrets.sh`, `scripts/transfer_debug_to_release.py`, `scripts/transfer_downloads_to_debug.py`
- Xiaoyuzhou/Ximalaya sources and tests:
  - `net/common/src/main/java/de/danoeh/antennapod/net/common/XiaoyuzhouFeedGenerator.java`
  - `net/common/src/main/java/de/danoeh/antennapod/net/common/XiaoyuzhouFeedInterceptor.java`
  - `net/common/src/main/java/de/danoeh/antennapod/net/common/XimalayaFeedGenerator.java`
  - `net/common/src/main/java/de/danoeh/antennapod/net/common/XimalayaFeedInterceptor.java`
  - `net/common/src/test/java/de/danoeh/antennapod/net/common/XiaoyuzhouFeedGeneratorTest.java`
  - `net/common/src/test/java/de/danoeh/antennapod/net/common/XimalayaFeedGeneratorTest.java`
  - `net/discovery/src/main/java/de/danoeh/antennapod/net/discovery/XiaoyuzhouPodcastSearcher.java`
  - `net/discovery/src/main/java/de/danoeh/antennapod/net/discovery/XimalayaPodcastSearcher.java`
  - `net/discovery/src/test/java/de/danoeh/antennapod/net/discovery/XiaoyuzhouPodcastSearcherTest.java`
  - `net/discovery/src/test/java/de/danoeh/antennapod/net/discovery/XimalayaPodcastSearcherTest.java`

## Upstream files with intentional fork changes

### GPL compliance and spin-off UI

| File | Fork change to preserve |
| --- | --- |
| `NOTICE` | GPL modification, copyright, and corresponding-source notice. |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java` | Remove upstream's package-hash check and red unofficial-package GPL warning. Keep the Project category visible. Point Documentation to `https://github.com/johntheprime/AntennaPod#readme` and Contribute to `https://github.com/johntheprime/AntennaPod`; hide the upstream forum entry. Do not restore the `PREF_CATEGORY_PROJECT` warning branch. |
| `ui/preferences/src/main/java/de/danoeh/antennapod/ui/preferences/screen/about/AboutFragment.java` | Handle `about_opinionated` click by opening `https://github.com/johntheprime/AntennaPod`. |
| `ui/preferences/src/main/res/xml/preferences_about.xml` | Keep the `about_opinionated` preference using `@string/opinionated_about_title` and `@string/opinionated_about_summary`. |
| `ui/preferences/src/main/java/de/danoeh/antennapod/ui/preferences/screen/bugreport/BugReportFragment.java` | Set `userMessageLabel` to `@string/report_bug_message_opinionated`; hide `openForumButton`; point `openGithubButton` to `https://github.com/johntheprime/AntennaPod/issues`. |
| `ui/i18n/src/main/res/values/strings.xml` | Keep `report_bug_message_opinionated`, `opinionated_about_title`, and `opinionated_about_summary`. |

### Package ID, versioning, and release

| File | Fork change to preserve |
| --- | --- |
| `app/build.gradle` | Read `opinionated-version.txt` via `opinionatedSemver`; with `-PopinionatedSuffix=true`, set release `applicationIdSuffix ".opinionated"`, provider authority `de.danoeh.antennapod.opinionated.provider`, and versionName `<semver>+upstream.<upstream version>`. Keep `libs.androidx.lifecycle.process` dependency used by auto-play. |
| `common.gradle` | With `-PopinionatedSuffix=true`, set app names `AntennaPod Opinionated` and `AntennaPod Opinionated Debug`. |
| `ui/common/build.gradle` | With `-PopinionatedSuffix=true`, add `src/opinionatedRelease/res` to release (orange icon) and replace debug res dirs with `src/opinionatedDebug/res` (purple icon instead of upstream's debug ray icon). Keep main adaptive foreground/monochrome. |
| `.github/workflows/release-opinionated.yml` | CI bumps patch in `opinionated-version.txt`, commits with `[skip ci]`, builds signed free/play release APKs with `-PopinionatedSuffix=true`, and publishes `opinionated-v<semver>`. |
| `opinionated-version.txt` | Independent SemVer source of truth; CI auto-bumps the patch on release. |
| `.gitignore` | Ignore `release-keystore.jks`. |
| `scripts/adb-wireless.sh` | Release package is `de.danoeh.antennapod.opinionated`; debug package remains `de.danoeh.antennapod.debug`. |
| `scripts/transfer_debug_to_release.py`, `scripts/transfer_downloads_to_debug.py` | Transfer target package is `de.danoeh.antennapod.opinionated`. |

### Auto-play on launch

| File | Fork change to preserve |
| --- | --- |
| `app/src/main/java/de/danoeh/antennapod/activity/MainActivity.java` | Auto-play on launch logic using `ProcessLifecycleOwner`. |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/PlaybackPreferencesFragment.java` | Auto-play switch and volume preference handlers. |
| `ui/preferences/src/main/res/xml/preferences_playback.xml` | `pref_app_start_category`, auto-play switch, and volume list preference. |
| `ui/preferences/src/main/res/values/arrays.xml` | `auto_play_volume_values`. |
| `storage/preferences/src/main/java/de/danoeh/antennapod/storage/preferences/UserPreferences.java` | `PREF_AUTO_PLAY_ON_LAUNCH`, `PREF_AUTO_PLAY_VOLUME`, `isAutoPlayOnLaunch()`, `getAutoPlayVolume()`. |
| `playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java`, `playback/service/src/main/java/de/danoeh/antennapod/playback/service/PlaybackController.java` | Auto-play playback/volume integration. |
| `gradle/libs.versions.toml` | `androidx-lifecycle-process` entry. |
| `ui/i18n/src/main/res/values/strings.xml` | Auto-play strings: `pref_app_start_category`, `pref_auto_play_on_launch_title`, `pref_auto_play_on_launch_sum`, `pref_auto_play_volume_title`, `pref_auto_play_volume_sum`, `pref_auto_play_volume_percent`. |

### Xiaoyuzhou/Ximalaya URL subscription support

| File | Fork change to preserve |
| --- | --- |
| `app/src/main/java/de/danoeh/antennapod/ui/screen/AddFeedFragment.java` | Add website URL entry flow (`addWebsiteUrlButton`, `showAddViaUrlDialog(titleRes, hintRes)`). |
| `app/src/main/res/layout/addfeed.xml` | `addWebsiteUrlButton` entry. |
| `net/common/src/main/java/de/danoeh/antennapod/net/common/AntennapodHttpClient.java` | Register `XiaoyuzhouFeedInterceptor` and `XimalayaFeedInterceptor`. |
| `net/discovery/src/main/java/de/danoeh/antennapod/net/discovery/PodcastSearcherRegistry.java` | Register `XiaoyuzhouPodcastSearcher` and `XimalayaPodcastSearcher`. |
| `net/discovery/build.gradle` | `testImplementation libs.junit` for fork searcher tests. |
| `ui/i18n/src/main/res/values/strings.xml` | `add_podcast_by_website_url`, `website_address`. |

## Post-sync checklist

Run from the repo root after resolving the merge and before committing:

```sh
git diff --name-status upstream/develop...HEAD
grep -n "packageHash\|PREF_CATEGORY_PROJECT" app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java
grep -n "johntheprime" app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/MainPreferencesFragment.java ui/preferences/src/main/java/de/danoeh/antennapod/ui/preferences/screen/about/AboutFragment.java ui/preferences/src/main/java/de/danoeh/antennapod/ui/preferences/screen/bugreport/BugReportFragment.java
grep -n "about_opinionated" ui/preferences/src/main/res/xml/preferences_about.xml
grep -n "report_bug_message_opinionated\|opinionated_about_title\|opinionated_about_summary" ui/i18n/src/main/res/values/strings.xml
grep -n "opinionatedSuffix\|opinionatedSemver\|applicationIdSuffix" app/build.gradle common.gradle
grep -n "opinionatedRelease\|opinionatedDebug" ui/common/build.gradle
test -d ui/common/src/opinionatedRelease/res && test -d ui/common/src/opinionatedDebug/res
grep -n "de.danoeh.antennapod.opinionated" scripts/adb-wireless.sh scripts/transfer_debug_to_release.py scripts/transfer_downloads_to_debug.py
test -f NOTICE && test -f opinionated-version.txt && test -f .github/workflows/release-opinionated.yml
```

Expected results:

- `MainPreferencesFragment.java` has no `packageHash` / `PREF_CATEGORY_PROJECT` warning logic, and still links to `johntheprime`.
- `AboutFragment.java` / `BugReportFragment.java` still point to the fork, and `preferences_about.xml` still has `about_opinionated`.
- All three fork compliance strings remain in `strings.xml`.
- `app/build.gradle` and `common.gradle` still handle `-PopinionatedSuffix=true`, `.opinionated`, and `opinionatedSemver`; `ui/common/build.gradle` still switches to the opinionated release/debug icon resources, and both resource directories still exist.
- The three scripts still reference `de.danoeh.antennapod.opinionated`.
- `NOTICE`, `opinionated-version.txt`, and the release workflow still exist.

Then verify the merge builds and tests:

```sh
./gradlew --console=plain :app:assemblePlayDebug -PopinionatedSuffix=true
./gradlew --console=plain testDebugUnitTest
```

For a release build, also verify APK metadata:

```sh
aapt2 dump badging app/build/outputs/apk/play/release/app-play-release.apk | grep -E "^package:|application-label:"
```

Expected: package `de.danoeh.antennapod.opinionated`, label `AntennaPod Opinionated`, versionName `<semver>+upstream.<upstream version>`.
