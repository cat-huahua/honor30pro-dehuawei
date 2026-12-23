#!/data/data/com.termux/files/usr/bin/bash
# 在 Termux 里启动 Kali NetHunter 会话（termux-widget 快捷方式 / 启动选择器调用）
# 前提：Termux 已安装 NetHunter rootfs（如 kali-arm64）与 nethunter 脚本。
set -u
if command -v nethunter >/dev/null 2>&1; then
  exec nethunter "$@"
fi
echo "未找到 nethunter。请先在 Termux 中安装 Kali NetHunter rootfs。" >&2
exit 1
