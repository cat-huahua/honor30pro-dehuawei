#!/usr/bin/env bash
# "GRUB" 选择器（用户态）：huawei 模式 ↔ 开源模式，纯 pm enable/disable-user，不删除任何数据
#   ./mode-switch.sh huawei   全部华为包启用（原厂体验，华为应用照常工作）
#   ./mode-switch.sh oss      停用清单里的华为捆绑/追踪/云服务包（开源模式）
#   ./mode-switch.sh status   查看当前停用数量
set -euo pipefail
ADB="${ADB:-adb}"
LIST="$(cd "$(dirname "$0")" && pwd)/huawei-oss-list.txt"
MODE="${1:-status}"
enabled(){ $ADB shell pm list packages -e </dev/null | tr -d '\r' | sed 's/package://'; }
case "$MODE" in
  huawei)
    while read -r p; do [ -z "$p" ] && continue
      $ADB shell "pm enable $p" </dev/null >/dev/null 2>&1 || true
    done < "$LIST"; echo "已切到 huawei 模式（全部恢复启用）";;
  oss)
    E="$(enabled)"
    while read -r p; do [ -z "$p" ] && continue
      echo "$E" | grep -qx "$p" || continue
      $ADB shell "pm disable-user --user 0 $p" </dev/null >/dev/null 2>&1 || true
    done < "$LIST"; echo "已切到 oss 模式（清单内华为包已停用，可随时切回 huawei）";;
  status)
    echo "已停用包数: $($ADB shell 'pm list packages -d' </dev/null | wc -l)";;
  *) echo "usage: $0 huawei|oss|status" >&2; exit 2;;
esac
