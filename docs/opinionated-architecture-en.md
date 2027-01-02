# AntennaPod Opinionated Fork — Development & Architecture Notes

## 1. Project purpose and fork strategy

AntennaPod is an open-source Android podcast manager written mainly in Java (with Kotlin for the Wear OS companion). The fork adds a small set of opinionated features on top of upstream AntennaPod while keeping the changes isolated enough that upstream `develop` can still be merged regularly.

Branch strategy:

- `opinionated` is the fork's default branch on GitHub, the integration branch for custom features, and the release branch.
- `develop` is a mirror of `upstream/develop` (`AntennaPod/AntennaPod`). It is only fast-forwarded from upstream and never receives custom commits.
- Feature work happens on independent branches based on `opinionated`. Feature branches merge back into `opinionated`.
- Upstream synchronization is a two-step flow: fast-forward `develop` from `upstream/develop` and push the mirror, then merge `upstream/develop` into `opinionated` with a merge commit. Conflicts are resolved immediately and the result must compile.
- To minimize future merge conflicts: change upstream files only when necessary, do not reorder/reformat upstream code, keep custom behavior opt-in, and place fork-only documentation in new files (this file, `FEATURE_FIXES.md`, `FINDINGS.md`). `AGENTS.md` and `README.md` are intentional fork-specific edits.
- Evolving development skills live under `.agent/` with the index at `.agent/README.md`; update affected skills when code, architecture, workflows, or scripts change.

## 2. Module architecture

The project is a Gradle multi-module Android app (`settings.gradle`), split by responsibility. Most modules are pure Java libraries; `:app` is the Android application module. Fork-specific feature code lives in the root `:opinionated` Android library module.

- **`:app`**: Application entry point and integration layer.
  - `PodcastApp` initializes crash handling, RxJava error handling, EventBus, dynamic colors, `OpinionatedBootstrap` (before `ClientConfigurator`), `ClientConfigurator`, and preference upgrades.
  - `ClientConfigurator` initializes singletons and binds service interfaces to implementations: databases, preferences, download service, feed update manager, auto-download manager, synchronization queue, HTTP client, SSL provider, notifications.
  - `MainActivity` hosts the main navigation (drawer/bottom navigation), fragments, and the mini player bottom sheet. Screens live under `ui/screen/*`; action buttons live under `actionbutton`.
  - Product flavors are `free` and `play`. `play` adds Chromecast and Wear OS dependencies; `free` uses no-op stubs.
  - `common.gradle` and `playFlavor.gradle` hold shared Android configuration and flavors. Our `-PopinionatedSuffix=true` property overrides `resValue app_name` to `AntennaPod Opinionated` (release) and `AntennaPod Opinionated Debug` (debug).
