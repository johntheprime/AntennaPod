---
name: upstream-sync
description: Keep the opinionated branch synced with upstream AntennaPod without losing fork changes.
---

# Upstream Sync

## Purpose

Use this skill for branch management, upstream merges, and conflict resolution that must preserve fork features and GPL obligations.

## Branch model

- `opinionated`: default, release, integration branch. Feature work merges here; keep it buildable.
- `develop`: mirror of `upstream/develop` (`AntennaPod/AntennaPod`). Only fast-forward from upstream; never commit custom work.
- Feature branches: branch from `opinionated`, one focused change per commit, merge back with `--no-ff` when ready. Prefer merge over rebase for already-pushed `opinionated` history.

## Sync procedure

1. `git fetch upstream`
2. `git checkout develop && git merge --ff-only upstream/develop && git push origin develop`
3. `git checkout opinionated && git merge --no-ff upstream/develop`
4. Resolve conflicts immediately, keep buildable, preserve fork-owned files and intentional modifications.
5. Run checklist and tests before committing the merge.

## Conflict rules

- Never resolve fork-owned files or intentional upstream modifications with `--ours`/`--theirs`; re-apply documented fork changes.
- Fork-owned paths include `opinionated/`, `.agent/`, `.github/workflows/release-opinionated.yml`, `opinionated-version.txt`, `NOTICE`, `AGENTS.md`, `README.md`, fork docs under `docs/opinionated-*`, `FEATURE_FIXES.md`, `FINDINGS.md`, `ui/common/src/opinionatedRelease/res/`, `ui/common/src/opinionatedDebug/res/`, and fork scripts under `scripts/`.
- Intentional upstream edits to preserve are documented in `docs/opinionated-upstream-sync.md`: `PodcastApp`, `MainActivity`, `AddFeedFragment`, `MainPreferencesFragment`, `PlaybackPreferencesFragment`, `app/build.gradle`, `common.gradle`, `ui/common/build.gradle`, `settings.gradle`, `gradle/libs.versions.toml`, `AntennapodHttpClient`, `PodcastSearcherRegistry`, `QueueContinuationRegistry`, `Media3PlaybackService`, `.gitignore`.
- Fork features stay in `:opinionated`; upstream modules never depend on it and seams stay generic.

## Verification checklist

Run the commands in `docs/opinionated-upstream-sync.md` post-sync checklist, including fork strings, seams, package suffix, scripts, and required files. Then run at least:

- `./gradlew --console=plain :opinionated:testPlayDebugUnitTest`
- `./gradlew --console=plain :app:assemblePlayDebug -PopinionatedSuffix=true`
- For release checks: build release and verify badging shows package `de.danoeh.antennapod.opinionated`, label `AntennaPod Opinionated`, versionName `<semver>+upstream.<upstream version>`.

Update `docs/opinionated-upstream-sync.md` when seams/divergences change.

## GPL compliance

Keep `LICENSE` and `NOTICE`; preserve GPL modification/source statements and corresponding source availability (public repo and release tags).

## Maintenance

Update when branch policy, workflows, fork-owned paths, or upstream seams change.

See also: [Fork Seams](../fork-seams/SKILL.md), [Architecture](../architecture/SKILL.md).
