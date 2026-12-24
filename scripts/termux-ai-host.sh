#!/usr/bin/env bash
# 在电脑上运行：把当前 shell 的 Claude API 配置（ANTHROPIC_BASE_URL/AUTH_TOKEN/MODEL）
# 推到手机的 Termux（~/.termux/ai-env.sh, 600），再以 Termux 的 uid 运行 termux-ai-setup.sh。
# 密钥只经过 adb -> 手机本地文件，不打印、不进 git。
# 前提：adb 在线；Chrome/root 已就绪（需要 su 切换 uid + chown）；已装新版 Termux。
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
SETUID_BIN="${SETUID_BIN:-$HOME/honor30pro-work/tools/setuid_exec}"   # 静态 aarch64 小工具: setuid_exec <uid> <prog> [args]
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

# 1) 生成 ai-env.sh（只导出目前设置了的变量）
: > "$TMP/ai-env.sh"
for v in ANTHROPIC_BASE_URL ANTHROPIC_AUTH_TOKEN ANTHROPIC_MODEL \
         ANTHROPIC_DEFAULT_OPUS_MODEL ANTHROPIC_DEFAULT_SONNET_MODEL ANTHROPIC_DEFAULT_HAIKU_MODEL \
         OPENAI_API_KEY OPENAI_BASE_URL; do
  if [ -n "${!v:-}" ]; then
    printf 'export %s=%q\n' "$v" "${!v}" >> "$TMP/ai-env.sh"
  fi
done
chmod 600 "$TMP/ai-env.sh"
if ! grep -q ANTHROPIC "$TMP/ai-env.sh"; then
  echo "当前 shell 没有 ANTHROPIC_* 变量；请在 Claude Code / 带 API 环境变量的 shell 里运行" >&2
  exit 1
fi

# 2) 推送文件
"$ADB" push "$TMP/ai-env.sh" /data/local/tmp/ai-env.sh >/dev/null
"$ADB" push "$HERE/linux/termux-ai-setup.sh" /data/local/tmp/termux-ai-setup.sh >/dev/null
if ! "$ADB" shell 'test -x /data/local/tmp/setuid_exec' >/dev/null 2>&1; then
  "$ADB" push "$SETUID_BIN" /data/local/tmp/setuid_exec >/dev/null
fi
"$ADB" shell 'chmod 700 /data/local/tmp/setuid_exec /data/local/tmp/termux-ai-setup.sh'

# 3) root: 以 Termux uid 运行 setup 脚本
UID_TERMUX="$("$ADB" shell 'su -c "stat -c %u /data/data/com.termux"' 2>/dev/null | tr -d '\r')"
[ -n "$UID_TERMUX" ] || { echo "拿不到 Termux uid（root 没起？）" >&2; exit 1; }
echo "Termux uid = $UID_TERMUX"
"$ADB" shell "su -c 'mkdir -p /data/data/com.termux/files/home/.termux && chown $UID_TERMUX:$UID_TERMUX /data/data/com.termux/files/home/.termux && cp /data/local/tmp/ai-env.sh /data/data/com.termux/files/home/.termux/ai-env.sh && chown $UID_TERMUX:$UID_TERMUX /data/data/com.termux/files/home/.termux/ai-env.sh && chmod 600 /data/data/com.termux/files/home/.termux/ai-env.sh'"
"$ADB" shell "su -c 'cp /data/local/tmp/termux-ai-setup.sh /data/data/com.termux/files/home/termux-ai-setup.sh && chown $UID_TERMUX:$UID_TERMUX /data/data/com.termux/files/home/termux-ai-setup.sh && chmod 700 /data/data/com.termux/files/home/termux-ai-setup.sh'"
echo "== 运行 termux-ai-setup.sh（pkg upgrade / pip / npm 可能较久）=="
# 必须带 gid 3003(inet)：setgroups(0,0) 的纯 uid 切换会被 Android 的 DNS/网络权限拒绝解析
"$ADB" shell "su -Z u:r:shell:s0 -g $UID_TERMUX -G 3003 -G 1028 -G 1015 -G 1078 -G 1079 -G 3006 $UID_TERMUX -c 'cd /data/data/com.termux/files/home && HOME=/data/data/com.termux/files/home PREFIX=/data/data/com.termux/files/usr PATH=/data/data/com.termux/files/usr/bin:/data/data/com.termux/files/home/bin LD_LIBRARY_PATH=/data/data/com.termux/files/usr/lib /data/data/com.termux/files/usr/bin/bash /data/data/com.termux/files/home/termux-ai-setup.sh'"
