#!/usr/bin/env bash
# 修复 adb 卡住 / offline / 只充电不收数：
#   1) 重启 adb server + reconnect offline
#   2) 若 USB 设备在但 offline：USBDEVFS_RESET 复位该设备（不拔线）
#   3) 若 USB 总线上压根没有 12d1/18d1：提示物理检查（线/口/充电模式）
# 用法: scripts/usb-recover.sh   （退出码 0 = adb 已恢复 device）
set -u
ADB="${ADB:-adb}"

try_adb() {
  timeout 6 "$ADB" start-server >/dev/null 2>&1
  local st
  for i in 1 2 3; do
    st="$(timeout 6 "$ADB" get-state 2>/dev/null | tr -d '\r')"
    [ "$st" = "device" ] && return 0
    timeout 6 "$ADB" reconnect offline >/dev/null 2>&1
    sleep 1
  done
  return 1
}

try_adb && { echo "[ok] adb device 在线"; "$ADB" devices -l; exit 0; }

timeout 5 "$ADB" kill-server >/dev/null 2>&1
sleep 1
try_adb && { echo "[ok] 重启 adb server 后恢复"; "$ADB" devices -l; exit 0; }

DEVLINE="$(lsusb -d 12d1:107e 2>/dev/null | head -1)"
[ -z "$DEVLINE" ] && DEVLINE="$(lsusb -d 18d1:d00d 2>/dev/null | head -1)"
if [ -n "$DEVLINE" ]; then
  echo "[info] USB 设备存在但 adb 不响应: $DEVLINE"
  BUS="$(echo "$DEVLINE" | sed -n 's/^Bus \([0-9]*\) Device \([0-9]*\).*/\1/p')"
  DEV="$(echo "$DEVLINE" | sed -n 's/^Bus \([0-9]*\) Device \([0-9]*\).*/\2/p')"
  NODE="/dev/bus/usb/$(printf '%03d' "$BUS")/$(printf '%03d' "$DEV")"
  echo "[info] 尝试 USBDEVFS_RESET $NODE"
  python3 - "$NODE" <<'PY' 2>/dev/null || true
import os,sys,fcntl
p=sys.argv[1]
fd=os.open(p, os.O_WRONLY)
fcntl.ioctl(fd, 0x5514, 0)  # USBDEVFS_RESET = _IO('U', 20)
os.close(fd)
print("[ok] USBDEVFS_RESET 已发送")
PY
  sleep 3
  try_adb && { echo "[ok] USB reset 后 adb 恢复"; "$ADB" devices -l; exit 0; }
  echo "[warn] 设备在但 adb 仍不响应。手机上操作：解锁 -> 通知栏 USB -> 选「传输文件」；"
  echo "       开发者选项 -> USB 调试 重新关开一次；仍不行则长按电源键重启手机。"
  exit 1
fi

echo "[FAIL] USB 总线上没有华为设备（12d1:107e）——手机没有在数据模式枚举："
echo "  1) 手机屏幕：解锁 -> 下拉通知栏 -> 「正在通过 USB 充电」-> 选「传输文件」/「HiSuite」；"
echo "  2) 开发者选项 -> 「默认 USB 配置」改成「传输文件」；"
echo "  3) 换一根数据线 / 换一个电脑 USB 口（别过 hub）；"
echo "  4) 手机长按电源键 10-15 秒重启。"
exit 1
