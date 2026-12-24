#!/usr/bin/env bash
# 备份华为邮件（com.huawei.email）的账号/授权/邮件数据，避免换模式或日后导致掉登录。
# 需要临时 root + 用户已解锁（FBE）。产物含邮箱地址与令牌，只放私有目录，绝不进 git。
# 用法: scripts/mail-backup.sh [输出目录]
set -euo pipefail
ADB="${ADB:-adb}"
OUT="${1:-$HOME/honor30pro-notes-private/backups/mail}"
mkdir -p "$OUT"
STAMP="$(date +%Y%m%d-%H%M%S)"
TMP=/data/local/tmp/mail-backup-$STAMP
"$ADB" shell "su -c '
  rm -rf $TMP; mkdir -p $TMP
  [ -d /data/data/com.huawei.email ] && tar -czf $TMP/data_data.tgz -C /data/data com.huawei.email
  [ -d /data/user_de/0/com.huawei.email ] && tar -czf $TMP/user_de_0.tgz -C /data/user_de/0 com.huawei.email
  dumpsys account > $TMP/accounts.txt 2>/dev/null || true
  pm path com.huawei.email > $TMP/apk-path.txt 2>/dev/null || true
  ls -l $TMP > $TMP/list.txt
'"
"$ADB" pull "$TMP" "$OUT/$STAMP" >/dev/null
"$ADB" shell "su -c 'rm -rf $TMP'"
ls -lh "$OUT/$STAMP"
echo "已备份到: $OUT/$STAMP"
echo "提示: com.huawei.email 保持启用即可保留登录；不要 uninstall/disable 它，除非已确认迁移。"
