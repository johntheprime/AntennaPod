#!/usr/bin/env python3
import argparse
import os
import shlex
import sqlite3
import subprocess
import sys
import tempfile
import time
from pathlib import Path

DEFAULT_PACKAGE = "de.danoeh.antennapod.debug"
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
    conn.close()
    if integrity != "ok":
        raise RuntimeError(f"Database integrity check failed for {package}: {integrity}")


def add_downloaded_to_queue(db_path, order):
    order_sql = {
        "downloaded": "m.downloaded ASC, i.pubDate ASC, i.id ASC",
        "pubdate": "i.pubDate ASC, i.id ASC",
    }[order]
    conn = sqlite3.connect(db_path)
    conn.row_factory = sqlite3.Row
    queue_before = conn.execute("SELECT COUNT(*) FROM Queue").fetchone()[0]
    downloaded_count = conn.execute(
        """
        SELECT COUNT(DISTINCT i.id)
        FROM FeedMedia m
        JOIN FeedItems i ON m.feeditem = i.id
        WHERE m.downloaded > 0
        """
    ).fetchone()[0]
    existing_downloaded = conn.execute(
        """
        SELECT COUNT(DISTINCT i.id)
        FROM FeedMedia m
        JOIN FeedItems i ON m.feeditem = i.id
        JOIN Queue q ON q.feeditem = i.id
        WHERE m.downloaded > 0
        """
    ).fetchone()[0]
    next_id = conn.execute("SELECT COALESCE(MAX(id), -1) + 1 FROM Queue").fetchone()[0]
    rows = conn.execute(
        f"""
        SELECT i.id AS feeditem, i.feed AS feed, i.title AS title, f.title AS feed_title, m.downloaded AS downloaded
        FROM FeedMedia m
        JOIN FeedItems i ON m.feeditem = i.id
        JOIN Feeds f ON i.feed = f.id
        WHERE m.downloaded > 0
          AND NOT EXISTS (SELECT 1 FROM Queue q WHERE q.feeditem = i.id)
        ORDER BY {order_sql}
        """
    ).fetchall()
    added = []
    seen = set()
    for row in rows:
        feeditem = row["feeditem"]
        if feeditem in seen:
            continue
        seen.add(feeditem)
        conn.execute(
            "INSERT INTO Queue (id, feeditem, feed) VALUES (?, ?, ?)",
            (next_id, feeditem, row["feed"]),
        )
        next_id += 1
        added.append(row)
    conn.commit()
    integrity = conn.execute("PRAGMA integrity_check").fetchone()[0]
    queue_after = conn.execute("SELECT COUNT(*) FROM Queue").fetchone()[0]
    conn.close()
    if integrity != "ok":
        raise RuntimeError(f"Updated database integrity check failed: {integrity}")
    return {
        "queue_before": queue_before,
        "queue_after": queue_after,
        "downloaded_count": downloaded_count,
        "existing_downloaded": existing_downloaded,
        "added_count": len(added),
        "added": added,
    }


def restart_app(device, package):
    device.shell(f"monkey -p {package} 1", root=False, check=False, capture=True)


def main():
    parser = argparse.ArgumentParser(description="Append all downloaded AntennaPod episodes that are missing from the queue.")
    parser.add_argument("--serial", help="adb device serial, required if multiple devices are online")
    parser.add_argument("--package", default=DEFAULT_PACKAGE, help=f"Android package name (default: {DEFAULT_PACKAGE})")
    parser.add_argument("--order", choices=("downloaded", "pubdate"), default="downloaded", help="order in which missing downloaded episodes are appended")
    parser.add_argument("--dry-run", action="store_true", help="prepare and validate the queue update without writing anything to the device")
    args = parser.parse_args()
    serial = find_serial(args.serial)
    device = Device(serial)
    root_check = device.shell("id -u", root=True, check=False)
    if root_check.returncode != 0 or root_check.stdout.strip() != "0":
        raise RuntimeError("Root access is required on the device to read and update the app database")
    version = device.shell(
        f"dumpsys package {args.package} | grep versionName",
        root=True,
        check=False,
    ).stdout.strip()
    if not version:
        raise RuntimeError(f"Package not installed: {args.package}")
    print(f"{args.package}: {version.splitlines()[0].strip()}")
    internal_stats = device.shell(f"stat -c '%u %g' /data/data/{args.package}", root=True).stdout.split()
    app_uid, app_gid = int(internal_stats[0]), int(internal_stats[1])
    if not args.dry_run:
        device.shell(f"am force-stop {args.package}", root=True)
    with tempfile.TemporaryDirectory(prefix="antennapod-queue-") as tmp:
        tmp_path = Path(tmp)
        db_dir = tmp_path / "db"
        print("Reading database")
        pull_database(device, args.package, db_dir)
        db_path = db_dir / DB_NAME
        backup_dir = None
        if not args.dry_run:
            timestamp = time.strftime("%Y%m%d-%H%M%S")
            backup_dir = Path.home() / "AntennaPodTransferBackup" / f"queue-{timestamp}"
            backup_dir.mkdir(parents=True, exist_ok=True)
            (backup_dir / "Antennapod.db").write_bytes(db_path.read_bytes())
            print(f"Backup saved to {backup_dir}")
        summary = add_downloaded_to_queue(db_path, args.order)
        print(f"Queue: {summary['queue_before']} -> {summary['queue_after']}")
        print(f"Downloaded episodes: {summary['downloaded_count']}, already queued: {summary['existing_downloaded']}, added: {summary['added_count']}")
        for row in summary["added"][:10]:
            print(f"  + {row['feed_title']} | {row['title']}")
        if summary["added_count"] > 10:
            print(f"  ... and {summary['added_count'] - 10} more")
        if args.dry_run:
            print("Dry run completed; nothing was changed on the device")
            return
        remote_temp_db = "/data/local/tmp/antennapod_queue_Antennapod.db"
        try:
            device.adb("push", str(db_path), remote_temp_db)
            device.shell(
                " && ".join(
                    [
                        f"cat {shlex.quote(remote_temp_db)} > /data/data/{args.package}/databases/{DB_NAME}",
                        f"rm -f /data/data/{args.package}/databases/{DB_NAME}-journal /data/data/{args.package}/databases/{DB_NAME}-wal /data/data/{args.package}/databases/{DB_NAME}-shm",
                        f"chown {app_uid}:{app_gid} /data/data/{args.package}/databases/{DB_NAME}",
                        f"chmod 660 /data/data/{args.package}/databases/{DB_NAME}",
                    ]
                ),
                root=True,
            )
        finally:
            device.shell(f"rm -f {shlex.quote(remote_temp_db)}", root=True, check=False)
        restart_app(device, args.package)
        print(f"Queue updated. Backup of the previous database: {backup_dir}")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"Error: {error}", file=sys.stderr)
        sys.exit(1)
