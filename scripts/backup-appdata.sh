#!/usr/bin/env bash
# root 后备份第三方应用内部数据（/data/data + /data/user_de/0，排除 cache）
# 用法: ./backup-appdata.sh <adb可用root命令: su|hu> <输出目录>
#   例: ./backup-appdata.sh su /mnt/vm/honor30pro-backup/appdata
set -euo pipefail
HOW="${1:-su}"; OUT="${2:-$HOME/honor30pro-backup/appdata}"
ADB="${ADB:-adb}"
mkdir -p "$OUT"
TMP=/data/local/tmp/appdata-bak
r(){ if [ "$HOW" = hu ]; then adb shell "/data/local/tmp/hu -c \"$1\""; else adb shell "su -c \"$1\""; fi; }
adb shell 'pm list packages -3' | sed 's/package://' | tr -d '\r' | sort > "$OUT/packages.txt"
r "rm -rf $TMP && mkdir -p $TMP"
while read -r pkg; do
  [ -z "$pkg" ] && continue
  r "if [ -d /data/data/$pkg ]; then tar -C /data/data -czf $TMP/$pkg.tgz --exclude=cache --exclude=code_cache $pkg; fi"
  if adb shell "test -s $TMP/$pkg.tgz" >/dev/null 2>&1; then
    adb pull "$TMP/$pkg.tgz" "$OUT/$pkg.tgz" >/dev/null
  fi
  # 外部数据目录
  r "if [ -d /data/media/0/Android/data/$pkg ]; then tar -C /data/media/0/Android/data -czf $TMP/ext_$pkg.tgz $pkg; fi"
  if adb shell "test -s $TMP/ext_$pkg.tgz" >/dev/null 2>&1; then
    adb pull "$TMP/ext_$pkg.tgz" "$OUT/ext_$pkg.tgz" >/dev/null
  fi
  r "rm -f $TMP/$pkg.tgz $TMP/ext_$pkg.tgz"
done < "$OUT/packages.txt"
echo "appdata -> $OUT ($(du -sh "$OUT" | cut -f1))"
