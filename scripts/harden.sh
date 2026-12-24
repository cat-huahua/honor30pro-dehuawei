#!/usr/bin/env bash
# 安全体检 + 安全加固（防"真黑客"：收紧 root 授权、关调试口、清假 OTA 残留、查管理员/无障碍/更新包）。
# 用法: scripts/harden.sh            # 只体检，不改
#       scripts/harden.sh --fix      # 额外执行安全修复（不关闭 USB 调试，避免失联）
# 需要 adb；涉及 su 的项需要当前 boot 的临时 root；没有 root 时会跳过并提示。
set -u
ADB="${ADB:-adb}"
FIX=0; [ "${1:-}" = "--fix" ] && FIX=1
sh_() { "$ADB" shell "$@" 2>/dev/null | tr -d '\r'; }
root_sh() { sh_ "su -c '$1'"; }
ROOT_OK=0; [ "$(root_sh 'id -u')" = "0" ] && ROOT_OK=1
echo "== root: $([ $ROOT_OK = 1 ] && echo 已激活 || echo 未激活) =="

echo "== 1. 系统与补丁 =="
sh_ 'getprop ro.build.version.release; getprop ro.build.version.security_patch; uname -r; getprop ro.build.display.id'
echo "SELinux: $(sh_ getenforce)"

echo "== 2. 调试口 =="
echo "adb_enabled=$(sh_ 'settings get global adb_enabled') adb_wifi_enabled=$(sh_ 'settings get global adb_wifi_enabled') service.adb.tcp.port=$(sh_ 'getprop service.adb.tcp.port')"
echo "ro.debuggable=$(sh_ 'getprop ro.debuggable') ro.secure=$(sh_ 'getprop ro.secure') ro.boot.flash.locked=$(sh_ 'getprop ro.boot.flash.locked')"
if [ $FIX = 1 ]; then
  sh_ 'settings put global adb_wifi_enabled 0'
  echo "  -> 已关闭无线调试 (adb_wifi_enabled=0)；USB 调试保留（用完可在开发者选项关）"
fi

echo "== 3. Magisk su 授权表 =="
if [ $ROOT_OK = 1 ]; then
  POL="$(root_sh 'magisk --sqlite "SELECT uid,policy FROM policies"')"
  echo "$POL"
  TERMUX_UID="$(root_sh 'stat -c %u /data/data/com.termux')"
  echo "Termux uid=$TERMUX_UID（允许的 uid 应为 0 / 2000 / $TERMUX_UID）"
  if [ $FIX = 1 ]; then
    root_sh 'cp /data/adb/magisk.db /data/local/tmp/magisk.db.bak 2>/dev/null'
    root_sh "magisk --sqlite \"UPDATE policies SET policy=1 WHERE policy=2 AND uid NOT IN (0,2000,$TERMUX_UID)\""
    echo "  -> 已把其它 uid 的 su 允许改成拒绝（备份 /data/local/tmp/magisk.db.bak）"
    root_sh 'magisk --sqlite "SELECT uid,policy FROM policies"'
  fi
else echo "  (无 root，跳过)"; fi

echo "== 4. 假 OTA 残留检查 =="
echo "bind mounts(hosts/cacerts): $(sh_ 'mount | grep -E "hosts|cacerts" || echo 无')"
echo "iptables nat 8443/8080: $(root_sh 'iptables -t nat -S OUTPUT 2>/dev/null | grep -E "8443|8080" || echo 无')"
echo "system hosts sha256: $(root_sh 'sha256sum /system/etc/hosts' | awk '{print $1}')"
BKS=/data/user_de/0/com.huawei.android.hwouc/files/aegis/hmsrootcas.bks
BKS_SHA="$(root_sh "sha256sum $BKS" | awk '{print $1}')"
echo "HwOUC hmsrootcas.bks sha256: $BKS_SHA (原厂=52572939bffe5f45d1a6286edc98283466df60c5eb38fafaeade3655d614290e)"
if [ $FIX = 1 ] && [ "$BKS_SHA" != "52572939bffe5f45d1a6286edc98283466df60c5eb38fafaeade3655d614290e" ]; then
  if root_sh 'test -f /data/local/tmp/fakeota/hmsrootcas.bks.orig'; then
    root_sh "cp /data/local/tmp/fakeota/hmsrootcas.bks.orig $BKS && chmod 600 $BKS && chown \$(stat -c %u:%g $(dirname $BKS)) $BKS"
    echo "  -> 已从设备内原始备份恢复 BKS"
  else echo "  !! 设备内无原始备份；重刷/重装前不要联网更新 HwOUC" ; fi
fi
echo "假 CA 文件残留: $(root_sh 'ls /system/etc/security/cacerts/da8a5e56.0 /data/local/tmp/fakeota 2>/dev/null || echo 无')"

echo "== 5. 更新/OTA 包状态（应全部 disabled） =="
for p in com.huawei.android.hwouc com.huawei.hms.dupdateengine com.huawei.android.hwupgradeguide; do
  echo "$p: $(sh_ "dumpsys package $p | grep -m1 enabled= | sed 's/.*enabled=/enabled=/'")"
done

echo "== 6. 高危权限面（设备管理员 / 无障碍 / 通知监听 / 安装来源） =="
echo "-- device admins:"; sh_ 'dumpsys device_policy | grep -E "Active admin|Package" | head -20'
echo "-- accessibility:"; sh_ 'settings get secure enabled_accessibility_services; settings get secure accessibility_enabled'
echo "-- notification listeners:"; sh_ 'settings get secure enabled_notification_listeners'
echo "-- install sources:"; sh_ 'settings get secure install_non_market_apps; settings get global package_verifier_user_consent'
echo "-- 屏幕锁:"; sh_ 'locksettings get-disabled; dumpsys trust | grep -m2 -iE "secure lock|deviceLocked|Strong"'

echo "== 7. 第三方包数量 =="
sh_ 'pm list packages -3 | wc -l'
echo "== 体检结束 =="
