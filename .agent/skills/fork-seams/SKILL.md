---
name: fork-seams
description: Add or preserve minimal upstream seams for the :opinionated fork module.
---

# Fork Seams

## Purpose

Use this skill when adding a fork feature, moving code out of upstream modules, or resolving conflicts around fork integration points.

## Current layout

- `:opinionated` (`opinionated/build.gradle`, namespace `de.danoeh.antennapod.opinionated`) depends on upstream library modules; `:app` has `implementation project(':opinionated')`.
- `OpinionatedBootstrap.initialize(application, mainActivityClass, splashActivityClass)` is the single startup entry point. It registers HTTP interceptors, podcast search providers, the queue continuation provider, auto-play lifecycle handling, and What's new checks.
- `OpinionatedBootstrap.onMainActivityStarted(Context)` and `onMainActivityRestarting()` are the only `MainActivity` hooks.
- `OpinionatedUi` is the pack's UI factory/hook facade:
  - `createAboutFragment()` -> `OpinionatedAboutFragment`
  - `createBugReportFragment()` -> `OpinionatedBugReportFragment`
  - `configureMainPreferences(...)` overrides documentation/contribute links and hides upstream forum
  - `addFeedActions(fragment, anchor)` attaches the website URL action
  - `addPlaybackPreferences(fragment)` inserts the App start category/preferences

## Existing generic upstream seams

- `net/common/.../AntennapodHttpClient.addInterceptor(Interceptor)` lets `:opinionated` register `XiaoyuzhouFeedInterceptor` and `XimalayaFeedInterceptor` without fork names in upstream.
- `net/discovery/.../PodcastSearcherRegistry.addSearchProvider(PodcastSearcher, float)` lets `:opinionated` register `XiaoyuzhouPodcastSearcher` and `XimalayaPodcastSearcher`.
- `playback/base/.../QueueContinuationRegistry` lets `:opinionated` provide queue wrap-around after upstream finds no next item.
- `PodcastApp`, `MainActivity`, `AddFeedFragment`, `MainPreferencesFragment`, and `PlaybackPreferencesFragment` contain only small calls into `OpinionatedBootstrap`/`OpinionatedUi`.

## Rules

1. Put new feature logic, resources, and tests in `:opinionated`. Upstream modules must not import or depend on `:opinionated`.
2. Add an upstream seam only when behavior must run inside an upstream class/service. Make it generic (no fork class names) and keep the edit minimal.
3. Do not move fork-only strings into `ui/i18n`; keep them as `opinionated_*` in `opinionated/src/main/res/values/strings.xml`.
4. Preserve existing seams when syncing upstream. Check `docs/opinionated-upstream-sync.md` and the `post-sync checklist` before committing merges.
5. Avoid touching upstream files for formatting, rename, or unrelated warning cleanup.
6. If adding a new seam, document it in `docs/opinionated-upstream-sync.md` and update the relevant skill.

## Verification

- `./gradlew --console=plain :opinionated:testPlayDebugUnitTest`
- `./gradlew --console=plain :app:assemblePlayDebug -PopinionatedSuffix=true`
- Search upstream modules for fork names to ensure no reverse dependency:
  `grep -RIn "Xiaoyuzhou\|Ximalaya\|opinionated" net/common/src/main net/discovery/src/main playback/service/src/main` (should not match fork classes; generic seam names are fine).

## Maintenance

Update when a seam is added, renamed, or removed, or when bootstrap/UI hooks change.

See also: [Architecture](../architecture/SKILL.md), [Upstream Sync](../upstream-sync/SKILL.md).
