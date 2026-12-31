# AntennaPod Opinionated Fork — Development & Architecture Notes

## 1. Project purpose and fork strategy

AntennaPod is an open-source Android podcast manager written mainly in Java (with Kotlin for the Wear OS companion). The fork adds a small set of opinionated features on top of upstream AntennaPod while keeping the changes isolated enough that upstream `develop` can still be merged regularly.

Branch strategy:

- `opinionated` is the fork's default branch on GitHub, the integration branch for custom features, and the release branch.
- `develop` is a mirror of `upstream/develop` (`AntennaPod/AntennaPod`). It is only fast-forwarded from upstream and never receives custom commits.
- Feature work happens on independent branches based on `opinionated`. Feature branches merge back into `opinionated`.
- Upstream synchronization is a two-step flow: fast-forward `develop` from `upstream/develop` and push the mirror, then merge `upstream/develop` into `opinionated` with a merge commit. Conflicts are resolved immediately and the result must compile.
- To minimize future merge conflicts: change upstream files only when necessary, do not reorder/reformat upstream code, keep custom behavior opt-in, and place fork-only documentation in new files (this file, `FEATURE_FIXES.md`, `FINDINGS.md`). `AGENTS.md` and `README.md` are intentional fork-specific edits.

## 2. Module architecture

The project is a Gradle multi-module Android app (`settings.gradle`), split by responsibility. Most modules are pure Java libraries; `:app` is the Android application module.

- **`:app`**: Application entry point and integration layer.
  - `PodcastApp` initializes crash handling, RxJava error handling, EventBus, dynamic colors, `ClientConfigurator`, and preference upgrades.
  - `ClientConfigurator` initializes singletons and binds service interfaces to implementations: databases, preferences, download service, feed update manager, auto-download manager, synchronization queue, HTTP client, SSL provider, notifications.
  - `MainActivity` hosts the main navigation (drawer/bottom navigation), fragments, and the mini player bottom sheet. Screens live under `ui/screen/*`; action buttons live under `actionbutton`.
  - Product flavors are `free` and `play`. `play` adds Chromecast and Wear OS dependencies; `free` uses no-op stubs.
  - `common.gradle` and `playFlavor.gradle` hold shared Android configuration and flavors. Our `-PopinionatedSuffix=true` property overrides `resValue app_name` to `AntennaPod Opinionated` (release) and `AntennaPod Opinionated Debug` (debug).