- **`:opinionated`**: Fork feature pack (Android library, namespace `de.danoeh.antennapod.opinionated`). Contains `OpinionatedBootstrap`, auto-play (`AutoPlayPreferences`, `AutoPlayVolumeRule`, `AutoPlayOnLaunchController`, `OpinionatedPlaybackPreferences`, `AutoPlayVolumeScheduleDialogFragment`), Xiaoyuzhou/Ximalaya interceptors/generators/searchers and their tests, What's new (`WhatsNew` and `assets/opinionated-release-notes.json`), and fork UI/add-feed helpers (`OpinionatedUi`, `OpinionatedAboutFragment`, `OpinionatedBugReportFragment`, `AddFeedWebsiteAction`). Upstream modules never depend on it; `:app` depends on it and calls the bootstrap once.
- **`:model`**: Plain data objects such as `Feed`, `FeedItem`, `FeedMedia`, `Chapter`, `Playable`. No Android dependencies or business logic.
- **`:event`**: GreenRobot EventBus event POJOs for cross-component communication (player status, download progress, feed updates, sleep timer, etc.).
- **`:net:common`**: Shared OkHttp client (`AntennapodHttpClient`), user-agent/auth/proxy interceptors, network utilities, and a generic `addInterceptor(Interceptor)` extension API used by the fork pack.
- **`:net:discovery`**: Podcast search/discovery providers implementing `PodcastSearcher` (iTunes, fyyd, Podcast Index, etc.) and a generic `addSearchProvider(PodcastSearcher, float)` extension API. The registry aggregates search results and URL lookup.
- **`:net:download:service-interface` / `:net:download:service`**: Download and feed-refresh implementation. Interfaces allow other modules to trigger work without depending on the Worker implementation. Work is scheduled with WorkManager (`EpisodeDownloadWorker`, `FeedUpdateWorker`). Auto-download and cleanup algorithms live under `episode/autodownload`.
- **`:net:ssl`**: Conscrypt/TLS security-provider backports for older Android versions.
- **`:net:sync:*`**: Synchronization abstraction (`SyncProvider`, `SynchronizationQueue`) and backends (gPodder, Nextcloud). `SyncService` coordinates queued local changes and flushes them to the configured backend.
- **`:parser:feed`**: SAX-based RSS/Atom parser producing `:model` objects.
- **`:parser:media`**: Low-level media tag/chapter parser (ID3, Vorbis, etc.).
- **`:parser:transcript`**: SRT/VTT/JSON transcript parsers.
- **`:playback:base` / `:playback:cast` / `:playback:service`**:
  - `PlaybackController` is the UI-facing entry point; it binds a Media3 `MediaController` to the playback service.
  - `Media3PlaybackService` is a Media3 `MediaLibraryService` around ExoPlayer (and optional Cast player). It owns playback state, queue transitions, sleep timer, notification/media session, position saving, playback history, and synchronization of played state.
  - `:playback:cast` wraps the local player in a Cast player in the `play` flavor; `free` provides stubs.
  - `:playback:base` contains shared playback types/adapters such as `MediaItemAdapter`, `PlaybackServiceInterface`, `PlayerStatus`, and the generic `QueueContinuationRegistry` seam.
  - `Media3PlaybackService` asks `QueueContinuationRegistry` for a continuation only when upstream finds no next queue item, preserving upstream queue-end cleanup.
- **`:storage:database`**: Main SQLite database (raw SQLite, not Room). `PodDBAdapter` owns the schema/migrations; `DBReader` performs reads on the caller's thread (callers must stay off the main thread); `DBWriter` serializes writes through a single-thread executor. Tables include `Feeds`, `FeedItems`, `FeedMedia`, `Queue`, `Favorites`, `SimpleChapters`, `DownloadLog`.
- **`:storage:preferences`**: SharedPreferences wrappers (`UserPreferences`, `PlaybackPreferences`, `SleepTimerPreferences`, synchronization settings, usage statistics). These store UI/playback settings, not subscription data.
- **`:storage:importexport`**: OPML and full backup import/export.
- **`:storage:database-maintenance-service`**: Periodic WorkManager maintenance/cleanup tasks.
- **`:system`**: Crash reporting, package/thread/system utilities.
- **`:ui:*`**: UI feature modules:
  - `ui:common` base activities/fragments/views/theme helpers.
  - `ui:i18n` resource-only translations for upstream/shared strings; fork-only strings live in `:opinionated` resources.
  - `ui:preferences` settings UI using `PreferenceFragmentCompat`.
  - `ui:episodes` shared episode list adapters/view holders.
  - `ui:discovery`, `ui:echo`, `ui:statistics`, `ui:widget`, `ui:chapters`, `ui:notifications`, `ui:transcript`, `ui:glide`, `ui:app-start-intent`.
- **`:app-wearos`**: Separate Wear OS app with its own Compose UI and data layer; `:net:sync:wear-interface` contains serializers and shared Wear paths.

## 3. Runtime architecture and data flows

1. **Startup**
   - `PodcastApp.onCreate()` sets crash/RxJava handlers, installs EventBus defaults, applies Material dynamic colors, calls `OpinionatedBootstrap.initialize(...)` before `ClientConfigurator.initialize()`, and upgrades preferences.
   - `MainActivity` renders the drawer/bottom navigation and loads fragment screens. `SplashActivity` handles launch/deep links; `MainActivityStarter` creates intents to open the player or a specific screen.
   - The `ExternalPlayerFragment` mini-player is hosted as a bottom sheet in `MainActivity`; visibility follows playback events.

