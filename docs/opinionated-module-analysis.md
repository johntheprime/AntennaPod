# Opinionated Module Analysis

Status: implemented. Fork features now live in the `:opinionated` Android library module; this document retains the design rationale and records the implemented seams.

## 1. Goal

Collect all fork-specific features into one Android library module `:opinionated` at the repository root, alongside `:app`, `:model`, `:net`, `:ui`, etc., so that:

- fork features are implemented, tested, and owned in one place,
- future fork features default to the pack instead of editing upstream files,
- syncing `upstream/develop` produces fewer and simpler conflicts,
- upstream modules never depend on fork code.

## 2. Conclusion

A `:opinionated` Android library module is feasible and is the recommended architecture.

It cannot reach zero upstream changes: some fork behavior must run inside existing upstream classes and services (`MainActivity`, `AntennapodHttpClient`, `PodcastSearcherRegistry`, `Media3PlaybackService`, preference screens). Those need small generic hook points or one-line app bootstrap calls.

Expected outcome:

- fork code and tests move into `:opinionated`,
- upstream-modified files drop from about 21 to roughly 8–11 small integration seams,
- upstream modules never import or depend on `:opinionated`,
- the Android application depends on `:opinionated` and initializes it once.

## 3. Current coupling baseline

As of this analysis, the fork has 21 modified upstream files (excluding `AGENTS.md` and `README.md`) plus 26 fork-only files.

| Area | Upstream files currently modified |
| --- | --- |
| Build/config | `.gitignore`, `app/build.gradle`, `common.gradle`, `gradle/libs.versions.toml` |
| App entry/UI | `MainActivity.java`, `AddFeedFragment.java`, `addfeed.xml`, `MainPreferencesFragment.java`, `PlaybackPreferencesFragment.java` |
| Net | `AntennapodHttpClient.java`, `PodcastSearcherRegistry.java`, `net/discovery/build.gradle` |
| Playback | `Media3PlaybackService.java`, `PlaybackController.java` |
| Preferences | `UserPreferences.java` |
| UI preferences/i18n | `ui/i18n/.../strings.xml`, `AboutFragment.java`, `BugReportFragment.java`, `arrays.xml`, `preferences_about.xml`, `preferences_playback.xml` |

Fork-only files include Xiaoyuzhou/Ximalaya generators, interceptors, searchers and tests; documentation; release/build scripts; workflow; and `NOTICE`.

## 4. Module shape

```text
:app
  └── implementation project(':opinionated')
:opinionated
  ├── :model
  ├── :net:common
  ├── :net:discovery
  ├── :storage:database / :storage:preferences
  ├── :playback:base / :playback:service
  ├── :ui:common / :ui:preferences / :ui:i18n
  └── other existing modules as needed
```

Implemented directory layout:

```text
opinionated/
  build.gradle                 # com.android.library, common.gradle + playFlavor.gradle
  src/main/AndroidManifest.xml
  src/main/java/de/danoeh/antennapod/opinionated/
    OpinionatedBootstrap.java
    autoplay/AutoPlayOnLaunchController.java
    autoplay/AutoPlayPreferences.java
    feeds/xiaoyuzhou/...
    feeds/ximalaya/...
    ui/AddFeedWebsiteAction.java
    ui/OpinionatedAboutFragment.java
    ui/OpinionatedBugReportFragment.java
    ui/OpinionatedPlaybackPreferences.java
    ui/OpinionatedUi.java
  src/main/res/layout/opinionated_add_feed_website_url.xml
  src/main/res/values/strings.xml
  src/test/java/de/danoeh/antennapod/opinionated/...
```

Namespace: `de.danoeh.antennapod.opinionated`.

Rules:

- `:opinionated` may depend on upstream library modules.
- Upstream modules (`:net:common`, `:net:discovery`, `:playback:*`, `:storage:*`, `:ui:*`, etc.) must never depend on `:opinionated`; otherwise Gradle cycles and fork coupling return.
- `:app` is the integration layer: it depends on `:opinionated` and calls the pack at startup.
- Upstream modules expose only generic extension points, not fork-specific names.

## 5. Feature migration mapping

### 5.1 Xiaoyuzhou/Ximalaya URL support

Moved directly into `:opinionated`:

- `XiaoyuzhouFeedGenerator`, `XiaoyuzhouFeedInterceptor`
- `XimalayaFeedGenerator`, `XimalayaFeedInterceptor`
- `XiaoyuzhouPodcastSearcher`, `XimalayaPodcastSearcher`
- corresponding unit tests
- any fork-only resources/strings

Implemented generic upstream seams:

