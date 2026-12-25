#!/usr/bin/env bash
# 自动从猫照目录生成 Meao 壁纸+循环视频并推送到手机（可被 systemd timer 定时调用）
# 猫照目录通过 MEAO_CAT_SRC 或 ~/.config/meao/cat-src（私有，不进公开仓库）提供。
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="${MEAO_CAT_SRC:-}"
if [ -z "$SRC" ] && [ -f "$HOME/.config/meao/cat-src" ]; then
  SRC="$(head -n1 "$HOME/.config/meao/cat-src")"
fi
OUT="${MEAO_OUT:-/tmp/meao-out}"
[ -n "$SRC" ] && [ -e "$SRC" ] || { echo "未配置猫照目录 (MEAO_CAT_SRC 或 ~/.config/meao/cat-src)"; exit 1; }
python3 "$HERE/meao-wallpapers.py" --src "$SRC" --out "$OUT" --video
if adb -d get-state 2>/dev/null | grep -q device; then
  adb -d shell 'mkdir -p /sdcard/Meao/wallpapers /sdcard/Meao/videos; rm -f /sdcard/Meao/wallpapers/meao_*.jpg /sdcard/Meao/videos/meao_*.mp4'
  adb -d push "$OUT/wallpapers/." /sdcard/Meao/wallpapers/ >/dev/null
  adb -d push "$OUT/videos/." /sdcard/Meao/videos/ >/dev/null
  adb -d shell 'am force-stop com.meao.launcher; am start -n com.meao.launcher/.MainActivity >/dev/null' || true
  echo "已同步到手机 /sdcard/Meao/wallpapers + videos"
else
  echo "手机未连接，只生成到 $OUT"
fi
