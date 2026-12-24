#!/data/data/com.termux/files/usr/bin/bash
# 在 Termux 内运行（需先升级到 Termux 0.118，见 scripts/install-userland.sh）
# 安装: Python / Node / git / ssh / Termux:API 前端 + Claude Code + Codex CLI
#       + 手机控制助手 phone-ctl + 给 AI 的 CLAUDE.md / AGENTS.md
set -euo pipefail
PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
export PATH="$PREFIX/bin:$HOME/bin:$PATH"

echo "== 1/6 apt(pkg) 更新 =="
pkg update -y || true
pkg upgrade -y

echo "== 2/6 基础工具 + python + node =="
pkg install -y python nodejs-lts git openssh termux-api nano vim tmux jq curl

echo "== 3/6 python 包 =="
python -m pip install --upgrade pip wheel

echo "== 4/6 AI CLI (Claude Code) =="
# 新版 Claude Code 2.x 是原生二进制（npm 上没有 android 平台包）；
# 1.0.128 是纯 JS，Termux 的 Node 直接能跑。Codex 是 glibc 原生二进制，
# 在 Termux bionic 上不可用——要 Codex 请进 Kali chroot 装（见 docs/11）。
npm install -g @anthropic-ai/claude-code@1.0.128 || echo "[warn] claude-code 安装失败"
# 覆盖 npm 生成的 /usr/bin/env 符号链接：Termux 里 /usr/bin/env 不存在，
# 直接用 bash + node 调 cli.js。
if [ -f "$PREFIX/lib/node_modules/@anthropic-ai/claude-code/cli.js" ]; then
  rm -f "$PREFIX/bin/claude"
  cat > "$PREFIX/bin/claude" <<'CLW'
#!/data/data/com.termux/files/usr/bin/bash
exec node /data/data/com.termux/files/usr/lib/node_modules/@anthropic-ai/claude-code/cli.js "$@"
CLW
  chmod 755 "$PREFIX/bin/claude"
fi

echo "== 5/6 phone-ctl 手机控制助手 =="
mkdir -p "$HOME/bin" "$HOME/.termux" "$HOME/.shortcuts"
cat > "$HOME/bin/phone-ctl" <<'CTL'
#!/data/data/com.termux/files/usr/bin/bash
# phone-ctl —— 让 Termux 里的 AI/agent 控制本机 Android
# 用法见 phone-ctl help
set -u
export PATH="$PATH:/system/bin:/system/xbin:/product/bin"
SU="$(command -v su 2>/dev/null || true)"; [ -x "$SU" ] || SU=/debug_ramdisk/su
have_root() { [ -x "$SU" ] && "$SU" -c true >/dev/null 2>&1; }
# Termux uid 没有 DUMP/INJECT_EVENTS 等权限：有临时 root 就经 su 执行系统命令
priv() {
  if have_root; then
    local q="" a
    for a in "$@"; do q="$q $(printf '%q' "$a")"; done
    "$SU" -c "$q" 2>/dev/null
  else
    "$@" 2>/dev/null
  fi
}
run() { priv "$@"; }
need_api() { command -v "termux-$1" >/dev/null 2>&1 || { echo "缺少 termux-$1/termux-api 包或 Termux:API 应用" >&2; return 1; }; }
case "${1:-help}" in
  help) cat <<'EOF'
phone-ctl 子命令:
  tap X Y | swipe X1 Y1 X2 Y2 [ms] | longpress X Y
  text "字符串"            (仅 ASCII/部分符号；中文用 clipboard + 粘贴)
  key KEYCODE  (如 HOME/BACK/ENTER/POWER/VOLUME_UP/APP_SWITCH)
  home | back | recents | wake | sleep | unlock-swipe
  open 包名[/Activity]     (monkey/am 启动)
  launch 包名 [Activity]
  current                 当前前台包/Activity
  packages [关键字]       列出已安装包
  screenshot [文件]       默认 ~/screenshot.png
  battery | wifi on|off | data on|off | torch on|off | vibrate ms
  volume up|down|mute | brightness 0-255
  clipboard get|set 文本
  toast 文本 | notify 标题 内容
  location                最近定位
  su '命令'               临时 root 执行（仅本 boot 有效）
  am 'am 参数...'         直接调 am
  cmd 'cmd 参数...'       直接调 cmd