2. **Subscriptions and feed parsing**
   - `AddFeedFragment` accepts RSS URLs, website URLs, search queries, or OPML import.
   - `OnlineFeedViewActivity` fetches/normalizes a feed URL (using `PodcastSearcherRegistry` URL lookup when needed) and parses it with `:parser:feed` into `Feed`/`FeedItem` models.
   - `DBWriter` inserts feeds/items; EventBus feed events notify lists and `MainActivity` to refresh.
   - Feed refresh runs through `FeedUpdateManagerImpl`/`FeedUpdateWorker`; media downloads run through `EpisodeDownloadWorker`. Downloaded files go to the app external files directory (`/storage/emulated/0/Android/data/<package>/files/media`), and feed cache files go to `.../files/cache`.

3. **Playback**
   - UI calls `PlaybackController.bindToMedia3Service()` to obtain a Media3 `MediaController`.
   - `Media3PlaybackService` loads `FeedMedia` by ID through `MediaItemAdapter`, prepares ExoPlayer, and reacts to player events.
   - Playback position/progress is persisted through `PlaybackPreferences` and `DBWriter`; progress/status changes are broadcast with EventBus (`PlayerStatusEvent`, `PlaybackPositionEvent`, `PlaybackServiceEvent`, speed/sleep events).
   - `PlayableUtils.updateDatabaseAfterPlayback(...)` marks episodes played, updates synchronization queue, removes from queue, handles auto-delete/favorite rules, and writes playback history.
   - Queue order is stored in the `Queue` table. `DBReader.getNextInQueue(item)` drives continuous playback; when upstream finds no next item, `Media3PlaybackService` asks `QueueContinuationRegistry`, whose pack provider implements follow-queue wrap-around to the first remaining queue item. Upstream queue-end cleanup is retained.

4. **Background work and sync**
   - Downloads/feed refresh/maintenance use WorkManager workers, which survive app restarts and respect constraints.
   - Local changes generate entries in `SynchronizationQueue`; `SyncService` drains them to the active gPodder/Nextcloud provider.
   - Wear OS communication uses DataLayer messages handled by `WearListenerService` (play flavor) and the shared Wear serializer.

5. **Settings**
   - Preferences UI reads/writes keys via `UserPreferences` and other preference wrappers. Default preferences are app-scoped; playback state (`currently playing`, last played media, temporary speed/sleep state) lives in `PlaybackPreferences`.

## 4. Development and quality rules

- Keep upstream diffs minimal; avoid drive-by refactors/renames and do not fix unrelated warnings.
- Java 21 toolchain; compiler runs with `-Xlint:all` plus `-Werror`, so new warnings can break the build.
- Do not access databases on the UI thread: reads are caller-thread, writes go through `DBWriter`.
- Use `EventBus` for cross-component updates, `DBWriter` for persistence, WorkManager for deferrable background jobs, and RxJava/executors for async work.
- Read `.agent/README.md` and the relevant skill under `.agent/skills/` before working in an area; keep skills and their evolution log current with code/workflow changes.
- Keep new fork feature logic in `:opinionated`; upstream modules must not depend on it and should expose only small generic seams.
- Put upstream/shared user-visible strings in English `ui/i18n/src/main/res/values/strings.xml` and fork-only strings in `opinionated/src/main/res/values/strings.xml` with unique `opinionated_` names; do not edit translated `values-*` files.
- Checkstyle/SpotBugs/Lint are configured (`./gradlew checkstyle lint`); CI runs wrapper validation, static analysis, unit tests for Play debug/release and free release, and emulator tests.
- Build flavors/packages: debug variants have application ID suffix `.debug` (`de.danoeh.antennapod.debug`); with `-PopinionatedSuffix=true`, release builds add application ID suffix `.opinionated` (`de.danoeh.antennapod.opinionated`) and a matching provider authority, so they install alongside official `de.danoeh.antennapod`. Plain release builds use `de.danoeh.antennapod`.

## 5. Fork-specific implementation details

### 5.1 Auto-play on launch

