#!/usr/bin/env bash
# 伪装成 Android 15 + Google Pixel（"imposter"模式）：用 Magisk resetprop 改运行时属性，可 save/restore。
# 需要临时 root。注意：
# - Build.VERSION.* 在 zygote 启动时缓存；要软重启框架（setprop ctl.restart zygote）才对新进程生效
# - ★ 把 ro.build.version.sdk 改成 35 很危险：App 会走 SDK_INT>=33 分支调用 PackageInfoFlags.of()
#   等 Android 13+ API，真机 framework 没有 → NoSuchMethodError（华为桌面实测崩溃循环）。
#   `android15-safe` 只改 release/型号/指纹（不碰 sdk），桌面与第三方 App 正常；实测可用。
#   ./spoof-android15.sh save | android15 | restore
set -euo pipefail
ADB="${ADB:-adb}"
RP=/debug_ramdisk/resetprop
SAVE=/data/local/tmp/spoof-saved.txt
PROPS=(
  ro.build.version.release ro.build.version.release_or_codename ro.build.version.sdk
  ro.build.version.security_patch ro.build.id ro.build.display.id ro.build.description
  ro.product.manufacturer ro.product.brand ro.product.model ro.product.device ro.product.name
  ro.build.fingerprint ro.build.product ro.bootimage.build.fingerprint
)
rprop(){ $ADB shell "su -c \"$RP $1 '$2'\"" </dev/null 2>/dev/null; }
case "${1:-}" in
  save)
    T=$(mktemp); while read -r p; do v=$($ADB shell "getprop $p" </dev/null | tr -d '\r'); echo "$p=$v" >> "$T"; done < <(printf '%s\n' "${PROPS[@]}")
    $ADB push "$T" "$SAVE" >/dev/null; rm -f "$T"; echo "saved -> $SAVE";;
  android15|android15-safe)
    FP="google/shiba/shiba:15/AP4A.250105.002/12345678:user/release-keys"
    rprop ro.build.version.release 15; rprop ro.build.version.release_or_codename 15
    if [ "$1" = android15 ]; then rprop ro.build.version.sdk 35; else rprop ro.build.version.sdk 31; fi
    rprop ro.build.version.security_patch 2025-12-05
    rprop ro.build.id AP4A.250105.002; rprop ro.build.display.id AP4A.250105.002
    rprop ro.build.description "shiba-user-15-AP4A.250105.002-12345678-release-keys"
    rprop ro.product.manufacturer Google; rprop ro.product.brand google
    rprop ro.product.model "Pixel 8"; rprop ro.product.device shiba; rprop ro.product.name shiba
    rprop ro.build.fingerprint "$FP"; rprop ro.build.product shiba; rprop ro.bootimage.build.fingerprint "$FP"
    echo "android15 props set:"; for p in ro.build.version.release ro.build.version.sdk ro.product.manufacturer ro.product.model ro.build.fingerprint; do echo "  $p=$($ADB shell "getprop $p" </dev/null | tr -d '\r')"; done;;
  restore)
    T=$(mktemp); $ADB pull "$SAVE" "$T" >/dev/null 2>&1 || { echo "缺少 $SAVE，请先 save"; exit 1; }
    while IFS='=' read -r k v; do [ -n "$k" ] || continue; $ADB shell "su -c '$RP $k \"$v\"'" </dev/null >/dev/null 2>&1 || true; done < "$T"; rm -f "$T"
    echo "restored:"; for p in ro.build.version.release ro.build.version.sdk ro.product.manufacturer ro.product.model ro.build.fingerprint; do echo "  $p=$($ADB shell "getprop $p" </dev/null | tr -d '\r')"; done;;
  *) echo "usage: $0 save|android15|android15-safe|restore" >&2; exit 2;;
esac
