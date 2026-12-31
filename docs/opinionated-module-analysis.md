# Opinionated Module Analysis

Status: design/exploration record; not implemented yet.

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

## 4. Proposed module shape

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

Proposed directory layout:

```text
opinionated/
  build.gradle                 # com.android.library, common.gradle + playFlavor.gradle
  src/main/java/de/danoeh/antennapod/opinionated/
    OpinionatedBootstrap.java
    autoplay/...
    feeds/xiaoyuzhou/...
    feeds/ximalaya/...
    discovery/...
    ui/...
  src/main/res/...             # fork-only layouts/preferences/strings if moved there
  src/test/java/...
```

Namespace: `de.danoeh.antennapod.opinionated`.

Rules:

- `:opinionated` may depend on upstream library modules.
- Upstream modules (`:net:common`, `:net:discovery`, `:playback:*`, `:storage:*`, `:ui:*`, etc.) must never depend on `:opinionated`; otherwise Gradle cycles and fork coupling return.
- `:app` is the integration layer: it depends on `:opinionated` and calls the pack at startup.
- Upstream modules expose only generic extension points, not fork-specific names.

## 5. Feature migration mapping

### 5.1 Xiaoyuzhou/Ximalaya URL support

Moves directly into `:opinionated`:

- `XiaoyuzhouFeedGenerator`, `XiaoyuzhouFeedInterceptor`
- `XimalayaFeedGenerator`, `XimalayaFeedInterceptor`
- `XiaoyuzhouPodcastSearcher`, `XimalayaPodcastSearcher`
- corresponding unit tests
- any fork-only resources/strings

Required generic upstream seams:

- `AntennapodHttpClient`: add a generic extension/registration API for extra OkHttp interceptors; no fork class names in `net/common`.
- `PodcastSearcherRegistry`: add a generic registration API for extra `PodcastSearcher` providers; no fork class names in `net/discovery`.
- `:opinionated` registers interceptors and searchers from `OpinionatedBootstrap.initialize()`.
- `AddFeedFragment`: one hook asks the pack to add the website URL action; pack owns the button view and URL dialog flow. `addfeed.xml` and string changes can be removed from `:app`.

This removes upstream diffs from `AntennapodHttpClient.java`, `PodcastSearcherRegistry.java`, `net/discovery/build.gradle`, `AddFeedFragment.java`, and `addfeed.xml`, keeping only generic APIs and one app hook.

### 5.2 Auto-play on launch

Moves into `:opinionated`:

- auto-play setting keys and preference access (can use the same default SharedPreferences keys to preserve existing user settings),
- process foreground/background observer and per-activity lifecycle callback logic,
- media controller binding/volume adjustment/resume/queue fallback behavior,
- queue wrap-around policy if implemented through a playback extension point.

Required seams:

- `PodcastApp` or `ClientConfigurator`: one call `OpinionatedBootstrap.initialize(this)`. Pack registers lifecycle callbacks and playback extensions. Pass `MainActivity`/`SplashActivity` class tokens from `:app` for foreground detection; pack cannot import app classes.
- `MainActivity`: small hook in `onStart()` and `restartActivity()` for auto-play trigger/suppression.
- `PlaybackPreferencesFragment`: one hook to let pack add its preference category and listeners programmatically; removes changes to `preferences_playback.xml`, `arrays.xml`, `UserPreferences.java`.
- `Media3PlaybackService`: add a generic queue-continuation extension point (for example an interface in `:playback:base` with a default no-op), implemented and registered by the pack. Avoid a generic hook if upstream changes nearby make it too invasive; keep the small service diff if that is safer.
- `PlaybackController`: module can bind to `Media3PlaybackService` itself (it depends on `playback:service`) or use a generic overload; upstream `PlaybackController.java` diff can be reverted.

### 5.3 GPL compliance and spin-off UI

Mostly movable:

