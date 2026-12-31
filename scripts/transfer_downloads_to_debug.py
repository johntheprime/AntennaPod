#!/usr/bin/env python3
import argparse
import os
import shlex
import sqlite3
import subprocess
import sys
import tempfile
import time
from pathlib import Path, PurePosixPath

RELEASE_PACKAGE = "de.danoeh.antennapod.opinionated"
DEBUG_PACKAGE = "de.danoeh.antennapod.debug"
FILES_ROOT = "/storage/emulated/0/Android/data"
RELEASE_FILES = f"{FILES_ROOT}/{RELEASE_PACKAGE}/files"
DEBUG_FILES = f"{FILES_ROOT}/{DEBUG_PACKAGE}/files"
DB_NAME = "Antennapod.db"


class Device:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *args, check=True, capture=True, text=True):
        return subprocess.run(
            ["adb", "-s", self.serial, *args],
            check=check,
            capture_output=capture,
            text=text,
        )

    def shell(self, command, root=False, check=True, capture=True, text=True):
        if root:
            command = f"su -c {shlex.quote(command)}"
        return self.adb("shell", command, check=check, capture=capture, text=text)

    def exec_out_root(self, command, check=True):
        full = f"su -c {shlex.quote(command)}"
        return subprocess.run(
            ["adb", "-s", self.serial, "exec-out", full],
            check=check,
            capture_output=True,
        ).stdout


def find_serial(requested):
    if requested:
        return requested
    env_serial = os.environ.get("ANDROID_SERIAL")
    if env_serial:
        return env_serial
    result = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True)
    devices = []
    for line in result.stdout.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            devices.append(parts[0])
    if not devices:
        raise RuntimeError("No online adb device found")
    if len(devices) > 1:
        raise RuntimeError("Multiple online adb devices found; pass --serial or set ANDROID_SERIAL: " + ", ".join(devices))
    return devices[0]


def remote_exists(device, path):
    return device.shell(f"test -e {shlex.quote(path)}", root=True, check=False).returncode == 0


def pull_database(device, package, dest_dir):
    dest_dir.mkdir(parents=True, exist_ok=True)
    remote_dir = f"/data/data/{package}/databases"
    main = dest_dir / DB_NAME
    main.write_bytes(device.exec_out_root(f"cat {shlex.quote(remote_dir + '/' + DB_NAME)}"))
    for suffix in ("-journal", "-wal", "-shm"):
        remote = f"{remote_dir}/{DB_NAME}{suffix}"
        if remote_exists(device, remote):
            (dest_dir / (DB_NAME + suffix)).write_bytes(device.exec_out_root(f"cat {shlex.quote(remote)}"))
    conn = sqlite3.connect(main)
    integrity = conn.execute("PRAGMA integrity_check").fetchone()[0]
    version = conn.execute("PRAGMA user_version").fetchone()[0]
    conn.close()
    if integrity != "ok":
        raise RuntimeError(f"Database integrity check failed for {package}: {integrity}")
    return version


def rewrite_path(value, old_prefix, new_prefix):
    if isinstance(value, str) and value.startswith(old_prefix):
        return new_prefix + value[len(old_prefix):]
    return value


def unique_path(path, used_paths):
    if path not in used_paths:
        return path
    parsed = PurePosixPath(path)
    index = 1
    while True:
        candidate = str(parsed.with_name(f"{parsed.stem}.transfer{index}{parsed.suffix}"))
        if candidate not in used_paths:
            return candidate
        index += 1


def insert_row(conn, table, values):
    columns = list(values.keys())
    column_sql = ",".join(f'"{column}"' for column in columns)
    placeholder_sql = ",".join("?" for _ in columns)
    cursor = conn.execute(
        f'INSERT INTO "{table}" ({column_sql}) VALUES ({placeholder_sql})',
        [values[column] for column in columns],
    )
    return cursor.lastrowid


