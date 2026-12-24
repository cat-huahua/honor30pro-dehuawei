#!/usr/bin/env bash
# 从 backup-redroid.sh 生成的 .tar.gz 恢复 Redroid Android 15 到手机（需要临时 root）。
# 注意：factory reset 后 USB 调试授权/开发者选项会被重置，需要先重新打开 USB 调试、
#       确认电脑 adb 授权，再按 docs/02 恢复临时 root，然后运行本脚本。
#
# 用法: scripts/redroid/restore-redroid.sh <backup.tar.gz>
set -euo pipefail
ADB="${ADB:-adb -d}"
TAR="${1:?用法: $0 <backup.tar.gz>}"
[ -f "$TAR" ] || { echo "找不到备份: $TAR" >&2; exit 1; }
gzip -t "$TAR" || { echo "!! 不是有效的 gzip tar: $TAR" >&2; exit 1; }
echo "[1/3] 推送备份到手机"
$ADB push "$TAR" /data/local/tmp/redroid-restore.tar.gz >/dev/null
echo "[2/3] 解包到 /data/local/tmp（会覆盖 redroid/ 下已有文件）"
$ADB shell 'su -c "mkdir -p /data/local/tmp/redroid && tar -C /data/local/tmp -xzf /data/local/tmp/redroid-restore.tar.gz && rm -f /data/local/tmp/redroid-restore.tar.gz && chmod 755 /data/local/tmp/redroid/*.sh /data/local/tmp/redroid/redroid_ns /data/local/tmp/redroid/redroid_pivot 2>/dev/null; echo RESTORED"'
echo "[3/3] 完成。启动: adb -d shell 'su -c \"sh /data/local/tmp/redroid/run-redroid.sh\"'"
