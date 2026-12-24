#!/usr/bin/env bash
# 把 root-watch.sh 安装成 systemd --user 常驻服务（开机自启，不需登录）。
# 卸载: systemctl --user disable --now honor30pro-root-watch.service && rm ~/.config/systemd/user/honor30pro-root-watch.service
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
UNIT_DIR="$HOME/.config/systemd/user"
UNIT="$UNIT_DIR/honor30pro-root-watch.service"
mkdir -p "$UNIT_DIR"
cat > "$UNIT" <<EOF
[Unit]
Description=HONOR 30 Pro+ auto re-root watchdog (CVE-2026-43499 temp root)
After=default.target

[Service]
Type=simple
ExecStart=/usr/bin/env bash "$HERE/root-watch.sh"
Environment=HOME=$HOME
Environment=PATH=/usr/local/bin:/usr/bin:/bin
Restart=always
RestartSec=10

[Install]
WantedBy=default.target
EOF
systemctl --user daemon-reload
systemctl --user enable --now honor30pro-root-watch.service
systemctl --user --no-pager --lines=5 status honor30pro-root-watch.service || true
echo "已安装: $UNIT"
echo "日志: tail -f ${ROOT_WATCH_LOG:-$HOME/honor30pro-notes-private/logs/root-watch.log}"
