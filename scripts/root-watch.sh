#!/usr/bin/env bash
# root-watch.sh —— 让"每次重启后的临时 root"自动回来（电脑侧看门狗）
#
# 原理：临时 root 只活在内存里（bootloader 锁死，无法持久化）。本脚本在电脑上常驻：
#   - 一旦 adb 上线但 `su -c id` 不是 uid=0 → 自动执行 ebg-temproot.sh（它会重启→提权→Magisk）
#   - root 就绪后自动跑 root-stabilize.sh（Termux su 授权、Doze 白名单、禁 OTA）
#   - adb offline 时自动 usb-recover.sh（adb reconnect / USB reset）
# 只要手机还插在这台电脑上，重启后约 3–4 分钟 root 自动恢复，无需人工。
#
# 用法:
#   scripts/root-watch.sh             # 前台常驻
#   scripts/root-watch.sh --once      # 检查/修复一次
#   scripts/install-root-watch.sh     # 安装成 systemd --user 服务（开机自启）
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"   # 用 adb -d 只操作 USB 真机，避免误操作模拟器
EBG_DIR="${EBG_DIR:-$HOME/honor30pro-work/EBG-AN00-TempRoot}"
EBG_REPO="${EBG_REPO:-$HOME/honor30pro-work/IonStack-EBG}"
LOG="${ROOT_WATCH_LOG:-$HOME/honor30pro-notes-private/logs/root-watch.log}"
mkdir -p "$(dirname "$LOG")"
exec 9>/tmp/honor30pro-root-watch.lock
flock -n 9 || { echo "另一个 root-watch 已在运行" >&2; exit 0; }

say() { printf '[%s] %s\n' "$(date '+%F %T')" "$*" | tee -a "$LOG"; }
state() { timeout 5 $ADB -d get-state 2>/dev/null | tr -d '\r'; }
dsh() { timeout 10 $ADB -d shell "$@" 2>/dev/null | tr -d '\r'; }
is_root() { dsh 'su -c id' 2>/dev/null | grep -q 'uid=0'; }
ONCE=0; [ "${1:-}" = "--once" ] && ONCE=1
STAB_BOOT=""
OFFLINE_COUNT=0
GPU_BOOST=""
TERMUX_BOOT_RUN=""