- `AntennapodHttpClient.addInterceptor(Interceptor)`: registers extra OkHttp interceptors; no fork class names in `net/common`.
- `PodcastSearcherRegistry.addSearchProvider(PodcastSearcher, float)`: registers extra `PodcastSearcher` providers; no fork class names in `net/discovery`.
- `:opinionated` registers interceptors and searchers from `OpinionatedBootstrap.initialize()`.
- `AddFeedFragment`: one hook calls `OpinionatedUi.addFeedActions(this, viewBinding.searchPodcastIndexButton)`; the pack owns the button view and URL dialog flow. `addfeed.xml` and `ui/i18n` strings are back to upstream.

### 5.2 Auto-play on launch

Moved into `:opinionated`:

- `AutoPlayPreferences`: uses the default SharedPreferences with existing keys `prefAutoPlayOnLaunch` and `prefAutoPlayVolume` (default `50`) to preserve user settings.
- `AutoPlayOnLaunchController`: process foreground/background observer, per-activity lifecycle callbacks, and media controller binding/volume adjustment/resume/queue fallback behavior.
- `OpinionatedPlaybackPreferences`: adds the auto-play switch and dependent volume list preference programmatically.
- Queue wrap-around provider registered by `OpinionatedBootstrap`.

Implemented seams:

- `PodcastApp`: one call `OpinionatedBootstrap.initialize(this, MainActivity.class, SplashActivity.class)` before `ClientConfigurator.initialize(this)`. The pack registers lifecycle callbacks, HTTP/search providers, and the queue continuation provider; it receives activity class tokens from `:app` and does not import app classes.
- `MainActivity`: hooks in `onStart()` (`OpinionatedBootstrap.onMainActivityStarted(this)`) and `restartActivity()` (`OpinionatedBootstrap.onMainActivityRestarting()`) for auto-play trigger/suppression.
- `PlaybackPreferencesFragment`: one hook `OpinionatedUi.addPlaybackPreferences(this)`; changes to `preferences_playback.xml`, `arrays.xml`, and `UserPreferences.java` were removed.
- `:playback:base` `QueueContinuationRegistry`: generic provider registry with no-op default.
- `Media3PlaybackService`: after `PlayableUtils.updateDatabaseAfterPlayback(...)` and upstream next-item lookup, asks `QueueContinuationRegistry.getNextItem(item)` when there is no next item. Upstream cleanup is retained; follow-queue wrap-around policy lives in the pack provider.
- `PlaybackController`: upstream file reverted; the pack binds directly to `Media3PlaybackService` with Media3's `MediaController` builder.

### 5.3 GPL compliance and spin-off UI

Moved to `:opinionated`:

- `OpinionatedAboutFragment extends AboutFragment` adds the fork entry programmatically.
- `OpinionatedBugReportFragment extends BugReportFragment` finds views by root-view IDs to set fork text, hide the forum button, and point GitHub to the fork.
- `OpinionatedUi` provides `createAboutFragment()`, `createBugReportFragment()`, and `configureMainPreferences(fragment)`.
- `MainPreferencesFragment` opens the pack fragments instead of upstream `AboutFragment`/`BugReportFragment`; project documentation/contribute URLs and the hidden forum entry are configured through the pack helper.
- Fork-only strings moved to `opinionated/src/main/res/values/strings.xml` with `opinionated_` names; `ui/i18n` is back to upstream. `AGENTS.md` now states that upstream/shared strings live in `ui/i18n` and fork-only strings live in `:opinionated`.

Upstream file that remains intentionally different:

- `MainPreferencesFragment.java`: upstream's unofficial-package hash check and red GPL warning must be removed for the `.opinionated` package. Upstream itself asks spin-offs to remove those lines. Keep that removal; delegate the fork links/fragment choices to `OpinionatedUi`.

### 5.4 Build, release, and repo tooling

These are not Android library code and should stay at the repository root:

- `scripts/adb-wireless.sh` and other scripts,
- `.github/workflows/release-opinionated.yml`,
- `opinionated-version.txt`,
- `NOTICE`, `docs/`, `AGENTS.md`, `README.md`.

Gradle app configuration must remain applied to `:app`:

- `applicationIdSuffix ".opinionated"`,
- provider authority override,
- app label (`common.gradle` or app-side), versionName with opinionated SemVer.

Optional cleanup: extract the fork Gradle glue into `opinionated/app-integration.gradle` and apply one line from `app/build.gradle`. The module itself cannot configure another module's application ID/version.

## 6. Upstream seams summary

