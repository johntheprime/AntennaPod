#!/usr/bin/env python3
import argparse
import os
import shlex
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import time
from pathlib import Path, PurePosixPath

DEBUG_PACKAGE = "de.danoeh.antennapod.debug"
RELEASE_PACKAGE = "de.danoeh.antennapod.opinionated"
FILES_ROOT = "/storage/emulated/0/Android/data"
DEBUG_FILES = f"{FILES_ROOT}/{DEBUG_PACKAGE}/files"
RELEASE_FILES = f"{FILES_ROOT}/{RELEASE_PACKAGE}/files"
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


def check_package(device, package):
    version = device.shell(
        f"dumpsys package {package} | grep versionName",
        root=True,
        check=False,
    ).stdout.strip()
    if not version:
        raise RuntimeError(f"Package not installed: {package}")
    return version.splitlines()[0].strip()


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


def pull_prefs(device, package):
    remote_dir = f"/data/data/{package}/shared_prefs"
    listing = device.shell(f"ls -1 {shlex.quote(remote_dir)}", root=True, check=False)
    if listing.returncode != 0:
        return {}
    result = {}
    for name in listing.stdout.splitlines():
        name = name.strip()
        if not name:
            continue
        result[name] = device.exec_out_root(f"cat {shlex.quote(remote_dir + '/' + name)}")
    return result


def path_replacements():
    return [
        (f"/storage/emulated/0/Android/data/{DEBUG_PACKAGE}/", f"/storage/emulated/0/Android/data/{RELEASE_PACKAGE}/"),
        (f"/storage/emulated/0/Android/data/{DEBUG_PACKAGE}", f"/storage/emulated/0/Android/data/{RELEASE_PACKAGE}"),
        (f"/data/user/0/{DEBUG_PACKAGE}/", f"/data/user/0/{RELEASE_PACKAGE}/"),
        (f"/data/data/{DEBUG_PACKAGE}/", f"/data/data/{RELEASE_PACKAGE}/"),
    ]


def quote_ident(name):
    return '"' + name.replace('"', '""') + '"'


def rewrite_database_paths(db_path):
    replacements = path_replacements()
    conn = sqlite3.connect(db_path)
    changed = 0
    tables = [
        row[0]
        for row in conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'"
        )
    ]
    for table in tables:
        columns = [row[1] for row in conn.execute(f"PRAGMA table_info({quote_ident(table)})")]
        for column in columns:
            q_table = quote_ident(table)
            q_column = quote_ident(column)
            for old, new in replacements:
                cursor = conn.execute(
                    f"UPDATE {q_table} SET {q_column} = replace({q_column}, ?, ?) "
                    f"WHERE typeof({q_column}) = 'text' AND {q_column} LIKE ?",
                    (old, new, f"%{old}%"),
                )
                if cursor.rowcount > 0:
                    changed += cursor.rowcount
    conn.commit()
    leftovers = 0
    for table in tables:
        columns = [row[1] for row in conn.execute(f"PRAGMA table_info({quote_ident(table)})")]
        for column in columns:
            q_table = quote_ident(table)
            q_column = quote_ident(column)
            for old, _ in replacements:
                leftovers += conn.execute(
                    f"SELECT COUNT(*) FROM {q_table} WHERE typeof({q_column}) = 'text' AND {q_column} LIKE ?",
                    (f"%{old}%",),
                ).fetchone()[0]
    conn.close()
    if leftovers:
        raise RuntimeError(f"Some database paths still reference {DEBUG_PACKAGE}: {leftovers}")
    return changed


def rewrite_prefs(prefs):
    src_default = f"{DEBUG_PACKAGE}_preferences.xml"
    dst_default = f"{RELEASE_PACKAGE}_preferences.xml"
    result = {}
    replacements = [(old.encode(), new.encode()) for old, new in path_replacements()]
    for name, data in prefs.items():
        new_name = dst_default if name == src_default else name
        if name.endswith(".xml"):
            for old, new in replacements:
                data = data.replace(old, new)
        result[new_name] = data
    return result