def merge_release_downloads(device, source_db, target_db):
    source_prefix = RELEASE_FILES + "/"
    target_prefix = DEBUG_FILES + "/"
    conn_source = sqlite3.connect(source_db)
    conn_source.row_factory = sqlite3.Row
    conn_target = sqlite3.connect(target_db)
    conn_target.row_factory = sqlite3.Row
    used_media_paths = {
        row[0]
        for row in conn_target.execute("SELECT file_url FROM FeedMedia WHERE file_url IS NOT NULL AND file_url != ''")
    }
    used_feed_paths = {
        row[0]
        for row in conn_target.execute("SELECT file_url FROM Feeds WHERE file_url IS NOT NULL AND file_url != ''")
    }
    copy_tasks = []
    existing_release_files = None
    find_result = device.shell(f"find {shlex.quote(RELEASE_FILES + '/media')} -type f", root=True, check=False)
    if find_result.returncode == 0:
        existing_release_files = {line.strip() for line in find_result.stdout.splitlines() if line.strip()}
    added_feeds = 0
    reused_feeds = 0
    added_items = 0
    skipped_items = 0
    added_media = 0
    copied_downloads = 0
    copied_transcripts = 0
    copied_chapters = 0
    copied_bytes = 0
    missing_downloads = 0
    feeds = conn_source.execute(
        """
        SELECT * FROM Feeds
        WHERE id IN (
            SELECT DISTINCT i.feed
            FROM FeedMedia m
            JOIN FeedItems i ON m.feeditem = i.id
            WHERE m.downloaded > 0
        )
        ORDER BY id
        """
    ).fetchall()
    for feed_row in feeds:
        feed = dict(feed_row)
        old_feed_id = feed.pop("id")
        existing_feed = None
        if feed.get("download_url"):
            existing_feed = conn_target.execute(
                "SELECT id FROM Feeds WHERE download_url = ?",
                (feed["download_url"],),
            ).fetchone()
        if existing_feed:
            new_feed_id = existing_feed[0]
            reused_feeds += 1
            feed_is_new = False
        else:
            old_file_url = feed.get("file_url")
            new_file_url = rewrite_path(old_file_url, source_prefix, target_prefix)
            if new_file_url and new_file_url != old_file_url:
                if old_file_url and remote_exists(device, old_file_url):
                    new_file_url = unique_path(new_file_url, used_feed_paths)
                    used_feed_paths.add(new_file_url)
                    copy_tasks.append((old_file_url, new_file_url))
                else:
                    new_file_url = None
            elif new_file_url:
                new_file_url = unique_path(new_file_url, used_feed_paths)
                used_feed_paths.add(new_file_url)
            feed["file_url"] = new_file_url
            new_feed_id = insert_row(conn_target, "Feeds", feed)
            added_feeds += 1
            feed_is_new = True
        items = conn_source.execute(
            "SELECT * FROM FeedItems WHERE feed = ? ORDER BY id",
            (old_feed_id,),
        ).fetchall()
        for item_row in items:
            item = dict(item_row)
            old_item_id = item.pop("id")
            existing_item = None
            if not feed_is_new:
                if item.get("item_identifier"):
                    existing_item = conn_target.execute(
                        "SELECT id FROM FeedItems WHERE feed = ? AND item_identifier = ?",
                        (new_feed_id, item["item_identifier"]),
                    ).fetchone()
                if existing_item is None and item.get("link"):
                    existing_item = conn_target.execute(
                        "SELECT id FROM FeedItems WHERE feed = ? AND link = ?",
                        (new_feed_id, item["link"]),
                    ).fetchone()
            if existing_item is not None:
                skipped_items += 1
                continue
            old_item_media_id = item.get("media")
            item["feed"] = new_feed_id
            item["media"] = None
            new_item_id = insert_row(conn_target, "FeedItems", item)
            added_items += 1
            media_rows = conn_source.execute(
                "SELECT * FROM FeedMedia WHERE feeditem = ? ORDER BY id",
                (old_item_id,),
            ).fetchall()
            media_id_map = {}
            for media_row in media_rows:
                media = dict(media_row)
                old_media_id = media.pop("id")
                old_file_url = media.get("file_url")
                new_file_url = rewrite_path(old_file_url, source_prefix, target_prefix)
                if new_file_url:
                    new_file_url = unique_path(new_file_url, used_media_paths)
                    used_media_paths.add(new_file_url)
                media["feeditem"] = new_item_id
                media["file_url"] = new_file_url
                if media.get("downloaded", 0) and media.get("downloaded", 0) > 0:
                    source_exists = existing_release_files is None or old_file_url in existing_release_files
                    if old_file_url and old_file_url.startswith(RELEASE_FILES + "/") and new_file_url and source_exists:
                        copy_tasks.append((old_file_url, new_file_url))
                        copied_downloads += 1
                        copied_bytes += media.get("filesize") or 0
                        if old_file_url + ".transcript" in (existing_release_files or set()):
                            transcript_dest = new_file_url + ".transcript"
                            used_media_paths.add(transcript_dest)
                            copy_tasks.append((old_file_url + ".transcript", transcript_dest))
                            copied_transcripts += 1
                    elif old_file_url and old_file_url.startswith(RELEASE_FILES + "/") and not source_exists:
                        print(f"Warning: skipping missing downloaded file: {old_file_url}", file=sys.stderr)
                        media["downloaded"] = 0
                        media["file_url"] = None
                        missing_downloads += 1
                    elif old_file_url and not old_file_url.startswith("content://"):
                        print(f"Warning: keeping non-standard download path without copying: {old_file_url}", file=sys.stderr)
                new_media_id = insert_row(conn_target, "FeedMedia", media)
                media_id_map[old_media_id] = new_media_id
                added_media += 1
            mapped_item_media = media_id_map.get(old_item_media_id)
            if mapped_item_media is None and media_id_map:
                mapped_item_media = next(iter(media_id_map.values()))
            if mapped_item_media is not None:
                conn_target.execute(
                    "UPDATE FeedItems SET media = ? WHERE id = ?",
                    (mapped_item_media, new_item_id),
                )
            chapters = conn_source.execute(
                "SELECT * FROM SimpleChapters WHERE feeditem = ? ORDER BY id",
                (old_item_id,),
            ).fetchall()
            for chapter_row in chapters:
                chapter = dict(chapter_row)
                chapter.pop("id")
                chapter["feeditem"] = new_item_id
                insert_row(conn_target, "SimpleChapters", chapter)
                copied_chapters += 1
    conn_target.commit()
    integrity = conn_target.execute("PRAGMA integrity_check").fetchone()[0]
    conn_target.close()
    conn_source.close()
    if integrity != "ok":
        raise RuntimeError(f"Merged database integrity check failed: {integrity}")
    return {
        "added_feeds": added_feeds,
        "reused_feeds": reused_feeds,
        "added_items": added_items,
        "skipped_items": skipped_items,
        "added_media": added_media,
        "copied_downloads": copied_downloads,
        "copied_transcripts": copied_transcripts,
        "missing_downloads": missing_downloads,
        "copied_chapters": copied_chapters,
        "copied_bytes": copied_bytes,
        "copy_tasks": copy_tasks,
    }