- **Setting/storage (`:opinionated`)**: `AutoPlayPreferences` reads the existing default SharedPreferences keys `prefAutoPlayOnLaunch` (boolean, default `false`) and `prefAutoPlayVolume` (string percentage, default `50`), preserving existing user settings. Time-based rules are stored as a JSON array under `prefAutoPlayVolumeRules` with entries `{start, end, volume}`; `volume` is `0..100` percent or `AutoPlayVolumeRule.SUPPRESS` (`-1`, "Do not play"). Rules support arbitrary ranges, overnight ranges, equal start/end covering all day, start-inclusive/end-exclusive matching, and last-matching-rule-wins for overlaps; no matching rule falls back to `prefAutoPlayVolume`, and no rules keeps existing behavior. `OpinionatedPlaybackPreferences` adds the "App start" category, switch, dependent volume list (entries `25%`, `50%`, `75%`, `100%` with values `25`/`50`/`75`/`100`), and a dependent "Time-based volume" preference that summarizes all rules and opens `AutoPlayVolumeScheduleDialogFragment`; preference updates are refreshed through the Fragment Result API.
- **Schedule editor (`AutoPlayVolumeScheduleDialogFragment`)**: lists rules and uses Material dialogs to add a range (start/end time pickers plus volume), edit start/end via `MaterialTimePicker`, edit any integer volume `0..100` with a Material `Slider` or toggle "Do not play", or delete a range.
- **Launch/background detection (`AutoPlayOnLaunchController`)**:
  - `OpinionatedBootstrap.initialize(...)` registers `ProcessLifecycleOwner` to set `processStopped = true` on process background and registers `Application.ActivityLifecycleCallbacks` once to distinguish foreground returns from internal navigation/config changes; starting another non-main/non-splash activity cancels "returning from background" behavior, and configuration changes set `suppressForegroundAutoPlay`.
  - `MainActivity` calls `OpinionatedBootstrap.onMainActivityStarted(this)` at the end of `onStart()` and `OpinionatedBootstrap.onMainActivityRestarting()` in `restartActivity()`; the pack's `AutoPlayOnLaunchController` resolves the matching time rule first, skips auto-play when it suppresses playback, binds directly to `Media3PlaybackService` with Media3 `MediaController` (no `PlaybackController` overload), adjusts system media volume within fixed-volume limits using the matching rule's volume or the default, and resumes current media, then `PlaybackPreferences.getCurrentlyPlayingFeedMediaId()`, then the first queue item loaded on an IO scheduler.
- **Queue continuation (`QueueContinuationRegistry`)**: `OpinionatedBootstrap` registers a provider that returns the first queue item when follow-queue is enabled and no upstream next item exists. `Media3PlaybackService.startNextInQueue` retains upstream `PlayableUtils.updateDatabaseAfterPlayback(...)` cleanup and calls the registry only when upstream finds no next item; otherwise the service stops and clears playback state as upstream does.
- **Tests**: `AutoPlayPreferencesTest` verifies key/default/value compatibility, rule persistence, time matching (overnight, overlap, all-day, suppression, malformed data), and time parsing/formatting; `OpinionatedUiTest` verifies the preference category/order and rule summaries, About/BugReport fork UI, main preference links, and add-feed website dialog.

### 5.2 Xiaoyuzhou and Ximalaya URL subscriptions

- **HTTP interception (`:opinionated` via `:net:common` seam)**: `OpinionatedBootstrap` registers `XiaoyuzhouFeedInterceptor` and `XimalayaFeedInterceptor` through `AntennapodHttpClient.addInterceptor(Interceptor)`; upstream `net/common` contains no fork class names.
  - Xiaoyuzhou feed URLs (`https://www.xiaoyuzhoufm.com/podcast/<id>/feed.xml`) and episode URLs are intercepted, the corresponding web page is fetched with an internal `X-Internal-Fetch` header (to avoid recursive interception), and `XiaoyuzhouFeedGenerator` extracts `__NEXT_DATA__` JSON to synthesize RSS.
  - Ximalaya album feed URLs are intercepted and `XimalayaFeedGenerator` combines the mobile album API and track JSON to synthesize RSS.
  - Episode share URLs resolve to the containing podcast's canonical feed, so subscribing to an episode subscribes to the whole podcast.
