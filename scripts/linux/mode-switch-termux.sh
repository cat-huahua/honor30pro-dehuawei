#!/data/data/com.termux/files/usr/bin/bash
# 手机端"选择器"（Termux:Widget 快捷方式调用）
#   用法: mode-switch-termux.sh huawei|oss
# 前提: 已临时 root 且 Magisk 已给 Termux uid 授权 su（本 boot 有效）
set -u
SU="$(command -v su 2>/dev/null || true)"
[ -x "$SU" ] || SU=/debug_ramdisk/su
LIST=/data/local/tmp/huawei-oss-list.txt
case "${1:-}" in
  huawei) "$SU" -c "for p in \$(cat $LIST); do pm enable \$p; done >/dev/null 2>&1"; echo "切换: huawei 模式";;
  oss)    "$SU" -c "for p in \$(cat $LIST); do pm disable-user --user 0 \$p; done >/dev/null 2>&1"; echo "切换: oss 模式";;
  *) echo "usage: $0 huawei|oss"; exit 2;;
esac
