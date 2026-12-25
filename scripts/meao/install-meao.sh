#!/usr/bin/env bash
# 把 Meao 仿 iPhone 猫猫桌面安装到手机并设为默认主屏（原生运行，不需要 AVNC/Redroid，速度快）
# 用法: MEAO_OUT=/tmp/meao-out scripts/meao/install-meao.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb -d}"
OUT="${MEAO_OUT:-/tmp/meao-out}"
APK="${MEAO_APK:-/tmp/meao.apk}"
bash "$HERE/build.sh" "$APK"
echo "[1/4] 安装 Meao APK"
$ADB install -r "$APK"
echo "[2/4] 推送猫猫壁纸/视频到 /sdcard/Meao"
$ADB shell 'mkdir -p /sdcard/Meao/wallpapers /sdcard/Meao/videos; rm -f /sdcard/Meao/wallpapers/meao_*.jpg /sdcard/Meao/videos/meao_*.mp4'
if [ -d "$OUT/wallpapers" ]; then $ADB push "$OUT/wallpapers/." /sdcard/Meao/wallpapers/ >/dev/null; fi
if [ -d "$OUT/videos" ]; then $ADB push "$OUT/videos/." /sdcard/Meao/videos/ >/dev/null; fi
$ADB shell 'pm grant com.meao.launcher android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true; pm grant com.meao.launcher android.permission.WRITE_EXTERNAL_STORAGE 2>/dev/null || true; pm grant com.meao.launcher android.permission.POST_NOTIFICATIONS 2>/dev/null || true; appops set com.meao.launcher SYSTEM_ALERT_WINDOW allow 2>/dev/null || true; appops set com.meao.launcher POST_NOTIFICATION allow 2>/dev/null || true; appops set com.meao.launcher GET_USAGE_STATS allow 2>/dev/null || true'
echo "[3/4] 系统切回三键导航 + 清除全局强制沉浸；Meao 各界面用自身沉浸隐藏宿主栏并自绘状态栏/三键栏（其他应用保留正常三键栏）"
$ADB shell 'settings put secure navigation_mode 0; settings put secure secure_gesture_navigation 0; settings put secure secure_gesture_navigation_normal 0; settings delete global policy_control; cmd uimode night no'
echo "[3.5/4] 系统级去广告 + 停用华为预装垃圾（可逆）"
bash "$HERE/debloat-adblock.sh" || true
echo "[4/4] 设为默认主屏并启动"
$ADB shell 'cmd package set-home-activity --user 0 com.meao.launcher/.MainActivity 2>/dev/null || cmd package set-home-activity com.meao.launcher/.MainActivity 2>/dev/null || true'
$ADB shell 'am force-stop com.gaurav.avnc 2>/dev/null || true'
$ADB shell 'cmd notification allow_dnd com.meao.launcher 2>/dev/null || true; settings put secure enabled_notification_policy_access_packages com.meao.launcher 2>/dev/null || true'
$ADB shell 'am start -a android.intent.action.MAIN -c android.intent.category.HOME' >/dev/null
echo "Meao 已安装/启动"
