#!/usr/bin/env python3
"""Local USB tools for a paired Honor. No daemon is installed by this script."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time

BASE = Path.home() / ".local/share/honor-ssh"
KEY = Path.home() / ".ssh/honor30_usb"
PREFIX = "/data/data/com.termux/files"


def run(*args, timeout=10):
    return subprocess.run(args, check=True, timeout=timeout, stdin=subprocess.DEVNULL,
                          stdout=subprocess.PIPE, stderr=subprocess.PIPE).stdout.strip()


def device(adb, pin):
    serial = run(adb, "-d", "get-serialno")
    if not serial or serial == b"unknown" or hashlib.sha256(serial + b"\n").hexdigest() != pin:
        raise ValueError("USB device does not match local pairing")
    target = (adb, "-s", serial.decode("ascii"))
    if run(*target, "shell", "getprop ro.boot.product.hardware.sku") != b"EBG-AN10":
        raise ValueError("Unexpected hardware")
    if run(*target, "shell", "am get-current-user") != b"0":
        raise ValueError("Owner profile required")
    return target


def termux_uid(target):
    lines = run(*target, "shell", "pm list packages -U --user 0 com.termux")
    match = re.search(rb"^package:com\.termux uid:(1[0-9]{4})$", lines, re.M)
    if not match:
        raise ValueError("Termux unavailable")
    return int(match[1])


def ssh(target, command):
    user = "u0_a%d" % (termux_uid(target) - 10000)
    port = run(*target, "forward", "tcp:0", "tcp:8022").decode("ascii")
    if not port.isdigit():
        raise ValueError("Invalid forwarded port")
    try:
        return subprocess.call([
            "ssh", "-F", "/dev/null", "-o", "HostKeyAlias=honor30-usb",
            "-o", f"UserKnownHostsFile={KEY}.known_hosts", "-o", "StrictHostKeyChecking=yes",
            "-o", "IdentitiesOnly=yes", "-o", "BatchMode=yes", "-i", str(KEY),
            "-p", port, user + "@127.0.0.1", *command,
        ])
    finally:
        run(*target, "forward", "--remove", "tcp:" + port)


def check(target, recover=False):
    def listening():
        rows = run(*target, "shell", "su -c 'ss -lnt'").splitlines()
        return any(row.split()[3:4] == [b"127.0.0.1:8022"] for row in rows)

    if run(*target, "shell", "getprop sys.boot_completed") != b"1":
        return "Waiting for Honor"
    try:
        uid = run(*target, "shell", """command -v su >/dev/null && timeout 4 su -c 'id -u'""")
    except subprocess.CalledProcessError:
        return "Root unavailable"
    if uid != b"0":
        return "Root unavailable"
    if listening():
        return "Root active, USB SSH listening"
    if recover and not (BASE / "pause-ssh").exists():
        app = termux_uid(target)
        # Drop supplementary groups and capabilities before invoking any app-owned file.
        cmd = (f"su -c 'cd {PREFIX}/home && su -d -g {app} -G 3003 {app} -c "
               f'"export HOME={PREFIX}/home PREFIX={PREFIX}/usr PATH={PREFIX}/usr/bin:/system/bin '
               f'TMPDIR={PREFIX}/usr/tmp; exec .ssh/start-honor-usb"' + "'")
        try:
            run(*target, "shell", cmd)
        except subprocess.CalledProcessError:
            return "SSH unavailable"
        time.sleep(1)
        if listening():
            return "Root active, USB SSH listening"
    return "SSH recovery paused" if (BASE / "pause-ssh").exists() else "SSH unavailable"


def report(status):
    path = BASE / "status"
    if path.exists() and path.read_text().strip() == status:
        return
    path.write_text(status + "\n")
    if status in ("Root unavailable", "SSH unavailable") and sys.platform == "darwin":
        run("/usr/bin/osascript", "-e", f'display notification "{status}" with title "Honor USB"')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("status", "ssh", "monitor"))
    parser.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()
    if args.action != "ssh" and args.command:
        parser.error("Only ssh accepts a remote command")
    os.umask(0o077)
    adb = os.environ.get("ADB") or shutil.which("adb") or str(BASE / "adb")
    try:
        target = device(adb, (BASE / "device.sha256").read_text().strip())
        if args.action == "ssh":
            return ssh(target, args.command)
        status = check(target, recover=args.action == "monitor")
    except (OSError, ValueError, subprocess.SubprocessError) as exc:
        # ADB errors can include a device serial. Never log the command or stderr.
        status = "USB check unavailable (" + type(exc).__name__ + ")"
    print(status)
    if args.action == "monitor" and BASE.is_dir():
        report(status)
    return 0 if status == "Root active, USB SSH listening" else 1


if __name__ == "__main__":
    sys.exit(main())
