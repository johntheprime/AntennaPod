---
name: antennapod-architecture
description: Understand upstream AntennaPod modules, runtime flows, and where features belong.
---

# Architecture

## Purpose

Use this skill to orient yourself in the AntennaPod codebase before implementing or reviewing a change, and to choose the right module and data flow.

## Repository and module map

- `:app` is the Android application module and integration layer. `PodcastApp.onCreate()` initializes crash/RxJava/EventBus/theme setup, calls `OpinionatedBootstrap.initialize(this, MainActivity.class, SplashActivity.class)`, then `ClientConfigurator.initialize(this)` and `PreferenceUpgrader.checkUpgrades(this)`.
- `MainActivity` hosts navigation (drawer/bottom navigation), fragment screens, and the mini player bottom sheet. Screens live under `ui/screen/*` in `:app`; actions live under `actionbutton`.
- `:opinionated` is the fork feature library (`de.danoeh.antennapod.opinionated`). All fork-specific logic and fork UI belong here. `:app` depends on it; upstream modules must never depend on it.
- `:model` holds plain data objects (`Feed`, `FeedItem`, `FeedMedia`, `Chapter`, `Playable`).
- `:event` holds EventBus event POJOs for cross-component updates.
- `:net:common` has `AntennapodHttpClient` and generic `addInterceptor(Interceptor)`.
- `:net:discovery` has podcast search providers implementing `PodcastSearcher` and generic `PodcastSearcherRegistry.addSearchProvider(...)`.
- `:net:download:*` handles downloads and feed refresh through interfaces and WorkManager workers.
- `:parser:feed`, `:parser:media`, `:parser:transcript` parse RSS/Atom feeds, media tags/chapters, and transcripts.
- `:playback:base` has shared playback types and `QueueContinuationRegistry`.
- `:playback:service` has `PlaybackController` and `Media3PlaybackService` (Media3 `MediaLibraryService` around ExoPlayer; owns queue, sleep timer, notification, position saving, history).
- `:playback:cast` wraps the player for Cast in `play`; `free` uses stubs.
- `:storage:database` uses raw SQLite. `PodDBAdapter` owns schema/migrations, `DBReader` reads on the caller thread, `DBWriter` serializes writes. Do not access the database on the UI thread.
- `:storage:preferences` has `UserPreferences`, `PlaybackPreferences`, `SleepTimerPreferences`, sync settings, etc.
- `:storage:importexport` handles OPML/full backups.
- `:storage:database-maintenance-service` runs periodic maintenance workers.
- `:system` has crash/package/thread utilities.
- `:ui:*` UI feature modules: `ui:common`, `ui:i18n` (shared English strings and translations), `ui:preferences`, `ui:episodes`, `ui:discovery`, `ui:echo`, `ui:statistics`, `ui:widget`, `ui:chapters`, `ui:notifications`, `ui:transcript`, `ui:glide`, `ui:app-start-intent`.
- `:app-wearos` is the Wear OS companion; `:net:sync:wear-interface` holds shared serializers.

## Runtime flows

- **Startup**: `PodcastApp` -> `OpinionatedBootstrap.initialize` -> `ClientConfigurator.initialize` -> `MainActivity`/`SplashActivity`. `MainActivity.onStart()` ends with `OpinionatedBootstrap.onMainActivityStarted(this)`; `restartActivity()` calls `OpinionatedBootstrap.onMainActivityRestarting()`.
- **Subscriptions**: `AddFeedFragment` accepts feed URLs, website URLs, search, or OPML. `OnlineFeedViewActivity` resolves URLs via `PodcastSearcherRegistry` and parses with `:parser:feed`. `DBWriter` persists and EventBus events refresh UI. Feed refresh/download use WorkManager.
- **Playback**: UI binds a Media3 `MediaController` through `PlaybackController`. `Media3PlaybackService` loads media via `MediaItemAdapter`, prepares ExoPlayer, persists position via `PlaybackPreferences`/`DBWriter`, and emits playback EventBus events. `PlayableUtils.updateDatabaseAfterPlayback(...)` marks played, updates sync queue, removes from queue, applies auto-delete/favorite rules, and records history.
- **Queue continuation**: when upstream finds no next queue item, `Media3PlaybackService` retains upstream cleanup and asks `QueueContinuationRegistry` for a fallback item.
- **Background work/sync**: WorkManager drives downloads/refresh/maintenance; local changes queue in `SynchronizationQueue` and drain via `SyncService` to gPodder/Nextcloud.
- **Settings**: preference wrappers in `:storage:preferences` back UI fragments in `ui:preferences` and `:app`.

## Where changes belong

- New fork feature: implement in `:opinionated`, expose minimal generic seam only if upstream code must call/register it.
- Generic upstream improvement or bug fix: follow upstream patterns and keep fork-only changes out of upstream modules.
- Shared UI resources/strings: English strings in `ui/i18n/src/main/res/values/strings.xml`; fork-only strings in `opinionated/src/main/res/values/strings.xml` with `opinionated_` prefix. Never edit `values-*` translations.

## Maintenance

Update when module boundaries, startup/playback/database flows, or key extension points change.

See also: [Fork Seams](../fork-seams/SKILL.md), [Fork Features](../fork-features/SKILL.md), [Code Style](../code-style/SKILL.md).
