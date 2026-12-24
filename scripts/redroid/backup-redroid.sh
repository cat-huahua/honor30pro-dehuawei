#!/usr/bin/env bash
# 把手机里的 Redroid Android 15（rootfs + data + 启动脚本/helper）备份到电脑。
# 用途：eRecovery 的 "wipe data"/factory reset 会格式化整个 userdata（包括 /data/local/tmp/redroid），
#       所以在擦除前先拉一份到电脑；擦除后再用 restore-redroid.sh 恢复。
#
# 用法: scripts/redroid/backup-redroid.sh [输出文件.tar.gz] [--data-only]
#   --data-only  只备份容器 /data（Android 15 里的应用数据/设置），跳过 2GB+ rootfs；
#                rootfs 可从 Redroid 公开镜像重新解包（见 docs/17）。
set -euo pipefail
ADB="${ADB:-adb -d}"
MODE=full
ARGS=()
for a in "$@"; do
  case "$a" in
    --data-only) MODE=data ;;
    *) ARGS+=("$a") ;;
  esac
done
OUT="${ARGS[0]:-$PWD/redroid-backup-$(date +%Y%m%d-%H%M%S).tar.gz}"
[ -d "$(dirname "$OUT")" ] || { echo "输出目录不存在: $(dirname "$OUT")" >&2; exit 1; }
echo "[1/3] 先停止容器（如果正在运行）"
$ADB shell 'su -c "sh /data/local/tmp/redroid/stop-redroid.sh" 2>/dev/null' >/dev/null || true
echo "[2/3] 打包 $MODE → $OUT"
if [ "$MODE" = data ]; then
  PATHS="redroid/data"
else
  PATHS="redroid"
fi
TMP="$OUT.part"
# 直接 exec-out 流式 tar，手机端不留临时大文件
$ADB exec-out "su -c 'tar -C /data/local/tmp -czf - $PATHS'" > "$TMP"
if ! gzip -t "$TMP" 2>/dev/null; then
  echo "!! 备份流校验失败（root 没恢复 / 传输中断？）: $TMP" >&2; exit 1
fi
mv "$TMP" "$OUT"
echo "[3/3] 完成: $(du -h "$OUT" | cut -f1)  $OUT"
