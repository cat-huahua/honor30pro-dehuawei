#!/usr/bin/env bash
# 拉取 root 所需的第三方上游仓库（不随本仓库分发）
set -euo pipefail
DEST="${1:-$HOME/honor30pro-work}"
mkdir -p "$DEST"
[ -d "$DEST/IonStack-EBG" ] || git clone --depth 1 https://github.com/WM-BT/IonStack-EBG.git "$DEST/IonStack-EBG"
[ -d "$DEST/EBG-AN00-TempRoot" ] || git clone --depth 1 https://github.com/KT2960/EBG-AN00-TempRoot.git "$DEST/EBG-AN00-TempRoot"
echo "upstream ready in $DEST"
echo "运行示例:"
echo "  EBG_REPO=$DEST/IonStack-EBG EXPECT_MODEL=EBG-AN10 bash $DEST/EBG-AN00-TempRoot/ebg-temproot.sh"
