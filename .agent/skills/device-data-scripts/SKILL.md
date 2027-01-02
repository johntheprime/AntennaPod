---
name: device-data-scripts
description: Safely use or modify rooted-device scripts for debug/release data transfer and queue repair.
---

# Device Data Scripts

## Purpose

Use this skill for the manual Python scripts that move or repair app data on a rooted phone. They are separate from the wireless ADB build/install pipeline.

## Scripts

- `scripts/transfer_debug_to_release.py`
  - Source package `de.danoeh.antennapod.debug`, target `de.danoeh.antennapod.opinionated`.
  - Requires root (`su`) and both packages installed.
  - Force-stops both apps, pulls debug DB (handles journal/wal/shm, verifies integrity/version), preferences, and file stats.
  - Rewrites paths between packages (`/storage/emulated/0/Android/data/...`, `/data/user/0/...`, `/data/data/...`) and renames default prefs file.
  - Copies debug `files/` (media + cache) via on-device `cp -a`, fixes ownership, installs DB/prefs on release, restarts release.
  - Never deletes or clears debug data; backs up both sides under `~/AntennaPodTransferBackup/debug-to-release-<timestamp>/`; checks free space; supports `--dry-run`.
- `scripts/transfer_downloads_to_debug.py`
  - Copies downloaded episodes (media/transcripts/chapters) from release DB to debug DB, rewrites paths, backs up DBs, preserves debug data.
- `scripts/add_downloaded_episodes_to_queue.py`
  - Appends downloaded episodes missing from queue in chosen order; backs up DB; supports `--dry-run`.

## Safety rules

- Prefer running with `--dry-run` first when supported and verify reported paths/space.
- Backups are created before writes; never remove backups or debug data automatically.
- Treat root access and package data as sensitive; do not run destructive adb/prefs commands without explicit user intent.
- If changing schema/path logic, test carefully against current package IDs and SQLite table names (`Feeds`, `FeedItems`, `FeedMedia`, `Queue`, `Favorites`, `SimpleChapters`, `DownloadLog`).

## Maintenance

Update when script options, backup locations, package IDs, or transfer behavior changes.

See also: [Build, Test, and Device](../build-test-device/SKILL.md).
