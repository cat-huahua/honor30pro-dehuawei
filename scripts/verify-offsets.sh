#!/usr/bin/env bash
# root 后偏移自检：/proc/kallsyms 5 锚点 vs EBG-AN00 target.h 基线
# 用法: ./verify-offsets.sh [hu|su]   (默认 su；未装 Magisk 时用 hu)
set -euo pipefail
ADB="${ADB:-adb}"
HOW="${1:-su}"

run_root() {
  if [ "$HOW" = hu ]; then "$ADB" shell "/data/local/tmp/hu -c \"$1\"" 2>&1 | tr -d '\r'
  else "$ADB" shell "su -c \"$1\"" 2>&1 | tr -d '\r'; fi
}

# 锚点：name:期望偏移（相对 _text），来自 EBG-AN00 / 5.10.43 / build 2025-11-27
ANCHORS="security_hook_heads:26209f8 ashmem_misc:3b030f8 ashmem_fops:2ed2bd0 init_cred:34a46a8 selinux_state:3e13ae8"

CMD='OLD=$(cat /proc/sys/kernel/kptr_restrict 2>/dev/null || echo 2); echo 0 > /proc/sys/kernel/kptr_restrict; echo TEXT=$(grep -m1 " _text$" /proc/kallsyms | cut -d" " -f1)'
for kv in $ANCHORS; do
  n=${kv%%:*}
  CMD="$CMD; echo SYM_$n=\$(grep -m1 ' $n\$' /proc/kallsyms | cut -d' ' -f1)"
done
CMD="$CMD; echo \$OLD > /proc/sys/kernel/kptr_restrict"

OUT="$(run_root "$CMD")"
echo "$OUT"
TEXT="$(printf '%s\n' "$OUT" | sed -n 's/^TEXT=//p' | head -1)"
[ -n "$TEXT" ] && [ "$TEXT" != "0000000000000000" ] || { echo "!! 无法读取 _text（kptr_restrict 仍生效？）" >&2; exit 3; }
ok=0; total=0
for kv in $ANCHORS; do
  n=${kv%%:*}; exp=${kv##*:}
  addr="$(printf '%s\n' "$OUT" | sed -n "s/^SYM_$n=//p" | head -1)"
  total=$((total+1))
  if [ -z "$addr" ] || [ "$addr" = "0000000000000000" ]; then echo "MISS $n"; continue; fi
  off="$(python3 -c "print('%x'%(int('$addr',16)-int('$TEXT',16)))")"
  if [ "$((16#$off))" -eq "$((16#$exp))" ]; then ok=$((ok+1)); echo "MATCH $n 0x$off"; else echo "MISMATCH $n 0x$off (want 0x$exp)"; fi
done
echo "RESULT $ok/$total (text=0x$TEXT)"
[ "$ok" -eq "$total" ]