- **Discovery (`:opinionated` via `:net:discovery` seam)**: `XiaoyuzhouPodcastSearcher` maps iTunes podcast results/Apple pages to Xiaoyuzhou canonical feeds and supports `lookupUrl` for podcast/episode page URLs. `XimalayaPodcastSearcher` resolves Ximalaya album/page URLs. Both are registered from `OpinionatedBootstrap` via `PodcastSearcherRegistry.addSearchProvider(PodcastSearcher, float)`.
- **UI (`:app` hook + `:opinionated` implementation)**: `AddFeedFragment` calls `OpinionatedUi.addFeedActions(this, viewBinding.searchPodcastIndexButton)`; the pack owns the "website URL" button layout, URL dialog, and `opinionated_` strings. Upstream `addfeed.xml` and `ui/i18n` remain unchanged.
- **Tests (`:opinionated`)**: `XiaoyuzhouFeedGeneratorTest`, `XimalayaFeedGeneratorTest`, `XiaoyuzhouPodcastSearcherTest`, `XimalayaPodcastSearcherTest`.

### 5.3 Device data migration scripts (`scripts/`)

- `transfer_debug_to_release.py` (new, manual, rooted device):
  - Requires both packages installed (`de.danoeh.antennapod.debug` source, `de.danoeh.antennapod.opinionated` target).
  - Force-stops both apps, pulls the debug SQLite DB (with journal/wal/shm recovery and integrity/version check), preferences, and file tree stats.
  - Rewrites all database/preferences paths from the debug package to the release package (`/storage/emulated/0/Android/data/...`, `/data/user/0/...`, `/data/data/...`), renames the default preferences file.
  - Copies debug `files/` (media + cache, ~11 GB in the current phone data) to release via on-device `cp -a` and fixes ownership; copies database/preferences onto the release app; restarts the release app.
  - **Never deletes or clears debug data** (copy, not move) and saves local backups of both databases and preference sets under `~/AntennaPodTransferBackup/debug-to-release-<timestamp>/`. Checks free space and supports `--dry-run`.
- `transfer_downloads_to_debug.py`: merges downloaded episodes from release database into debug database, copying media/transcripts/chapters and rewriting paths; backs up databases; preserves debug data.
- `add_downloaded_episodes_to_queue.py`: appends downloaded episodes missing from the queue to the queue table in a chosen order; backs up DB; supports `--dry-run`.
- All three require root (`su`) on the device because they access `/data/data/<package>/databases`.

### 5.4 Build, release and wireless ADB pipeline

- `scripts/adb-wireless.sh`: discovers a phone over mDNS/last cached host/dynamic port scan/legacy `:5555` subnet scan; supports pairing and connection; commands:
  - `test`: `./gradlew --console=plain testPlayDebugUnitTest testDebugUnitTest`
  - `build-debug` / `build-release`
  - `install-debug` / `install-release` (build + install + launch; release uses local keystore properties)
  - `pipeline-debug` / `pipeline-release` (connect + test + build + install + launch)
  - `logcat`, `crash`, `status`, `pair`, `connect`, `disconnect`, `enable-tcpip`
  - Cache directory: `~/.cache/antennapod-adb`.
  - Debug APK path: `app/build/outputs/apk/play/debug/app-play-debug.apk`; release: `app/build/outputs/apk/play/release/app-play-release.apk`.
  - `ALLOW_UNINSTALL=1` allows uninstalling a conflicting package before install (release uninstall wipes only `de.danoeh.antennapod.opinionated` data; official `de.danoeh.antennapod` and debug data are untouched).