- `:opinionated` provides `OpinionatedAboutFragment extends AboutFragment` and adds the fork entry programmatically.
- `:opinionated` provides `OpinionatedBugReportFragment extends BugReportFragment`, finds views by root-view IDs to set fork text, hide the forum button, and point GitHub to the fork.
- `MainPreferencesFragment` opens the pack fragment classes instead of upstream `AboutFragment`/`BugReportFragment`; project documentation/contribute URLs and hidden forum entry are configured through a pack helper.
- `preferences_about.xml` upstream change can be eliminated.
- Fork strings can move to `:opinionated` resources.

Upstream file that remains intentionally different:

- `MainPreferencesFragment.java`: upstream's unofficial-package hash check and red GPL warning must be removed for the `.opinionated` package. Upstream itself asks spin-offs to remove those lines. Keep that removal; delegate the fork links/fragment choices to the pack helper.

Open decision: if fork-only English strings move to `:opinionated/src/main/res/values/strings.xml`, update the `AGENTS.md` rule "all strings live in `ui/i18n`" to say upstream/shared strings live in `ui/i18n`, fork-only strings live in `:opinionated`. Otherwise keep those few strings in `ui/i18n` and accept one remaining upstream diff.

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
| `app/build.gradle` | Depend on `:opinionated`; apply fork Gradle glue | Gradle integration script |
| `common.gradle` | App label selection, or move to app glue | — |
| `PodcastApp` / `ClientConfigurator` | One bootstrap call | Lifecycle registration, HTTP/search/playback providers |
| `MainActivity` | Auto-play trigger/suppression hooks | Auto-play controller/observers |
| `AddFeedFragment` | One hook to add website URL action | View + dialog behavior |
| `PlaybackPreferencesFragment` | One hook to add preferences | Preference category, entries, listeners |
| `MainPreferencesFragment` | Remove upstream unofficial-build warning; delegate fork links/fragments | Compliance helper, custom fragments |
| `AntennapodHttpClient` | Generic interceptor registration API | Xiaoyuzhou/Ximalaya interceptors |
| `PodcastSearcherRegistry` | Generic searcher registration API | Xiaoyuzhou/Ximalaya searchers |
| `Media3PlaybackService` | Generic queue-continuation hook | Follow-queue wrap-around policy |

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
- **Bootstrap timing**: `ClientConfigurator.initialize()` runs during `Application.onCreate()`, before HTTP/search use. Registering providers there is safe.
- **ProGuard/R8**: direct references from app/fragments/registrations are R8-safe; avoid reflection.
- **Tests/quality**: new module applies `common.gradle` (Java 21, `-Werror`, checkstyle/spotbugs/lint) and `playFlavor.gradle`; move fork unit tests into `:opinionated`. Existing instrumentation test `AboutFragmentTest` may need updates when switching fragment classes.
- **Strings rule conflict**: moving fork-only strings out of `ui/i18n` requires updating `AGENTS.md` and docs.
- **GPL**: pack remains GPL-3.0; `NOTICE` and fork links stay; do not restore upstream's unofficial-package warning in `MainPreferencesFragment`.

## 9. Suggested phased migration

1. Create `:opinionated` module and bootstrap; move Xiaoyuzhou/Ximalaya code/tests; add generic HTTP interceptor and searcher registration APIs; add AddFeed hook.
2. Move auto-play logic/preferences/observer; revert `UserPreferences`, `PlaybackController`, and playback preference resource changes; add minimal playback hook if needed.
3. Move compliance UI fragments/strings; reduce `ui/preferences` diffs; keep only the upstream-required warning removal in `MainPreferencesFragment`.
4. Update `docs/opinionated-upstream-sync.md`, `AGENTS.md`, architecture docs, and release/CI checks for the new module.
5. Run full build/tests and verify UI on emulator/device.

## 10. Acceptance criteria

- `:opinionated` builds and its tests pass.
- No upstream module depends on `:opinionated`.
- Fork features work with existing settings keys/data preserved.
- Upstream diff for fork features is reduced to documented seams plus build/release glue.
- `docs/opinionated-upstream-sync.md` records the new module seams.
- Release APK package, label, provider authority, and versionName remain unchanged.