check_once() {
  local st; st="$(state)"
  if [ "$st" != "device" ]; then
    if [ "$st" = "offline" ] || [ -z "$st" ]; then
      OFFLINE_COUNT=$((OFFLINE_COUNT+1))
      if [ $((OFFLINE_COUNT % 3)) -eq 1 ]; then
        say "adb=$st，尝试 usb-recover…"
        bash "$HERE/usb-recover.sh" >>"$LOG" 2>&1 || true
      fi
    fi
    return 0
  fi
  OFFLINE_COUNT=0
  if is_root; then
    local bid; bid="$(dsh 'cat /proc/sys/kernel/random/boot_id')"
    if [ -n "$bid" ] && [ "$bid" != "$STAB_BOOT" ]; then
      say "root 在线 (boot_id=$bid)，执行 root-stabilize"
      bash "$HERE/root-stabilize.sh" >>"$LOG" 2>&1 || true
      STAB_BOOT="$bid"
    fi
    # Termux:Boot 的 BootJobService 在 HarmonyOS 4.2 上拉不起 TermuxService；
    # 这里在 root 已恢复且屏幕已解锁（Termux CE 数据可见）后，由电脑侧用
    # am start-foreground-service --user 0 直接触发 .termux/boot 脚本。
    if [ "${AUTO_TERMUX_BOOT:-0}" = "1" ] && [ -n "$bid" ] && [ "$bid" != "$TERMUX_BOOT_RUN" ]; then
      if [ "$(dsh 'su -c "test -f /data/data/com.termux/files/home/.termux/boot/50-redroid.sh && echo yes"')" = "yes" ]; then
        was_running=0
        dsh 'su -c "ps -A | grep -q redroid_ns && echo running"' | grep -q running && was_running=1
        if [ "$was_running" = "0" ]; then
          say "触发 Termux:Boot 脚本 50-redroid.sh（经 TermuxService，绕过 JobService 限制）"
          dsh 'su -c "am start-foreground-service --user 0 -n com.termux/com.termux.app.TermuxService -a com.termux.service_execute -d com.termux.file:/data/data/com.termux/files/home/.termux/boot/50-redroid.sh --ez com.termux.execute.background true"' >/dev/null
          if [ "${AUTO_REDROID_VIEW:-0}" = "1" ]; then
            say "等待 Redroid 启动并用 AVNC 全屏显示（redroid/show-redroid.sh）"
            ( bash "$HERE/redroid/show-redroid.sh" >>"$LOG" 2>&1 & )
          fi
        fi
        TERMUX_BOOT_RUN="$bid"
      fi
    fi
    # 麒麟 990 的 gpu_scene_aware 调速器认不出 Winlator/Wine 的 GPU 负载，
    # 跑太鼓达人时 GPU 一直停在 166MHz。前台是 Taiko819 时把最低频拉到 600MHz。
    if dsh 'dumpsys activity activities' | grep -q 'mResumedActivity.*com.taiko819.winlator'; then
      # 华为 perf HAL 偶尔会把 min_freq 改回 166，所以前台期间每轮都重写
      if [ "$(dsh 'su -c "cat /sys/class/devfreq/gpufreq/min_freq"')" != "600000000" ]; then
        dsh 'su -c "echo 600000000 > /sys/class/devfreq/gpufreq/min_freq"' >/dev/null
      fi
      if [ "$GPU_BOOST" != "on" ]; then
        GPU_BOOST=on; say "Taiko819 前台 → GPU min_freq=600MHz"
      fi
    elif [ "$GPU_BOOST" != "off" ]; then
      dsh 'su -c "echo 166000000 > /sys/class/devfreq/gpufreq/min_freq"' >/dev/null
      GPU_BOOST=off; [ -n "$GPU_BOOST" ] && say "Taiko819 不在前台 → GPU min_freq 恢复 166MHz"
    fi
    return 0
  fi
  # 无 root：等开机完成
  local bc; bc="$(dsh getprop sys.boot_completed)"
  [ "$bc" = "1" ] || { return 0; }
  say "设备在线但无 root → 自动重跑 ebg-temproot.sh（成功约 3–4 分钟）"
  if [ ! -f "$EBG_DIR/ebg-temproot.sh" ]; then
    say "!! 找不到 $EBG_DIR/ebg-temproot.sh（设 EBG_DIR=...）"; return 1
  fi
  # 我们自己的 android15 伪装会把 ro.product.model 改成 Pixel 8；root 掉线时型号闸门要放行这个伪装值
  local em model; em="${EXPECT_MODEL:-EBG-AN10}"; model="$(dsh getprop ro.product.model)"
  case "$model" in Pixel*) [ "$em" = "EBG-AN10" ] && em="$model" ;; esac
  EBG_REPO="$EBG_REPO" EXPECT_MODEL="$em" bash "$EBG_DIR/ebg-temproot.sh" >>"$LOG" 2>&1
  local rc=$?
  if [ "$rc" -eq 0 ]; then
    say "ebg-temproot.sh 完成，root 已恢复"
    STAB_BOOT="$(dsh 'cat /proc/sys/kernel/random/boot_id')"
    bash "$HERE/root-stabilize.sh" >>"$LOG" 2>&1 || true
  else
    say "ebg-temproot.sh 退出码 $rc（失败会自动重试）"
  fi
}

if [ "$ONCE" = 1 ]; then check_once; exit 0; fi
say "root-watch 启动（log=$LOG）"
while true; do
  check_once
  sleep 10
done
