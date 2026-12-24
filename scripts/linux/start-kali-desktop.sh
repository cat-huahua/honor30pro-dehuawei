#!/data/data/com.termux/files/usr/bin/bash
# Termux 端：启动 Termux:X11 + Kali 桌面（XFCE + fcitx5 中文输入）
# 用法: start-kali-desktop.sh [full|kali]   (full=自动开 X11 桌面; kali=还是原来的终端 nethunter)
# 放在 ~/.shortcuts/kali-desktop.sh（Termux:Widget 可点）或 ~/.termux/boot/ 开机自启。
set -u
export PATH="$PREFIX/bin:$HOME/bin:$PATH"
export XDG_RUNTIME_DIR="${TMPDIR:-/data/data/com.termux/files/usr/tmp}"
mkdir -p "$XDG_RUNTIME_DIR"

if [ "${1:-full}" = "kali" ]; then
  exec nethunter -r
fi

# 0) 保活，防止荣耀电池管理杀掉 Termux
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock
# 1) 拉起 Termux:X11 的 Android Activity
am start --user 0 -n com.termux.x11/.MainActivity >/dev/null 2>&1 || true
# 2) 清掉旧 X server 再起
pkill -f 'termux-x11' >/dev/null 2>&1 || true
sleep 1
termux-x11 :0 -ac -xkb-config-root "$PREFIX/share/X11/xkb" >/dev/null 2>&1 &
sleep 2
export DISPLAY=:0
# 3) 进入 Kali（proot fake-root），启动 XFCE；如果没装 startxfce4，就退回 bash
nethunter -r <<'KALI'
export DISPLAY=:0
export LANG=zh_CN.UTF-8
export LC_ALL=zh_CN.UTF-8
export GTK_IM_MODULE=fcitx QT_IM_MODULE=fcitx XMODIFIERS=@im=fcitx
# 启动 XFCE；xfce4-session 自带 dbus
if command -v startxfce4 >/dev/null 2>&1; then
  exec startxfce4
else
  echo "startxfce4 未装：先在 Kali 里跑 kali-desktop-setup.sh"
  exec bash -l
fi
KALI
