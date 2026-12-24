#!/usr/bin/env bash
# 在电脑（需 /dev/kvm + 可用磁盘）上跑真·开源 Android 15 虚拟机（AOSP/Google APIs x86_64 emulator, KVM 加速）。
# 为什么不在手机上跑：Kirin 990 没有 /dev/kvm（EL2 被 HKIP 占），QEMU TCG 跑 Android 15 极慢；
# 电脑 KVM 下约 30 秒开机，userdebug 可 `adb root`，无华为锁/无墙。
#
# 子命令:
#   setup [google_apis|default]   下载 SDK/emulator/系统镜像并创建 AVD（默认 google_apis：带 ARM64 翻译）
#   start [avd]                   启动模拟器（KVM，默认 4GB/4核）
#   lite [avd]                    轻量启动（aosp15-lite：2GB/2核/720x1280，优先宿主机 GPU）
#   stop                          关闭模拟器
#   status                        查看 adb / Android 版本 / root / ABI
#   install-apks DIR              把目录里每个包目录的 *.apk 安装进 VM（split 用 install-multiple）
#
# 环境变量: ANDROID_VM_ROOT (默认 /mnt/vm/android-sdk), ANDROID_AVD_HOME (默认 /mnt/vm/android-avd)
set -euo pipefail
SDK="${ANDROID_VM_ROOT:-/mnt/vm/android-sdk}"
AVD_HOME="${ANDROID_AVD_HOME:-/mnt/vm/android-avd}"
AVD="${AVD:-aosp15}"
export ANDROID_SDK_ROOT="$SDK" ANDROID_HOME="$SDK" ANDROID_AVD_HOME="$AVD_HOME"
ADB="$SDK/platform-tools/adb"; [ -x "$ADB" ] || ADB=adb
CMDT="$SDK/cmdline-tools/latest/bin/sdkmanager"
AVDM="$SDK/cmdline-tools/latest/bin/avdmanager"

setup() {
  local flavor="${1:-google_apis}"
  local img="system-images;android-35;${flavor};x86_64"
  mkdir -p "$SDK" "$AVD_HOME"
  if [ ! -x "$CMDT" ]; then
    local zip=/tmp/cmdtools.zip
    curl -fL --retry 3 -o "$zip" https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
    rm -rf "$SDK/.cmdtmp"; mkdir -p "$SDK/.cmdtmp"
    unzip -q -o "$zip" -d "$SDK/.cmdtmp"
    mkdir -p "$SDK/cmdline-tools"
    rm -rf "$SDK/cmdline-tools/latest"
    mv "$SDK/.cmdtmp/cmdline-tools" "$SDK/cmdline-tools/latest"
    rm -rf "$SDK/.cmdtmp" "$zip"
  fi
  yes | "$CMDT" --licenses >/dev/null 2>&1 || true
  "$CMDT" --install "platform-tools" "emulator" "$img"
  echo no | "$AVDM" create avd -n "$AVD" -k "$img" -d pixel_8 --force >/dev/null
  echo "AVD '$AVD' 已创建，镜像: $img"
}

start() {
  local avd="${1:-$AVD}"
  local memory="${VM_MEMORY:-4096}" cores="${VM_CORES:-4}" gpu="${VM_GPU:-swiftshader_indirect}"
  if "$ADB" devices | grep -q '^emulator-.*device$'; then echo "模拟器已在运行"; return 0; fi
  "$SDK/emulator/emulator" -avd "$avd" -no-snapshot -no-audio -no-boot-anim \
    -memory "$memory" -cores "$cores" -gpu "$gpu" > /tmp/emulator.log 2>&1 &
  echo $! > /tmp/emulator.pid
  echo "等待启动..."; for i in $(seq 1 60); do
    local st; st=$("$ADB" -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
    [ "$st" = "1" ] && { echo "已启动 (约 ${i}0s)"; "$ADB" -s emulator-5554 root >/dev/null 2>&1 || true; return 0; }
    sleep 1
  done
  echo "启动超时，看 /tmp/emulator.log" >&2; return 1
}

stop() { "$ADB" -s emulator-5554 emu kill >/dev/null 2>&1 || true; }
status() {
  "$ADB" -s emulator-5554 shell 'echo "release=$(getprop ro.build.version.release) sdk=$(getprop ro.build.version.sdk) type=$(getprop ro.build.type) abi=$(getprop ro.product.cpu.abilist) bridge=$(getprop ro.dalvik.vm.native.bridge)"; id' 2>&1 | tr -d '\r'
}
install_apks() {
  local dir="$1"
  for d in "$dir"/*/; do
    [ -d "$d" ] || continue
    mapfile -t apks < <(find "$d" -maxdepth 1 -name '*.apk' -type f | sort)
    [ "${#apks[@]}" -gt 0 ] || continue
    echo "== $(basename "$d") (${#apks[@]} apk)"
    if [ "${#apks[@]}" -eq 1 ]; then timeout 300 "$ADB" -s emulator-5554 install -r "${apks[0]}" 2>&1 | tail -1 || true
    else timeout 300 "$ADB" -s emulator-5554 install-multiple -r "${apks[@]}" 2>&1 | tail -1 || true; fi
  done
}

case "${1:-status}" in
  setup) setup "${2:-google_apis}";;
  start) start "${2:-$AVD}";;
  lite) VM_MEMORY=2048 VM_CORES=2 VM_GPU=host start "${2:-aosp15-lite}";;
  stop) stop;;
  status) status;;
  install-apks) install_apks "$2";;
  *) echo "usage: $0 setup [google_apis|default] | start [avd] | lite [avd] | stop | status | install-apks DIR" >&2; exit 2;;
esac