- Opinionated versioning: `opinionated-version.txt` holds our own semantic version (starts `1.0.0`). With `-PopinionatedSuffix=true`, versionName is `<our semver>+upstream.<upstream version>`, e.g. `1.0.1+upstream.3.13.0-beta4`. Bump the patch version manually for every code change and add a matching non-empty entry to `opinionated/src/main/assets/opinionated-release-notes.json`; the release workflow validates and builds the current version without bumping it.
- `scripts/build-opinionated.sh` delegates to `adb-wireless.sh pipeline-debug`.
- `scripts/build-opinionated-release.sh` builds `:app:assembleRelease` signed with local keystore.
- `scripts/generate-keystore.sh` creates `release-keystore.jks` if missing (idempotent; set `FORCE=1` to overwrite). Defaults: alias `opinionated`, store/key password `android` (local dev only).
- `scripts/sync-release-secrets.sh` uploads base64 keystore and passwords/alias to GitHub secrets via `gh`.
- `.github/workflows/release-opinionated.yml` runs on pushes to `opinionated` and manual dispatch: reads and validates `opinionated-version.txt`, extracts the matching release-notes JSON entry into GitHub release notes, checks secrets, decodes the keystore, builds signed release APKs with `-PopinionatedSuffix=true`, and creates/updates GitHub release `opinionated-v<semver>` with both free/play APKs and notes.
- Release signing Gradle properties: `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias`, `releaseKeyPassword` (in `app/build.gradle` `signingConfigs.releaseConfig`).

### 5.5 What's new and release notes

- **Single source of truth**: `opinionated/src/main/assets/opinionated-release-notes.json` maps exact semver strings (for example `1.0.7`) to arrays of plain-text bullet strings. Both the in-app dialog and GitHub release workflow read this file.
- **In-app (`:opinionated`)**: `WhatsNew` reads the package `versionName`, strips any `+upstream...` suffix, loads notes for that version, and shows a `MaterialAlertDialogBuilder` dialog once per version (SharedPreferences `opinionated_whats_new` key `last_seen_version`). `OpinionatedBootstrap.onMainActivityStarted(Context)` calls `WhatsNew.showIfNeeded(Context)` on main activity start.
- **About entry**: `OpinionatedAboutFragment` inserts "What's new" after the fork About entry and shifts later preference orders by 2; clicking shows the current notes or a fallback message. Fork-only strings use `opinionated_` names in `opinionated/src/main/res/values/strings.xml`.
- **Release requirement**: every version in `opinionated-version.txt` must have a matching non-empty JSON entry; the workflow fails otherwise.

### 5.6 GPL compliance and spin-off screens

- AntennaPod is GPL-3.0; this fork keeps `LICENSE` and adds `NOTICE` with the modification statement and source URL.
- `MainPreferencesFragment` removes upstream's unofficial-package hash check and warning; the Project category stays visible. It delegates about/bug-report fragment creation and documentation/contribute link overrides (plus hiding the upstream forum link) to `OpinionatedUi`.
- `OpinionatedAboutFragment` adds an "AntennaPod Opinionated (unofficial)" entry linking to the fork repository and the What's new entry; `OpinionatedBugReportFragment` links to the fork's GitHub issues, hides the upstream forum button, and shows fork-specific guidance. Fork-only strings live in `opinionated/src/main/res/values/strings.xml`; upstream `AboutFragment`, `BugReportFragment`, `preferences_about.xml`, and `ui/i18n` stay unchanged.
- Release tags and source archives provide the corresponding source for published APK releases.

## 6. Architectural decisions and trade-offs considered

- **Upstream merge cost first**: custom changes are kept in few files; new docs are separate files so upstream README/module docs updates merge cleanly.
- **Opt-in behavior**: auto-play and themed data-source support are controlled by user actions/settings; existing behavior stays default.
- **Data safety for migrations**: device scripts are read/copy oriented, create local backups, validate SQLite integrity/version, rewrite package paths explicitly, and fail fast on insufficient space or missing packages; debug data is never dropped.
- **Release key handling**: keystore is gitignored; CI receives base64 through GitHub Secrets; local defaults are only for convenience, production users should override environment variables/generate their own keys.
- **Service decoupling**: download/sync/playback communicate through interfaces, EventBus, database, and Media3 sessions rather than direct module coupling; this keeps flavors (`free`/`play`) and Wear OS integration isolated.

## 7. Development skills

- `.agent/README.md` indexes the evolving skills under `.agent/skills/` covering architecture, fork seams, fork features, build/test/device workflow, release/versioning, upstream sync, code style, and device data scripts.
- Skills should be updated alongside changes to the code, architecture, workflows, or scripts they describe, and meaningful updates are recorded in the index's evolution log.

---

Chinese version: [opinionated-architecture-zh.md](opinionated-architecture-zh.md)