def database_summary(conn):
    counts = {}
    for table in ("Feeds", "FeedItems", "FeedMedia", "Queue", "Favorites", "SimpleChapters"):
        try:
            counts[table] = conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
        except sqlite3.Error:
            counts[table] = 0
    try:
        counts["downloaded"] = conn.execute("SELECT COUNT(*) FROM FeedMedia WHERE downloaded > 0").fetchone()[0]
    except sqlite3.Error:
        counts["downloaded"] = 0
    return counts


def format_summary(summary):
    return ", ".join(f"{key}={value}" for key, value in summary.items())


def source_files_stats(device):
    du = device.shell(f"du -sk {shlex.quote(DEBUG_FILES)}", root=True, check=False)
    size_kb = 0
    for line in du.stdout.splitlines():
        parts = line.split()
        if parts and parts[0].isdigit():
            size_kb = int(parts[0])
            break
    count_result = device.shell(
        f"find {shlex.quote(DEBUG_FILES)} -type f 2>/dev/null | wc -l",
        root=True,
        check=False,
    )
    file_count = int(count_result.stdout.strip()) if count_result.stdout.strip().isdigit() else 0
    return size_kb, file_count


def available_bytes(device, remote_path):
    result = device.shell(f"df -k {shlex.quote(remote_path)}", root=True, check=False)
    if result.returncode != 0:
        return None
    lines = [line for line in result.stdout.strip().splitlines() if line.strip()]
    for line in reversed(lines):
        parts = line.split()
        if len(parts) >= 4 and parts[3].isdigit():
            return int(parts[3]) * 1024
    return None


def make_backup(backup_dir, debug_db, target_db, debug_prefs, target_prefs, target_db_present):
    backup_dir.mkdir(parents=True, exist_ok=True)
    debug_dir = backup_dir / "debug"
    target_dir = backup_dir / "release"
    debug_dir.mkdir(exist_ok=True)
    target_dir.mkdir(exist_ok=True)
    shutil.copy2(debug_db, debug_dir / DB_NAME)
    if target_db_present:
        shutil.copy2(target_db, target_dir / DB_NAME)
    debug_prefs_dir = backup_dir / "debug-prefs"
    debug_prefs_dir.mkdir(exist_ok=True)
    for name, data in debug_prefs.items():
        (debug_prefs_dir / name).write_bytes(data)
    target_prefs_dir = backup_dir / "release-prefs"
    target_prefs_dir.mkdir(exist_ok=True)
    for name, data in target_prefs.items():
        (target_prefs_dir / name).write_bytes(data)


def copy_files(device, external_uid, external_gid):
    script = "\n".join(
        [
            "#!/system/bin/sh",
            "set -e",
            f"mkdir -p {shlex.quote(RELEASE_FILES)}",
            f"cp -a {shlex.quote(DEBUG_FILES + '/.')} {shlex.quote(RELEASE_FILES + '/')}",
            f"chown -R {external_uid}:{external_gid} {shlex.quote(RELEASE_FILES)}",
        ]
    ) + "\n"
    remote_script = "/data/local/tmp/antennapod_copy_files.sh"
    with tempfile.TemporaryDirectory(prefix="antennapod-copy-") as tmp:
        local_script = Path(tmp) / "copy_files.sh"
        local_script.write_text(script, encoding="utf-8")
        device.adb("push", str(local_script), remote_script)
        try:
            device.shell(f"sh {shlex.quote(remote_script)}", root=True, capture=False)
        finally:
            device.shell(f"rm -f {shlex.quote(remote_script)}", root=True, check=False)