- **`:model`**: Plain data objects such as `Feed`, `FeedItem`, `FeedMedia`, `Chapter`, `Playable`. No Android dependencies or business logic.
- **`:event`**: GreenRobot EventBus event POJOs for cross-component communication (player status, download progress, feed updates, sleep timer, etc.).
- **`:net:common`**: Shared OkHttp client (`AntennapodHttpClient`), user-agent/auth/proxy interceptors, network utilities, and the Xiaoyuzhou/Ximalaya feed interceptors/generators added by this fork.
- **`:net:discovery`**: Podcast search/discovery providers implementing `PodcastSearcher` (iTunes, fyyd, etc., plus the fork's Xiaoyuzhou and Ximalaya searchers). The registry aggregates search results and URL lookup.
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
  - `:playback:base` contains shared playback types/adapters such as `MediaItemAdapter`, `PlaybackServiceInterface`, `PlayerStatus`.
- **`:storage:database`**: Main SQLite database (raw SQLite, not Room). `PodDBAdapter` owns the schema/migrations; `DBReader` performs reads on the caller's thread (callers must stay off the main thread); `DBWriter` serializes writes through a single-thread executor. Tables include `Feeds`, `FeedItems`, `FeedMedia`, `Queue`, `Favorites`, `SimpleChapters`, `DownloadLog`.
- **`:storage:preferences`**: SharedPreferences wrappers (`UserPreferences`, `PlaybackPreferences`, `SleepTimerPreferences`, synchronization settings, usage statistics). These store UI/playback settings, not subscription data.
- **`:storage:importexport`**: OPML and full backup import/export.
- **`:storage:database-maintenance-service`**: Periodic WorkManager maintenance/cleanup tasks.
- **`:system`**: Crash reporting, package/thread/system utilities.
- **`:ui:*`**: UI feature modules:
  - `ui:common` base activities/fragments/views/theme helpers.
  - `ui:i18n` resource-only translations (only edit English `ui/i18n/src/main/res/values/strings.xml` when adding strings).
  - `ui:preferences` settings UI using `PreferenceFragmentCompat`.
  - `ui:episodes` shared episode list adapters/view holders.
  - `ui:discovery`, `ui:echo`, `ui:statistics`, `ui:widget`, `ui:chapters`, `ui:notifications`, `ui:transcript`, `ui:glide`, `ui:app-start-intent`.
- **`:app-wearos`**: Separate Wear OS app with its own Compose UI and data layer; `:net:sync:wear-interface` contains serializers and shared Wear paths.

## 3. Runtime architecture and data flows

1. **Startup**
   - `PodcastApp.onCreate()` sets crash/RxJava handlers, installs EventBus defaults, applies Material dynamic colors, calls `ClientConfigurator.initialize()`, and upgrades preferences.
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
   - Queue order is stored in the `Queue` table. `DBReader.getNextInQueue(item)` drives continuous playback; follow-queue behavior controls whether playback advances automatically.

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
- Add user-visible strings only to the English `ui/i18n/src/main/res/values/strings.xml`; do not edit translated `values-*` files.
- Checkstyle/SpotBugs/Lint are configured (`./gradlew checkstyle lint`); CI runs wrapper validation, static analysis, unit tests for Play debug/release and free release, and emulator tests.
- Build flavors/packages: debug variants have application ID suffix `.debug` (`de.danoeh.antennapod.debug`); with `-PopinionatedSuffix=true`, release builds add application ID suffix `.opinionated` (`de.danoeh.antennapod.opinionated`) and a matching provider authority, so they install alongside official `de.danoeh.antennapod`. Plain release builds use `de.danoeh.antennapod`.

## 5. Fork-specific implementation details

### 5.1 Auto-play on launch

- **Setting/storage**: `UserPreferences` adds `prefAutoPlayOnLaunch` (boolean) and `prefAutoPlayVolume` (string percentage). `PlaybackPreferencesFragment` and `preferences_playback.xml` expose the switch and dependent volume slider.
- **Launch/background detection (`MainActivity`)**:
  - Uses `ProcessLifecycleOwner` to set `processStopped = true` when the whole process goes to background.
  - Registers `Application.ActivityLifecycleCallbacks` once to distinguish true foreground returns from internal navigation/config changes: starting another non-main activity cancels "returning from background" behavior; configuration changes set `suppressForegroundAutoPlay` so rotations/theme restarts do not trigger playback.
  - On `MainActivity` start/foreground, if setting is enabled, process was stopped, and not suppressed, it binds the Media3 service once, adjusts the system media stream volume based on `prefAutoPlayVolume`, and:
    - resumes current media if MediaController already has one;
    - otherwise restores `PlaybackPreferences.getCurrentlyPlayingFeedMediaId()`;
    - otherwise falls back to the first queue item's media ID loaded on an IO scheduler.
- **Queue continuation (`Media3PlaybackService`)**:
  - In `startNextInQueue`, after `PlayableUtils.updateDatabaseAfterPlayback(...)`, if no next item exists and follow-queue is enabled, it wraps to the first remaining queue item and continues; otherwise the service stops and clears playback state.
  - `PlaybackController` gained an overload with `releaseAfterConsumer` so callers can keep a controller connection alive when needed.
- **Merging note**: This feature originally conflicted with upstream refactors in `MainActivity` and `Media3PlaybackService`; resolution kept upstream's `PlayableUtils.updateDatabaseAfterPlayback` and re-applied the queue-wrap logic on top.

### 5.2 Xiaoyuzhou and Ximalaya URL subscriptions

- **HTTP interception (`:net:common`)**: `AntennapodHttpClient` registers `XiaoyuzhouFeedInterceptor` and `XimalayaFeedInterceptor`.
  - Xiaoyuzhou feed URLs (`https://www.xiaoyuzhoufm.com/podcast/<id>/feed.xml`) and episode URLs are intercepted, the corresponding web page is fetched with an internal `X-Internal-Fetch` header (to avoid recursive interception), and `XiaoyuzhouFeedGenerator` extracts `__NEXT_DATA__` JSON to synthesize RSS.
  - Ximalaya album feed URLs are intercepted and `XimalayaFeedGenerator` combines the mobile album API and track JSON to synthesize RSS.
  - Episode share URLs resolve to the containing podcast's canonical feed, so subscribing to an episode subscribes to the whole podcast.
- **Discovery (`:net:discovery`)**: `XiaoyuzhouPodcastSearcher` maps iTunes podcast results/Apple pages to Xiaoyuzhou canonical feeds and supports `lookupUrl` for podcast/episode page URLs. `XimalayaPodcastSearcher` resolves Ximalaya album/page URLs. Both are registered in `PodcastSearcherRegistry`.
- **UI (`:app`)**: `AddFeedFragment` adds a separate "website URL" action; `addfeed.xml` and strings were extended.
- **Tests**: `XiaoyuzhouFeedGeneratorTest`, `XimalayaFeedGeneratorTest`, `XiaoyuzhouPodcastSearcherTest`, `XimalayaPodcastSearcherTest`.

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
- Opinionated versioning: `opinionated-version.txt` holds our own semantic version (starts `1.0.0`). With `-PopinionatedSuffix=true`, versionName is `<our semver>+upstream.<upstream version>`, e.g. `1.0.1+upstream.3.13.0-beta4`. The release workflow increments the patch version, commits the bump back to `opinionated` with `[skip ci]`, and then builds that version.
- `scripts/build-opinionated.sh` delegates to `adb-wireless.sh pipeline-debug`.
- `scripts/build-opinionated-release.sh` builds `:app:assembleRelease` signed with local keystore.
- `scripts/generate-keystore.sh` creates `release-keystore.jks` if missing (idempotent; set `FORCE=1` to overwrite). Defaults: alias `opinionated`, store/key password `android` (local dev only).
- `scripts/sync-release-secrets.sh` uploads base64 keystore and passwords/alias to GitHub secrets via `gh`.
- `.github/workflows/release-opinionated.yml` runs on pushes to `opinionated` and manual dispatch: bumps `opinionated-version.txt` and pushes the bump commit, checks secrets, decodes keystore, builds signed release APKs with `-PopinionatedSuffix=true`, and creates/updates GitHub release `opinionated-v<semver>` with both free/play APKs.
- Release signing Gradle properties: `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias`, `releaseKeyPassword` (in `app/build.gradle` `signingConfigs.releaseConfig`).

### 5.5 GPL compliance and spin-off screens

- AntennaPod is GPL-3.0; this fork keeps `LICENSE` and adds `NOTICE` with the modification statement and source URL.
- `MainPreferencesFragment` removes upstream's unofficial-package hash check and warning; the Project category stays visible and its documentation/contribute links point to this fork (the upstream forum link is hidden).
- About adds an "AntennaPod Opinionated (unofficial)" entry linking to the fork repository; Report bug links to the fork's GitHub issues, hides the upstream forum button, and shows fork-specific guidance.
- Release tags and source archives provide the corresponding source for published APK releases.

## 6. Architectural decisions and trade-offs considered

- **Upstream merge cost first**: custom changes are kept in few files; new docs are separate files so upstream README/module docs updates merge cleanly.
- **Opt-in behavior**: auto-play and themed data-source support are controlled by user actions/settings; existing behavior stays default.
- **Data safety for migrations**: device scripts are read/copy oriented, create local backups, validate SQLite integrity/version, rewrite package paths explicitly, and fail fast on insufficient space or missing packages; debug data is never dropped.
- **Release key handling**: keystore is gitignored; CI receives base64 through GitHub Secrets; local defaults are only for convenience, production users should override environment variables/generate their own keys.
- **Service decoupling**: download/sync/playback communicate through interfaces, EventBus, database, and Media3 sessions rather than direct module coupling; this keeps flavors (`free`/`play`) and Wear OS integration isolated.

---


---

Chinese version: [opinionated-architecture-zh.md](opinionated-architecture-zh.md)
