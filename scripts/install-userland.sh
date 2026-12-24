#!/usr/bin/env bash
# 把下载好的开源用户态 APK 用 adb install -r 装到手机（保留应用数据；Termux 升级不丢 Kali rootfs）。
# 用法: scripts/install-userland.sh [APK 目录]
# 前提: adb 在线且已解锁（首次装第三方包可能要在手机上点允许）。
set -u
DIR="${1:-$HOME/honor30pro-work/userland-apks}"
ADB="${ADB:-adb}"
ORDER=(
  com.termux_118.apk
  com.termux.api_51.apk
  com.termux.boot_7.apk
  com.termux.widget_13.apk
  com.termux.styling_29.apk
  com.termux.tasker_6.apk
  com.termux.window_15.apk
  com.offsec.nethunter.store_2026120200.apk
  com.offsec.nethunter_2026120500.apk
  com.offsec.nhterm_2026120200.apk
  com.offsec.nhvnc_13.apk
  com.offsec.nethunter.kex_11525003.apk
  Hypatia_314.apk
  RethinkDNS_arm64_703.apk
  fcitx5_arm64_112.apk
  termux-x11-default-release.apk
)
FAIL=0
for f in "${ORDER[@]}"; do
  p="$DIR/$f"
  if [ ! -f "$p" ]; then echo "[skip] $f 不存在"; FAIL=1; continue; fi
  raw="$(timeout 300 "$ADB" install -r "$p" 2>&1 | tr -d '\r')"
  if echo "$raw" | grep -q '^Success'; then
    echo "[ok]   $f"
  else
    echo "[FAIL] $f -> $(echo "$raw" | grep -v '^Performing' | tail -1)" >&2; FAIL=1
  fi
done
exit "$FAIL"