def push_database(device, db_path, release_uid, release_gid):
    remote_temp = "/data/local/tmp/antennapod_transfer_Antennapod.db"
    target_db = f"/data/data/{RELEASE_PACKAGE}/databases/{DB_NAME}"
    database_dir = f"/data/data/{RELEASE_PACKAGE}/databases"
    try:
        device.adb("push", str(db_path), remote_temp)
        command = " && ".join(
            [
                f"mkdir -p {shlex.quote(database_dir)}",
                f"cat {shlex.quote(remote_temp)} > {shlex.quote(target_db)}",
                f"rm -f {shlex.quote(target_db + '-journal')} {shlex.quote(target_db + '-wal')} {shlex.quote(target_db + '-shm')}",
                f"chown {release_uid}:{release_gid} {shlex.quote(target_db)}",
                f"chmod 660 {shlex.quote(target_db)}",
            ]
        )
        device.shell(command, root=True)
    finally:
        device.shell(f"rm -f {shlex.quote(remote_temp)}", root=True, check=False)


def push_prefs(device, prefs, release_uid, release_gid):
    target_dir = f"/data/data/{RELEASE_PACKAGE}/shared_prefs"
    device.shell(
        f"mkdir -p {shlex.quote(target_dir)} && chown {release_uid}:{release_gid} {shlex.quote(target_dir)}",
        root=True,
    )
    with tempfile.TemporaryDirectory(prefix="antennapod-prefs-") as tmp:
        for index, (name, data) in enumerate(sorted(prefs.items())):
            local_file = Path(tmp) / name
            local_file.write_bytes(data)
            remote_temp = f"/data/local/tmp/antennapod_pref_{index}"
            try:
                device.adb("push", str(local_file), remote_temp)
                target_file = f"{target_dir}/{name}"
                command = " && ".join(
                    [
                        f"cat {shlex.quote(remote_temp)} > {shlex.quote(target_file)}",
                        f"chown {release_uid}:{release_gid} {shlex.quote(target_file)}",
                        f"chmod 660 {shlex.quote(target_file)}",
                    ]
                )
                device.shell(command, root=True)
            finally:
                device.shell(f"rm -f {shlex.quote(remote_temp)}", root=True, check=False)


def restart_app(device, package):
    device.shell(f"monkey -p {package} 1", root=False, check=False, capture=True)