def make_copy_script(copy_tasks, external_uid, external_gid):
    lines = ["#!/system/bin/sh", "set -e"]
    for source, destination in copy_tasks:
        lines.append(f"if [ ! -f {shlex.quote(source)} ]; then echo {shlex.quote('Missing source file: ' + source)} >&2; exit 1; fi")
        lines.append(f"echo {shlex.quote('Copying ' + destination)}")
        lines.append(f"mkdir -p {shlex.quote(str(PurePosixPath(destination).parent))}")
        lines.append(f"cp -f {shlex.quote(source)} {shlex.quote(destination)}")
        lines.append(f"chmod 660 {shlex.quote(destination)}")
    lines.append(f"chown -R {external_uid}:{external_gid} {shlex.quote(DEBUG_FILES + '/media')}")
    lines.append(f"chown -R {external_uid}:{external_gid} {shlex.quote(DEBUG_FILES + '/cache')}")
    return "\n".join(lines) + "\n"


def check_free_space(device, needed_bytes):
    result = device.shell(f"df -k {shlex.quote(DEBUG_FILES)}", root=True, check=False)
    if result.returncode != 0:
        return
    lines = [line for line in result.stdout.strip().splitlines() if line.strip()]
    for line in reversed(lines):
        parts = line.split()
        if len(parts) >= 4 and parts[3].isdigit():
            available = int(parts[3]) * 1024
            if available < needed_bytes:
                raise RuntimeError(f"Not enough free space on device: need {needed_bytes} bytes, available {available} bytes")
            return


def restart_app(device, package):
    device.shell(f"monkey -p {package} 1", root=False, check=False, capture=True)


