#!/usr/bin/env bash
# 把 Redroid Android 15 全屏显示到手机屏幕上（电脑侧脚本）：
#   1) 等 Redroid sys.boot_completed=1
#   2) 在容器内设置 720x1560 / 320dpi、夜间模式、常亮
#   3) 启动容器内 droidVNC-NG 并自动点掉 MediaProjection "Share entire screen" 授权
#   4) 宿主机隐藏状态栏/导航栏，用 AVNC 全屏连 vnc://127.0.0.1:5900
# 依赖：宿主已装 AVNC(com.gaurav.avnc)，容器 /data 里已装 droidVNC-NG 且 AVNC 偏好已关虚拟按键。
set -u
ADB="${ADB:-adb}"
DS="$ADB -d"
GS="$ADB -s 127.0.0.1:15555"
log() { printf '[%s] %s\n' "$(date '+%F %T')" "$*"; }
g() { timeout 15 $GS shell "$@" 2>/dev/null | tr -d '\r'; }

$DS forward tcp:15555 tcp:5555 >/dev/null 2>&1 || true
$ADB connect 127.0.0.1:15555 >/dev/null 2>&1 || true

# 1) 等容器开机完成
bc=""
for i in $(seq 1 120); do
  bc="$(g getprop sys.boot_completed)"
  [ "$bc" = "1" ] && break
  if [ $((i % 15)) -eq 0 ]; then
    timeout 8 $GS root >/dev/null 2>&1 || true
    sleep 1
    $ADB connect 127.0.0.1:15555 >/dev/null 2>&1 || true
  fi
  sleep 2
done
[ "$bc" = "1" ] || { log "!! Redroid 未在 240s 内 boot_completed（bc=$bc）"; exit 1; }
timeout 8 $GS root >/dev/null 2>&1 || true
sleep 1
$ADB connect 127.0.0.1:15555 >/dev/null 2>&1 || true
log "Redroid 已启动：Android $(g getprop ro.build.version.release) / SDK $(g getprop ro.build.version.sdk)"

# 2) 分辨率与显示设置
g 'wm size 720x1560; wm density 320; cmd uimode night yes; svc power stayon true; settings put global stay_on_while_plugged_in 7; settings put system screen_off_timeout 2147483647; input keyevent KEYCODE_WAKEUP' >/dev/null

# 3) 启动 droidVNC-NG（容器内 VNC 服务，比 redroid 自带 vncserver 兼容 SwiftShader）
ui_coords() { # 在容器当前 UI 里按文字/content-desc 找控件中心坐标（输出 "x y"）
  local label="$1"
  timeout 12 $GS shell 'uiautomator dump /data/local/tmp/ui.xml' >/dev/null 2>&1 || true
  timeout 8 $GS exec-out cat /data/local/tmp/ui.xml > /tmp/redroid_ui.xml 2>/dev/null || return 1
  python3 - "$label" <<'PY'
import re, sys
label = sys.argv[1].lower()
try:
    s = open('/tmp/redroid_ui.xml', errors='ignore').read()
except Exception:
    sys.exit(1)
for m in re.finditer(r'<node[^>]*>', s):
    n = m.group(0)
    t = re.search(r'text="([^"]*)"', n)
    d = re.search(r'content-desc="([^"]*)"', n)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if not b:
        continue
    vals = [(t.group(1) if t else ''), (d.group(1) if d else '')]
    if any(label == v.lower() for v in vals if v):
        print((int(b.group(1)) + int(b.group(3))) // 2, (int(b.group(2)) + int(b.group(4))) // 2)
        sys.exit(0)
sys.exit(1)
PY
}
ui_tap() { local c; c="$(ui_coords "$1" || true)"; [ -n "$c" ] && g "input tap $c" >/dev/null; }

g 'am force-stop net.christianbeier.droidvnc_ng' >/dev/null
sleep 1
g 'settings --user 0 put secure enabled_accessibility_services net.christianbeier.droidvnc_ng/.InputService; settings --user 0 put secure accessibility_enabled 1' >/dev/null
sleep 1
g 'am start -n net.christianbeier.droidvnc_ng/.MainActivity' >/dev/null
sleep 3
# 滚到底部让 START 按钮出现，再按控件文字点击；反复尝试直到出现 MediaProjection 授权框
for i in 1 2 3 4 5 6; do
  if [ -n "$(ui_coords 'SHARE SCREEN' || true)" ]; then
    ui_tap 'SHARE SCREEN'
    break
  fi
  if [ -n "$(ui_coords START || true)" ]; then
    log "点击 droidVNC START（第 $i 次）"
    ui_tap START
    sleep 2
  else
    g 'input swipe 360 1300 360 250 700' >/dev/null
    sleep 2
  fi
done
sleep 3
# 等 VNC 端口 5900 监听（/proc/net/tcp* 里的十六进制端口 170C）
ok=0
for i in $(seq 1 30); do
  if $DS shell 'su -c "grep -qi \":170C \" /proc/net/tcp /proc/net/tcp6 2>/dev/null && echo yes"' 2>/dev/null | grep -q yes; then ok=1; break; fi
  sleep 1
done
if [ "$ok" != "1" ]; then
  log "!! droidVNC 没有监听 5900，检查容器内权限/授权"
  exit 2
fi
log "droidVNC 5900 已就绪"

# 4) Redroid 回桌面，宿主全屏显示
g 'input keyevent KEYCODE_HOME' >/dev/null
sleep 2
$DS shell 'settings put global policy_control immersive.full=*' >/dev/null 2>&1 || true
$DS shell 'am force-stop com.gaurav.avnc' >/dev/null 2>&1 || true
$DS shell 'am start -n com.gaurav.avnc/.UriReceiverActivity -a android.intent.action.VIEW -d "vnc://127.0.0.1:5900"' >/dev/null 2>&1 || true
sleep 3
log "手机屏幕已切换到 Redroid Android 15（AVNC 全屏）"
