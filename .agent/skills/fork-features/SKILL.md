---
name: fork-features
description: Implement or change Opinionated fork features while preserving existing behavior and tests.
---

# Fork Features

## Purpose

Use this skill when modifying custom Opinionated behavior. Keep existing user preferences and defaults compatible unless the request explicitly changes them.

## Auto-play on launch

- **Preferences (`AutoPlayPreferences`)**: uses default SharedPreferences keys `prefAutoPlayOnLaunch` (boolean, default `false`) and `prefAutoPlayVolume` (string percent, default `"50"`). Time rules are JSON under `prefAutoPlayVolumeRules`: entries `{start,end,volume}` where `start`/`end` are minutes of day and `volume` is `0..100` or `-1` (`AutoPlayVolumeRule.SUPPRESS`, "Do not play").
- **Matching rules**: start inclusive, end exclusive; equal start/end covers all day; overnight ranges supported; last matching rule wins; no matching rule falls back to `prefAutoPlayVolume`; malformed JSON/data ignored safely.
- **UI (`OpinionatedPlaybackPreferences`, `AutoPlayVolumeScheduleDialogFragment`)**: inserts the "App start" category into `PlaybackPreferencesFragment` after the interruption category. Switch, dependent volume list (`25%`, `50%`, `75%`, `100%` -> values `25`/`50`/`75`/`100`), and dependent "Time-based volume" summary. Schedule dialog supports add (start picker -> end picker -> volume), edit start/end with `MaterialTimePicker` in `INPUT_MODE_CLOCK`, edit integer volume with `Slider`/"Do not play" switch, delete; refreshes summary via Fragment Result API.
- **Launch detection (`AutoPlayOnLaunchController`)**: `OpinionatedBootstrap.initialize` registers `ProcessLifecycleOwner` and `Application.ActivityLifecycleCallbacks` to distinguish returning from background vs in-app navigation/config changes. Starting another non-main/non-splash activity cancels foreground auto-play; config changes suppress it; `MainActivity.restartActivity()` calls `onMainActivityRestarting()`.
- **Playback action**: on eligible `MainActivity.onStart()`, resolve matching rule; if suppressed skip; otherwise bind directly to `Media3PlaybackService` with `MediaController`, set system `STREAM_MUSIC` volume (respect `AudioManager.isVolumeFixed()`), then resume current controller media, else `PlaybackPreferences.getCurrentlyPlayingFeedMediaId()`, else load first queue item via `DBReader.getQueue()` on IO scheduler.
- **Queue wrap-around**: `OpinionatedBootstrap` registers `QueueContinuationRegistry` provider returning first queue item when `UserPreferences.isFollowQueue()` is enabled and queue non-empty. Upstream cleanup still runs before the provider is consulted.

## Xiaoyuzhou and Ximalaya subscriptions

- `XiaoyuzhouFeedInterceptor` intercepts podcast/episode URLs, fetches pages with internal `X-Internal-Fetch` header to avoid recursion, and `XiaoyuzhouFeedGenerator` extracts `__NEXT_DATA__` into synthesized RSS. Episode URLs resolve to containing podcast canonical feed for subscriptions.
- `XimalayaFeedInterceptor` synthesizes RSS using mobile album API plus track JSON (`XimalayaFeedGenerator`).
- `XiaoyuzhouPodcastSearcher` and `XimalayaPodcastSearcher` map search results/page URLs to canonical feeds; both registered in `OpinionatedBootstrap`.
- Add-feed website URL button/dialog lives in `AddFeedWebsiteAction`; it validates with `UrlChecker`, prefills clipboard HTTP(S) URL, and launches `OnlineFeedviewActivityStarter` with manual URL flag.

## What's new and release notes

- Single source of truth: `opinionated/src/main/assets/opinionated-release-notes.json`, a JSON object mapping semantic versions to arrays of plain-text bullet strings.
- `WhatsNew` reads the current package `versionName`, strips the `+upstream...` suffix via `toSemver`, loads notes from assets, shows the dialog once per version (SharedPreferences `opinionated_whats_new` key `last_seen_version`), and checks on `OpinionatedBootstrap.onMainActivityStarted(Context)`.
- `OpinionatedAboutFragment` inserts "What's new" after the fork About entry; clicking it shows current notes or a fallback message. Fork About preference ordering explicitly shifts later preferences by 2 so version -> fork About -> What's new -> contributors remains stable.
- Add a new version entry before release; the release workflow extracts the same JSON entry into GitHub release markdown.

## Spin-off screens and GPL

- `OpinionatedAboutFragment` adds fork About entry linking to `https://github.com/johntheprime/AntennaPod`.
- `OpinionatedBugReportFragment` shows fork message, hides upstream forum button, opens fork issues URL.
- `MainPreferencesFragment` removes unofficial-package warning and delegates links/fragments to `OpinionatedUi`.
- Keep `NOTICE` and `LICENSE`; published releases need corresponding source.

## Tests

- `AutoPlayPreferencesTest` covers defaults/compatibility, persistence, matching (overnight/overlap/all-day/suppress), parsing/formatting, malformed data.
- `OpinionatedUiTest` covers preferences layout, rule summaries, About/Bug report, main links, add-feed website dialog, What's new asset parsing/dialog.
- `Xiaoyuzhou*Test` and `Ximalaya*Test` cover feed generators/searchers.
- Run `./gradlew --console=plain :opinionated:testPlayDebugUnitTest`.

## Maintenance

Update after changing feature behavior, preference keys, dialog flows, release-note schema, or feature tests.

See also: [Fork Seams](../fork-seams/SKILL.md), [Release and Versioning](../release-versioning/SKILL.md), [Build, Test, and Device](../build-test-device/SKILL.md).