def main():
    parser = argparse.ArgumentParser(
        description="Transfer all debug app data (database, preferences, downloaded media) to the release app. "
                    "The debug app data is copied, never deleted or cleared."
    )
    parser.add_argument("--serial", help="adb device serial, required if multiple devices are online")
    parser.add_argument("--dry-run", action="store_true", help="prepare and validate the transfer without writing anything to the device")
    args = parser.parse_args()

    serial = find_serial(args.serial)
    device = Device(serial)
    root_check = device.shell("id -u", root=True, check=False)
    if root_check.returncode != 0 or root_check.stdout.strip() != "0":
        raise RuntimeError("Root access is required on the device to read and write app data")

    print(f"Debug app:   {DEBUG_PACKAGE}: {check_package(device, DEBUG_PACKAGE)}")
    print(f"Release app: {RELEASE_PACKAGE}: {check_package(device, RELEASE_PACKAGE)}")

    if not remote_exists(device, f"/data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}"):
        raise RuntimeError(f"Debug database not found: /data/data/{DEBUG_PACKAGE}/databases/{DB_NAME}")
    target_db_present = remote_exists(device, f"/data/data/{RELEASE_PACKAGE}/databases/{DB_NAME}")

    if not args.dry_run:
        for package in (DEBUG_PACKAGE, RELEASE_PACKAGE):
            device.shell(f"am force-stop {package}", root=True)

    with tempfile.TemporaryDirectory(prefix="antennapod-transfer-") as tmp:
        tmp_path = Path(tmp)
        source_dir = tmp_path / "debug"
        target_dir = tmp_path / "release"
        print("Reading debug database")
        debug_version = pull_database(device, DEBUG_PACKAGE, source_dir)
        debug_db = source_dir / DB_NAME
        debug_prefs = pull_prefs(device, DEBUG_PACKAGE)
        release_prefs = pull_prefs(device, RELEASE_PACKAGE)
        target_db = target_dir / DB_NAME
        release_version = None
        if target_db_present:
            print("Reading release database")
            release_version = pull_database(device, RELEASE_PACKAGE, target_dir)
            if release_version != debug_version:
                raise RuntimeError(f"Database versions differ: debug={debug_version}, release={release_version}")
            print(f"Release database backed up before replacement; version {release_version}")

        conn = sqlite3.connect(debug_db)
        summary = database_summary(conn)
        conn.close()
        prefs_for_release = rewrite_prefs(debug_prefs)
        print(f"Debug database version: {debug_version}; {format_summary(summary)}")
        print(f"Preferences files to copy: {len(prefs_for_release)}")

        source_kb, file_count = source_files_stats(device)
        needed_bytes = source_kb * 1024
        available = available_bytes(device, FILES_ROOT)
        print(f"Debug files to copy: {file_count} files, {source_kb} KiB")
        if available is not None:
            print(f"Free space on device: {available} bytes, required: {needed_bytes} bytes")
            if available < needed_bytes:
                raise RuntimeError(f"Not enough free space on device: need {needed_bytes} bytes, available {available} bytes")

        if args.dry_run:
            rewritten = rewrite_database_paths(debug_db)
            print(f"Rewritten database path references: {rewritten}")
            print("Dry run completed; nothing was changed on the device")
            print("Source debug app data will stay untouched when the real transfer runs.")
            return

        timestamp = time.strftime("%Y%m%d-%H%M%S")
        backup_dir = Path.home() / "AntennaPodTransferBackup" / f"debug-to-release-{timestamp}"
        make_backup(backup_dir, debug_db, target_db, debug_prefs, release_prefs, target_db_present)
        print(f"Backup saved to {backup_dir}")
        rewritten = rewrite_database_paths(debug_db)
        print(f"Rewritten database path references: {rewritten}")

        debug_internal = device.shell(f"stat -c '%u %g' /data/data/{DEBUG_PACKAGE}", root=True).stdout.split()
        release_internal = device.shell(f"stat -c '%u %g' /data/data/{RELEASE_PACKAGE}", root=True).stdout.split()
        debug_uid, debug_gid = int(debug_internal[0]), int(debug_internal[1])
        release_uid, release_gid = int(release_internal[0]), int(release_internal[1])
        debug_external = device.shell(f"stat -c '%u %g' {shlex.quote(DEBUG_FILES)}", root=True).stdout.split()
        release_external = device.shell(f"stat -c '%u %g' {shlex.quote(RELEASE_FILES)}", root=True, check=False).stdout.split()
        if len(release_external) != 2:
            device.shell(f"mkdir -p {shlex.quote(RELEASE_FILES)}", root=True)
            release_external = device.shell(f"stat -c '%u %g' {shlex.quote(RELEASE_FILES)}", root=True).stdout.split()
        external_uid, external_gid = int(release_external[0]), int(release_external[1])
        print(f"Debug app uid/gid: {debug_uid}:{debug_gid}; release app uid/gid: {release_uid}:{release_gid}")
        print(f"Debug files uid/gid: {debug_external[0]}:{debug_external[1]}; release files uid/gid: {external_uid}:{external_gid}")

        print("Copying debug files to release (source debug files are kept)...")
        copy_files(device, external_uid, external_gid)
        print("Copying debug database to release")
        push_database(device, debug_db, release_uid, release_gid)
        print("Copying debug preferences to release")
        push_prefs(device, prefs_for_release, release_uid, release_gid)
        restart_app(device, RELEASE_PACKAGE)
        print("Transfer complete. Debug app data was copied and left untouched; release app is now based on debug data.")
        print(f"Backup of previous data: {backup_dir}")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"Error: {error}", file=sys.stderr)
        sys.exit(1)
