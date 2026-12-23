#!/data/data/com.termux/files/usr/bin/bash
# Termux:Boot 开机自启模板：放在 ~/.termux/boot/ 下（需在 Termux:Boot 应用里启用自启动）
# 华为/荣耀需要在系统设置里允许 Termux 自启动，否则会被电池管理杀掉。
termux-notification --id os-chooser --title "选择系统" \
  --content "Tap: Android home | Kali: run start-kali.sh" \
  --action "Start Kali" --command "$HOME/.shortcuts/start-kali.sh" 2>/dev/null || true
