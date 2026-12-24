#!/data/data/com.termux/files/usr/bin/bash
# Termux 端：启动 Termux:X11 + Kali 桌面（XFCE + fcitx5 中文输入）
# 用法: start-kali-desktop.sh [full|kali]   (full=自动开 X11 桌面; kali=还是原来的终端 nethunter)
# 放在 ~/.shortcuts/kali-desktop.sh（Termux:Widget 可点）或 ~/.termux/boot/ 开机自启。
set -u
export PATH="$PREFIX/bin:$HOME/bin:$PATH"
# 注意：从 adb/su 启动时 TMPDIR 可能被设成 /data/local/tmp；Termux 里必须用 $PREFIX/tmp
export TMPDIR="$PREFIX/tmp"
export XDG_RUNTIME_DIR="$PREFIX/tmp"
mkdir -p "$TMPDIR/.X11-unix"

if [ "${1:-full}" = "kali" ]; then
  exec nethunter -r
fi

SU="$(command -v su 2>/dev/null || true)"; [ -x "$SU" ] || SU=/debug_ramdisk/su
# 0) 保活，防止荣耀电池管理杀掉 Termux
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock >/dev/null 2>&1 || true
# 1) 拉起 Termux:X11 的 Android Activity
#    Android 10+ 限制后台 App 启动 Activity：有临时 root 就用 su 调 am，否则退回直接 am
if [ -x "$SU" ] && "$SU" -c true >/dev/null 2>&1; then
  "$SU" -c "am start --user 0 -n com.termux.x11/.MainActivity" >/dev/null 2>&1 || true
else
  am start --user 0 -n com.termux.x11/.MainActivity >/dev/null 2>&1 || true
fi
# 2) 清掉旧 X server 再起
#    termux-x11 旧版不支持 -xkb-config-root（会 "Unrecognized option" 直接退出）
for p in $(pidof termux-x11 2>/dev/null); do kill "$p" 2>/dev/null || true; done
pkill -f 'termux-x11 com.termux.x11' >/dev/null 2>&1 || true
sleep 1
rm -f "$TMPDIR/.X11-unix/X0" "$TMPDIR/.X0-lock" 2>/dev/null || true
XKB_CONFIG_ROOT="$PREFIX/share/X11/xkb" termux-x11 :0 -ac >/dev/null 2>&1 &
for i in 1 2 3 4 5 6 7 8 9 10; do
  [ -S "$TMPDIR/.X11-unix/X0" ] && break
  sleep 1
done
export DISPLAY=:0
# 3) 进入 Kali（proot fake-root），启动 XFCE；如果没装 startxfce4，就退回 bash
#    nethunter -r "命令" 比 heredoc 稳定（实测 heredoc 在部分 proot 版本下 stdin 被吞）。
nethunter -r "export DISPLAY=:0 LANG=zh_CN.UTF-8 LC_ALL=zh_CN.UTF-8 GTK_IM_MODULE=fcitx QT_IM_MODULE=fcitx XMODIFIERS=@im=fcitx; if command -v startxfce4 >/dev/null 2>&1; then (fcitx5 -d --replace >/dev/null 2>&1 &); exec startxfce4; else echo 'startxfce4 未装：先在 Kali 里跑 kali-desktop-setup.sh'; exec bash -l; fi"
