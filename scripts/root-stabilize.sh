#!/usr/bin/env bash
# root 会话内的"稳住"操作（每次自动/手动 root 成功后运行）：
#   - Magisk su 授权给 shell(2000) 与 Termux uid（Termux 内 AI/脚本可直接 su）
#   - 把 Termux / Termux:X11 / NetHunter 加进 Doze 白名单，防被省电杀
#   - persist.sys.root.status=0（防 HwOUC 拿 root 状态做文章）
#   - 再次确认 OTA 包 disabled
# 不能做的事：让 root 跨重启（bootloader 锁死，Magisk 是内存态 tmpfs）。
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"   # sh_ 里加 -d，只操作 USB 真机，避免误操作模拟器
sh_() { $ADB -d shell "$@" 2>/dev/null | tr -d '\r'; }
root_sh() { sh_ "su -c '$1'"; }

[ "$(root_sh 'id -u')" = "0" ] || { echo "!! 当前没有 root（先跑 ebg-temproot.sh）" >&2; exit 1; }
TU="$(root_sh 'stat -c %u /data/data/com.termux')"
echo "Termux uid = ${TU:-?}"

root_sh "magisk --sqlite \"INSERT OR REPLACE INTO policies(uid,policy,until,logging,notification) VALUES(2000,2,0,1,1)\""
[ -n "${TU:-}" ] && root_sh "magisk --sqlite \"INSERT OR REPLACE INTO policies(uid,policy,until,logging,notification) VALUES($TU,2,0,1,1)\""
MU="$(root_sh 'stat -c %u /data/data/com.meao.launcher')"
echo "Meao uid = ${MU:-?}"
[ -n "${MU:-}" ] && root_sh "magisk --sqlite \"INSERT OR REPLACE INTO policies(uid,policy,until,logging,notification) VALUES($MU,2,0,1,1)\""
echo "-- su policies:"; root_sh 'magisk --sqlite "SELECT uid,policy FROM policies"'
# Meao 悬浮窗（晕车模式）权限 + 系统级广告拦截（Private DNS）
sh_ 'appops set com.meao.launcher SYSTEM_ALERT_WINDOW allow; appops set com.meao.launcher GET_USAGE_STATS allow; appops set com.meao.launcher POST_NOTIFICATION allow' >/dev/null 2>&1 || true
sh_ 'settings put global private_dns_mode hostname; settings put global private_dns_specifier dns.adguard-dns.com' >/dev/null 2>&1 || true
# 系统三键导航 + 去掉全局强制沉浸：Meao 界面用自身沉浸隐藏宿主栏，避免手势上滑弹出华为最近任务/桌面
sh_ 'settings put secure navigation_mode 0; settings put secure secure_gesture_navigation 0; settings put secure secure_gesture_navigation_normal 0; settings delete global policy_control' >/dev/null 2>&1 || true
# 浅色模式（Android 15 / Pixel 风）
sh_ 'cmd uimode night no' >/dev/null 2>&1 || true

for p in com.termux com.termux.x11 com.offsec.nethunter com.termux.boot com.termux.api; do
  root_sh "cmd deviceidle whitelist +$p" >/dev/null 2>&1 && echo "[ok] doze whitelist +$p"
done

root_sh 'resetprop persist.sys.root.status 0' || sh_ 'setprop persist.sys.root.status 0'
# 关闭华为 anti-filling/anti-mal 保护开关（否则 pm disable-user 华为桌面/手机管家会被拒）
root_sh 'resetprop ro.product.antimal_protection false' >/dev/null 2>&1 || true
# 重新应用 Android 15 安全伪装（属性重启会丢；不重启 zygote，不会触发 dexopt）
if [ -x "$HERE/spoof-android15.sh" ]; then
  ADB="$ADB -d" bash "$HERE/spoof-android15.sh" android15-safe >/dev/null 2>&1 && echo "[ok] android15-safe 伪装已应用" || true
fi
for p in com.huawei.android.hwouc com.huawei.hms.dupdateengine com.huawei.android.hwupgradeguide; do
  st="$(root_sh "dumpsys package $p | grep -m1 enabled= | sed 's/.*enabled=/enabled=/'")"
  case "$st" in
    *enabled=2*|*enabled=3*|*enabled=4*) echo "[ok] $p 已禁用 ($st)";;
    *) root_sh "pm disable-user --user 0 $p" >/dev/null 2>&1; echo "[fix] 已禁用 $p";;
  esac
done
echo "root-stabilize 完成（重启后仍需重新 root；见 scripts/root-watch.sh 自动重跑）"