| File | Minimal upstream change | Pack implementation |
| --- | --- | --- |
| `settings.gradle` | `include ':opinionated'` | Module definition |
| `app/build.gradle` | Depend on `:opinionated`; apply fork Gradle glue | Gradle integration glue |
| `common.gradle` | App label selection, or move to app glue | — |
| `PodcastApp` | One bootstrap call before `ClientConfigurator.initialize` | Lifecycle registration, HTTP/search/queue providers |
| `MainActivity` | Auto-play trigger/suppression hooks | `OpinionatedBootstrap` delegating to auto-play controller |
| `AddFeedFragment` | One hook to add website URL action | `OpinionatedUi.addFeedActions` + pack view/dialog |
| `PlaybackPreferencesFragment` | One hook to add preferences | `OpinionatedPlaybackPreferences` category/entries/listeners |
| `MainPreferencesFragment` | Remove upstream unofficial-build warning; delegate fork links/fragments | `OpinionatedUi` compliance helper and custom fragments |
| `AntennapodHttpClient` | Generic `addInterceptor(Interceptor)` API | Xiaoyuzhou/Ximalaya interceptors |
| `PodcastSearcherRegistry` | Generic `addSearchProvider(PodcastSearcher, float)` API | Xiaoyuzhou/Ximalaya searchers |
| `playback:base/QueueContinuationRegistry` | New generic provider registry | Registers follow-queue wrap-around provider |
| `Media3PlaybackService` | Generic queue-continuation hook after upstream lookup | Follow-queue wrap-around policy |

## 7. Alternatives considered

- **Flavor source sets (`app/src/opinionated/java`, `res`)**:
  - Pros: no new Gradle module; resources can override.
  - Cons: replacing upstream classes means duplicating whole files/classes; upstream changes silently drift; not a reusable pack; easy to break merges. Not recommended.
- **Reflection / `ServiceLoader` discovery**:
  - Pros: no explicit registration calls.
  - Cons: R8/ProGuard keep rules, harder debugging, brittle class names; Android packaging of service descriptors needs care. Explicit bootstrap + generic registration APIs are simpler.
- **Pure Java library**:
  - Not sufficient: fork UI/resources and Android lifecycle behavior require an Android library.
- **Split before needed**:
  - One `:opinionated` module is enough initially. A later `:opinionated:core` split can separate pure feed logic if desired; premature splitting adds ceremony.

## 8. Risks and mitigations

- **Subclassing upstream fragments can be brittle**: `AboutFragment` is straightforward; `BugReportFragment` relies on view IDs from upstream layouts. Mitigate with a sync checklist check and fallback to small upstream hook if upstream changes layout IDs.
- **Generic hook creep**: keep upstream hooks generic and minimal; no fork names or fork logic in upstream modules. Document each seam in `docs/opinionated-upstream-sync.md`.
- **Resource merging**: Android library resources merge into the app; use unique names and `de.danoeh.antennapod.opinionated` namespace. Verify `free` and `play` variants.
- **Bootstrap timing**: `OpinionatedBootstrap.initialize(...)` runs in `PodcastApp.onCreate()` before `ClientConfigurator.initialize()`, before HTTP/search use. Registering providers there is safe.
- **ProGuard/R8**: direct references from app/fragments/registrations are R8-safe; avoid reflection.
- **Tests/quality**: the module applies `common.gradle` (Java 21, `-Werror`, checkstyle/spotbugs/lint) and `playFlavor.gradle`; fork unit tests live in `:opinionated`.
- **Strings rule conflict**: resolved by moving fork-only strings into `:opinionated` and updating `AGENTS.md` and docs.
- **GPL**: pack remains GPL-3.0; `NOTICE` and fork links stay; do not restore upstream's unofficial-package warning in `MainPreferencesFragment`.

## 9. Migration steps completed

1. Created `:opinionated` module and bootstrap; moved Xiaoyuzhou/Ximalaya code/tests; added generic HTTP interceptor and searcher registration APIs; added AddFeed hook.
2. Moved auto-play logic/preferences/observer; reverted `UserPreferences`, `PlaybackController`, and playback preference resource changes; added the `QueueContinuationRegistry` playback seam.
3. Moved compliance UI fragments/strings; reduced `ui/preferences` and `ui/i18n` diffs; kept only the upstream-required warning removal in `MainPreferencesFragment`.
4. Updated `docs/opinionated-upstream-sync.md`, `AGENTS.md`, architecture docs, and release/CI checks for the new module.
5. Added pack unit tests (`AutoPlayPreferencesTest`, `OpinionatedUiTest`) and verified build, tests, and static analysis.

## 10. Acceptance criteria

- [x] `:opinionated` builds and its tests pass (`:opinionated:testPlayDebugUnitTest`).
- [x] No upstream module depends on `:opinionated`.
- [x] Fork features work with existing settings keys/data preserved (`AutoPlayPreferencesTest`).
- [x] Upstream diff for fork features is reduced to documented seams plus build/release glue.
- [x] `docs/opinionated-upstream-sync.md` records the new module seams.
- [x] Release APK package, label, provider authority, and versionName remain unchanged (verified with `aapt2 dump badging`).