def main():
    parser = argparse.ArgumentParser(description="Copy downloaded episodes from the AntennaPod release app to the debug app.")
    parser.add_argument("--serial", help="adb device serial, required if multiple devices are online")
    parser.add_argument("--dry-run", action="store_true", help="prepare and validate the merge without writing anything to the device")
    args = parser.parse_args()
    serial = find_serial(args.serial)
    device = Device(serial)
    root_check = device.shell("id -u", root=True, check=False)
    if root_check.returncode != 0 or root_check.stdout.strip() != "0":
        raise RuntimeError("Root access is required on the device to read both apps' internal databases")
    for package in (RELEASE_PACKAGE, DEBUG_PACKAGE):
        version = device.shell(
            f"dumpsys package {package} | grep versionName",
            root=True,
            check=False,
        ).stdout.strip()
        if not version:
            raise RuntimeError(f"Package not installed: {package}")
        print(f"{package}: {version.splitlines()[0].strip()}")
    internal_stats = device.shell(f"stat -c '%u %g' /data/data/{DEBUG_PACKAGE}", root=True).stdout.split()
    external_stats = device.shell(f"stat -c '%u %g' {shlex.quote(DEBUG_FILES + '/media')}", root=True).stdout.split()
    debug_uid, debug_gid = int(internal_stats[0]), int(internal_stats[1])
    external_uid, external_gid = int(external_stats[0]), int(external_stats[1])
    if not args.dry_run:
        for package in (RELEASE_PACKAGE, DEBUG_PACKAGE):
            device.shell(f"am force-stop {package}", root=True)
    with tempfile.TemporaryDirectory(prefix="antennapod-transfer-") as tmp:
        tmp_path = Path(tmp)
        source_dir = tmp_path / "release"
        target_dir = tmp_path / "debug"
        print("Reading release database")
        source_version = pull_database(device, RELEASE_PACKAGE, source_dir)
        print("Reading debug database")
        target_version = pull_database(device, DEBUG_PACKAGE, target_dir)
        if source_version != target_version:
            raise RuntimeError(f"Database versions differ: release={source_version}, debug={target_version}")
        backup_dir = None
        if not args.dry_run:
            timestamp = time.strftime("%Y%m%d-%H%M%S")
            backup_dir = Path.home() / "AntennaPodTransferBackup" / timestamp
            backup_dir.mkdir(parents=True, exist_ok=True)
            (backup_dir / "release-Antennapod.db").write_bytes((source_dir / DB_NAME).read_bytes())
            (backup_dir / "debug-Antennapod.db").write_bytes((target_dir / DB_NAME).read_bytes())
            print(f"Backup saved to {backup_dir}")
        source_db = source_dir / DB_NAME
        target_db = target_dir / DB_NAME
        summary = merge_release_downloads(device, source_db, target_db)
        print(f"Feeds added: {summary['added_feeds']}, reused: {summary['reused_feeds']}")
        print(f"Episodes added: {summary['added_items']}, skipped: {summary['skipped_items']}")
        print(f"Downloaded episodes to copy: {summary['copied_downloads']} ({summary['copied_bytes']} bytes)")
        print(f"Transcripts to copy: {summary['copied_transcripts']}, missing source files skipped: {summary['missing_downloads']}")
        print(f"Chapters copied: {summary['copied_chapters']}")
        if args.dry_run:
            print("Dry run completed; nothing was changed on the device")
            return
        check_free_space(device, summary["copied_bytes"])
        copy_script = make_copy_script(summary["copy_tasks"], external_uid, external_gid)
        local_copy_script = tmp_path / "copy_files.sh"
        local_copy_script.write_text(copy_script, encoding="utf-8")
        remote_copy_script = "/data/local/tmp/antennapod_transfer_copy.sh"
        remote_transfer_db = "/data/local/tmp/antennapod_transfer_Antennapod.db"
        print("Copying files on device")
        try:
            device.adb("push", str(local_copy_script), remote_copy_script)
            device.shell(f"sh {shlex.quote(remote_copy_script)}", root=True, capture=False)
            device.adb("push", str(target_db), remote_transfer_db)
            device.shell(
                " && ".join(
                    [
                        f"cat {shlex.quote(remote_transfer_db)} > /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}",
                        f"rm -f /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}-journal /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}-wal /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}-shm",
                        f"chown {debug_uid}:{debug_gid} /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}",
                        f"chmod 660 /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}",
                    ]
                ),
                root=True,
            )
        finally:
            device.shell(f"rm -f {shlex.quote(remote_copy_script)} {shlex.quote(remote_transfer_db)}", root=True, check=False)
        restart_app(device, DEBUG_PACKAGE)
        print(f"Transfer complete. Debug app data updated; release app data was not modified.")
        print(f"Backup of the previous debug database: {backup_dir}")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"Error: {error}", file=sys.stderr)
        sys.exit(1)
