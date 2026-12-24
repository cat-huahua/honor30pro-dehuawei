#!/data/data/com.termux/files/usr/bin/sh
# Termux:Boot -> 等临时 root 恢复后，启动手机内 Redroid Android 15（非华为/Lawnchair 桌面）
HOME_DIR=/data/data/com.termux/files/home
LOG="$HOME_DIR/redroid-boot.log"
REDROID=/data/local/tmp/redroid
SU=""
for s in /system/bin/su /debug_ramdisk/su /system/xbin/su su; do
  if command -v "$s" >/dev/null 2>&1 2>/dev/null || [ -x "$s" ]; then SU="$s"; break; fi
done
echo "=== $(date) Termux:Boot redroid script start (SU=$SU) ===" >> "$LOG"
if [ -z "$SU" ]; then echo "no su found" >> "$LOG"; exit 1; fi
i=0
while [ $i -lt 300 ]; do
  if "$SU" -c id 2>/dev/null | grep -q 'uid=0'; then
    echo "$(date) root ready; starting redroid" >> "$LOG"
    "$SU" -c "sh $REDROID/run-redroid.sh" >> "$LOG" 2>&1
    echo "$(date) redroid exited rc=$?" >> "$LOG"
    exit 0
  fi
  i=$((i+1)); sleep 2
done
echo "$(date) timeout waiting root (600s)" >> "$LOG"
exit 1
