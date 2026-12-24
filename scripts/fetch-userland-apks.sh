#!/usr/bin/env bash
# 下载 scripts/apk-manifest.txt 里列出的开源用户态 APK 到本地目录并校验 SHA256。
# 用法: scripts/fetch-userland-apks.sh [输出目录]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-$HOME/honor30pro-work/userland-apks}"
mkdir -p "$OUT"
cd "$OUT"
grep -vE '^\s*(#|$)' "$HERE/apk-manifest.txt" | while read -r sha name url; do
  if [ -f "$name" ] && echo "$sha  $name" | sha256sum -c --status 2>/dev/null; then
    echo "[ok]   $name"; continue
  fi
  echo "[get]  $name"
  curl -fL --retry 3 --connect-timeout 20 -o "$name.part" "$url"
  mv "$name.part" "$name"
  if ! echo "$sha  $name" | sha256sum -c --status; then
    echo "[FAIL] $name SHA256 不匹配" >&2; rm -f "$name"; exit 1
  fi
  echo "[ok]   $name"
done
