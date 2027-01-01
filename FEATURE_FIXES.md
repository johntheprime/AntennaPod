# Requested features and fixes

Summary of the user-requested features and bug fixes made on this branch
(`auto-play-on-launch`). Detailed auto-play notes are in [FINDINGS.md](FINDINGS.md).

## Auto-play on launch

- Added a playback setting to play automatically when the app is opened
  (`Add option to play automatically on app launch`).
- The configured volume is applied to the system media stream before playback
  starts, instead of only scaling the in-app player (`Set system media volume for
  automatic playback instead of player volume`).
- On cold start the last played episode is restored from the saved playback
  preferences, and the first queue item is used as a fallback when no episode is
  saved (`Fix automatic playback being skipped after app was killed while playing`,
  `Fix foreground auto-play detection and resume fallback`).
- Queue playback keeps going after an auto-played episode; when the last queue
  item finishes it wraps to the first item instead of stopping
  (`Fix queue not continuing after auto-played episode`, `Select first queue item
  when last queue item is played`).
- Auto-play only fires on cold start or when returning from true background,
  not when moving between in-app screens such as Settings or after theme/config
  restarts. Process background state is tracked with `ProcessLifecycleOwner`
  (`Fix auto-play triggering when navigating to queue from settings`,
  `Fix background-to-foreground auto-play`, `Fix background-to-foreground
  auto-play with ActivityLifecycleCallbacks`, `Fix auto-play-on-launch triggering
  from leaked first-start flags`).
- The Dec 8 lifecycle fix was accidentally dropped by a reset on Dec 13 and has
  been restored so the Dec 7 foreground auto-play fix works again.
- Added flexible time-based volume rules: multiple arbitrary time ranges
  (including overnight and all-day), any integer volume from `0%` to `100%` per
  range, optional "Do not play" suppression, last-matching-rule precedence for
  overlapping ranges, and fallback to the default auto-play volume outside all
  ranges. Existing settings and behavior without rules are preserved.

## Xiaoyuzhou and Ximalaya URL subscriptions

- Added support for subscribing via website URLs (Add Feed > website URL).
- Xiaoyuzhou: `XiaoyuzhouPodcastSearcher` maps Apple Podcasts results and
  Xiaoyuzhou page URLs to the canonical
  `https://www.xiaoyuzhoufm.com/podcast/<id>/feed.xml`; the search result uses
  the same canonical feed URL.
- Ximalaya: `XimalayaPodcastSearcher` maps album/page URLs to
  `https://www.ximalaya.com/album/<id>/feed.xml`.
- `XiaoyuzhouFeedInterceptor` and `XimalayaFeedInterceptor` synthesize RSS feeds
  from the public web pages and are registered in `AntennapodHttpClient`.

## Xiaoyuzhou episode URL support

- Episode share links (`www.` and `m.xiaoyuzhoufm.com/episode/<id>`) are now
  resolved to the containing podcast's canonical `feed.xml` by fetching the
  episode page and reading `pageProps.episode.pid` from `__NEXT_DATA__`.
  Subscribing to an episode link subscribes to the whole podcast, so an already
  subscribed podcast is opened instead of creating a duplicate one-episode feed.
- `XiaoyuzhouFeedGenerator.getPodcastIdFromEpisodePage` exposes the podcast id
  needed for that lookup.
- Internal page fetches send `X-Internal-Fetch` so they bypass
  `XiaoyuzhouFeedInterceptor` and do not recurse or get rewritten to RSS.
- The single-episode feed generation in `XiaoyuzhouFeedInterceptor` is kept for
  backwards compatibility with subscriptions that already use an episode URL.
