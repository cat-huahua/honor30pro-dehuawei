#!/usr/bin/env bash
# 交叉编译 redroid 用的两个静态 ARM64 小工具（无 libc、无 NDK 依赖，只要 clang + lld）
#   redroid_ns      unshare/私有 mount namespace + memcg 归组 + 900s 看门狗 + kill switch
#   redroid_pivot   pivot_root + 禁 CAP_SYS_BOOT + seccomp 拦掉 reboot 系统调用
# 用法: CLANG=clang-18 scripts/redroid/build.sh [输出目录，默认当前目录]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-$PWD}"
CLANG="${CLANG:-clang-18}"
CC_CMD=("$CLANG" --target=aarch64-linux-gnu -Os -static -nostdlib
        -fno-stack-protector -fno-builtin -fno-pie -fuse-ld=lld -Wl,-e,_start)
"${CC_CMD[@]}" -o "$OUT/redroid_ns"    "$HERE/redroid_ns.c"
"${CC_CMD[@]}" -o "$OUT/redroid_pivot" "$HERE/redroid_pivot.c"
echo "built: $OUT/redroid_ns $OUT/redroid_pivot"
