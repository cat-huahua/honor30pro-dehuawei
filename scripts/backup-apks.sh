#!/usr/bin/env bash
# 备份全部第三方 APK（含 split）到指定目录。仅个人备份用。
set -euo pipefail
OUT="${1:-$HOME/honor30pro-backup/apks}"
mkdir -p "$OUT" "$(dirname "$OUT")/manifests"
MAN="$(dirname "$OUT")/manifests"

adb shell 'pm list packages -3 --show-versioncode' | sed 's/package://' | tr -d '\r' > "$MAN/third_party_packages.txt"
adb shell 'pm list packages -s --show-versioncode' | sed 's/package://' | tr -d '\r' > "$MAN/system_packages.txt"

python3 - "$OUT" "$MAN/third_party_packages.txt" <<'PY'
import os, subprocess, sys
out, man = sys.argv[1], sys.argv[2]
pkgs = [l.split()[0] for l in open(man) if l.strip()]
ok = fail = 0
for i, p in enumerate(pkgs, 1):
    r = subprocess.run(['adb', 'shell', 'pm', 'path', p], capture_output=True, text=True)
    paths = [l.split(':', 1)[1].strip() for l in r.stdout.splitlines() if l.startswith('package:')]
    if not paths:
        fail += 1; continue
    d = os.path.join(out, p); os.makedirs(d, exist_ok=True)
    good = True
    for path in paths:
        name = 'base.apk' if len(paths) == 1 else path.rsplit('/', 1)[-1]
        dst = os.path.join(d, name)
        if os.path.exists(dst) and os.path.getsize(dst) > 0:
            continue
        if subprocess.run(['adb', 'pull', path, dst], capture_output=True).returncode != 0:
            good = False; break
    if good: ok += 1
    else: fail += 1
    if i % 20 == 0: print(f'{i}/{len(pkgs)} ok={ok} fail={fail}', flush=True)
print(f'DONE ok={ok} fail={fail}')
PY