EOF
    ;;
  tap) run input tap "$2" "$3";;
  swipe) run input swipe "$2" "$3" "$4" "$5" "${6:-300}";;
  longpress) run input swipe "$2" "$3" "$2" "$3" 800;;
  text) run input text "${*:2}";;
  key) run input keyevent "$2";;
  home) run input keyevent 3;;
  back) run input keyevent 4;;
  recents) run input keyevent 187;;
  wake) run input keyevent 224;;
  sleep) run input keyevent 223;;
  unlock-swipe) run input keyevent 224; run input swipe 500 1800 500 600 250;;
  open)
    p="${2%%/*}"; a="${2#*/}"; [ "$a" = "$2" ] && run monkey -p "$p" -c android.intent.category.LAUNCHER 1 || run am start -n "$2";;
  launch) run am start -n "$2${3:+/$3}";;
  current) run dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity';;
  packages) run pm list packages | grep -i -- "${2:-}";;
  screenshot) run screencap -p "${2:-$HOME/screenshot.png}"; echo "saved ${2:-$HOME/screenshot.png}";;
  battery) run dumpsys battery;;
  wifi) run svc wifi "$2";;
  data) run svc data "$2";;
  torch) need_api torch && termux-torch "$2";;
  vibrate) need_api vibrate && termux-vibrate -d "${2:-200}";;
  volume) case "$2" in up) run input keyevent 24;; down) run input keyevent 25;; mute) run input keyevent 164;; esac;;
  brightness) run settings put system screen_brightness "$2";;
  clipboard) need_api clipboard || exit 1; if [ "$2" = get ]; then termux-clipboard-get; else termux-clipboard-set "$3"; fi;;
  toast) need_api toast && termux-toast "$2";;
  notify) need_api notification && termux-notification --title "${2:-通知}" --content "${3:-}";;
  location) need_api location && termux-location -p network;;
  su) SU="$(command -v su 2>/dev/null || true)"; [ -x "$SU" ] || SU=/debug_ramdisk/su; "$SU" -c "$2";;
  am) shift; run am "$@";;
  cmd) shift; run cmd "$@";;
  *) echo "未知子命令: $1 (phone-ctl help)" >&2; exit 2;;
esac
CTL
chmod 700 "$HOME/bin/phone-ctl"

# AI 凭据文件模板（真正密钥由 host 用 scripts/termux-ai-host.sh 推送，不进 git）
if [ ! -f "$HOME/.termux/ai-env.sh" ]; then
  cat > "$HOME/.termux/ai-env.sh" <<'ENV'
# 私有：API 地址与密钥，chmod 600。由 scripts/termux-ai-host.sh 写入。
# export ANTHROPIC_BASE_URL="https://..."
# export ANTHROPIC_AUTH_TOKEN="..."
# export ANTHROPIC_MODEL="..."
ENV
  chmod 600 "$HOME/.termux/ai-env.sh"
fi
# 让每个 bash 会话自动加载
for rc in "$HOME/.bashrc" "$HOME/.profile"; do
  grep -q 'termux/ai-env.sh' "$rc" 2>/dev/null || \
    printf '\n[ -f "$HOME/.termux/ai-env.sh" ] && . "$HOME/.termux/ai-env.sh"\n' >> "$rc"
done

# 给 Claude Code / Codex 的工作说明
cat > "$HOME/AGENTS.md" <<'DOC'
# Termux agent 指南（本机 = 已被用户授权的 HONOR 30 Pro+）

你在 Android 12 / HarmonyOS 4.2 的 Termux 里。用户明确授权你控制这台手机（他自己拥有的设备）。

## 控制手机
- 用 `phone-ctl`（在 ~/bin，已在 PATH）：`phone-ctl help` 看全部子命令。
  例：`phone-ctl open com.tencent.mm`、`phone-ctl home`、`phone-ctl screenshot`、`phone-ctl tap 540 1200`。
- 提权：`phone-ctl su 'id'` —— 当前是 CVE-2026-43499 临时 root，**只在本 boot 有效**，重启消失；
  每次重启需要用户手动重跑 ebg-temproot.sh（非本机内自动化）。
- 直接命令：`am`、`cmd`、`pm`、`settings`、`input`、`svc`、`dumpsys`、`screencap` 都可用。

## 规则
- 改动先想清楚；**禁止**：写 boot/dtbo/vbmeta 等分区、fastboot flash、erase、factory reset、清除用户数据、
  卸载系统关键包、关闭 SELinux 相关服务、把 root 权限给未知包。
- 需要重启/卸载/改系统设置前先告诉用户。
- 不把任何密钥、账号、Wi-Fi 密码、序列号写进公开仓库或日志。
- API 凭据在 ~/.termux/ai-env.sh（600），不要打印出来。
DOC
ln -sf "$HOME/AGENTS.md" "$HOME/CLAUDE.md"
grep -q 'AGENTS.md' "$HOME/.bashrc" 2>/dev/null || \
  printf '\n# Termux home 里放有 AGENTS.md / CLAUDE.md，给 AI CLI 读\n' >> "$HOME/.bashrc"

cat > "$HOME/bin/ai" <<'AI'
#!/data/data/com.termux/files/usr/bin/bash
set -u
export PATH="$PREFIX/bin:$HOME/bin:$PATH"
[ -f "$HOME/.termux/ai-env.sh" ] && . "$HOME/.termux/ai-env.sh"
case "${1:-}" in
  codex) shift; exec codex "$@";;
  claude) shift; exec claude "$@";;
  "") exec claude;;
  *) exec claude "$@";;
esac
AI
chmod 700 "$HOME/bin/ai"

echo "== 6/6 完成 =="
echo "python: $(python --version 2>&1)"
echo "node:   $(node --version 2>&1)"
echo "claude: $(command -v claude || echo 未安装)"
echo "codex:  $(command -v codex || echo 未安装)"
echo "之后: 在 Termux 里执行 'ai' 或 'ai codex'；先由 host 推送 API 凭据。"
