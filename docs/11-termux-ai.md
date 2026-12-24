# Termux 升级 + Python + AI CLI（让手机里的 agent 能控制手机）

## 为什么旧 Termux 必须换

设备原来的 Termux 是 **v0.95（2020 年，Kali NetHunter Store 签名）**：

- 包仓库的 bootstrap 太老，`pkg upgrade` 容易半路失败；
- 没有 Android 12 的前台/后台修复，容易被杀；
- 没有新版 `termux-x11` / 新 API 的配合。

### 升级方式：NetHunter Store v0.118.0（同签名，原地覆盖）

旧 Termux 签名是 `CN=store.nethunter.com O=Offensive Security`（SHA256 `41:66:AB:D5:…`）。
NetHunter Store 的 `com.termux_118.apk`（v0.118.0，versionCode 118）仍是同一签名、同一 uid
`u0_a…`（`10373`），所以 `adb install -r` **直接升级**：

- `/data/data/com.termux/files/home/kali-arm64`（Kali rootfs）**不动**；
- 已授权的 Magisk su 策略（按 uid）继续有效；
- Termux:API / Boot / Widget / Styling / Tasker / Window 同样是 NetHunter 签名，一起 `-r` 升级。

> 不要用 F-Droid 或 GitHub 的 Termux 覆盖安装（签名不同会 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`）。
> 如果哪天真要换 F-Droid 版：必须 `pm uninstall -k com.termux` 保留数据 → 装新版 → 记录新 uid
> → `su -c 'chown -R <new_uid>:<new_uid> /data/data/com.termux'` → `restorecon -R`。

脚本：

```bash
scripts/fetch-userland-apks.sh        # 下载到 ~/honor30pro-work/userland-apks 并校验 SHA256
scripts/install-userland.sh           # adb install -r（Termux 全家桶 + NetHunter 全家桶 + 安全/输入法）
```

同时会把：

- **NetHunter Store 2026.4**（`com.offsec.nethunter.store`，原 2019 版）更新；
- **NetHunter 2026.4**、`nhterm`、`nhvnc`、`kex` 更新 —— 这就是"真 Kali 商店"和官方 Kali 入口；
  打开 NetHunter Store 可直接装 Kali 的工具/应用（Termux、Kali apps、Rucky 等）。

## Termux 里装 Python / Node / AI CLI

脚本：`scripts/linux/termux-ai-setup.sh`（在 Termux 里以 Termux uid 运行）。
它做：

1. `pkg update && pkg upgrade`
2. `pkg install python nodejs-lts git openssh termux-api nano vim tmux jq curl`
3. `python -m pip install --upgrade pip wheel`
4. `npm install -g @anthropic-ai/claude-code @openai/codex`（两个都装）
5. 生成 `~/bin/phone-ctl`（手机控制助手）、`~/bin/ai`（启动器）、`~/AGENTS.md`（= `CLAUDE.md`）
6. 创建 `~/.termux/ai-env.sh`（600 权限）并在 `.bashrc` / `.profile` 自动加载

### 把本机的 API 配置推给 Termux（密钥不进 git）

在**带 `ANTHROPIC_BASE_URL` / `ANTHROPIC_AUTH_TOKEN` 的电脑 shell**里跑：

```bash
scripts/termux-ai-host.sh
```

它把当前环境的 `ANTHROPIC_*`（以及可选的 `OPENAI_API_KEY` / `OPENAI_BASE_URL`）写到
`~/.termux/ai-env.sh`（chmod 600），再以 Termux uid 运行 `termux-ai-setup.sh`。
脚本不打印密钥、不把密钥写入任何仓库文件。

### 使用

```bash
# Termux 里
ai            # 启动 Claude Code（用 ~/.termux/ai-env.sh 里的 API）
ai codex      # 启动 Codex CLI
```

- Claude Code / Codex 在 Termux home 会读到 `AGENTS.md` / `CLAUDE.md`，里面说明如何用 `phone-ctl`
  控制这台手机（点按、滑动、打开 App、截图、读电池、临时 su 等）。
- Codex CLI 的 Rust 二进制是给 linux-gnu/musl 的，在 Termux 的 Android bionic 上可能跑不起来；
  若 `codex` 报平台/动态链接错误，用 Claude Code（纯 Node），或进 Kali chroot 里再
  `apt install nodejs npm && npm i -g @openai/codex`，然后 `export PATH=$PATH:$HOME/.npm-global/bin`。
- 需要联网安装 npm 包；如果 Termux 内 DNS/代理不通，先 `termux-wifi-connectioninfo` 或检查网络。

## phone-ctl 能做什么

| 类别 | 例子 |
|---|---|
| 输入 | `phone-ctl tap 540 1200`、`phone-ctl swipe 500 1800 500 600 300`、`phone-ctl text hello`、`phone-ctl key HOME` |
| 导航 | `phone-ctl home` / `back` / `recents` / `wake` / `sleep` |
| 应用 | `phone-ctl open com.tencent.mm`（微信）、`phone-ctl open org.fossify.home`、`phone-ctl launch 包名 Activity` |
| 观察 | `phone-ctl current`、`phone-ctl screenshot ~/s.png`、`phone-ctl packages 关键字` |
| 系统 | `phone-ctl battery`、`phone-ctl wifi on|off`、`phone-ctl torch on`、`phone-ctl vibrate 200`、`phone-ctl brightness 80` |
| Termux:API | `phone-ctl toast 文本`、`notify 标题 内容`、`clipboard get|set`、`location` |
| 提权 | `phone-ctl su 'id'`（临时 root，重启失效） |

中文输入：`input text` 不能直接打中文。用 `phone-ctl clipboard set "中文"` 再在输入框长按粘贴，
或装好的 **Fcitx5 for Android** 软键盘输入（见 docs/12）。

## 注意

- 荣耀/华为的电池管理会杀后台：设置 → 应用 → Termux → 电池 → 允许后台活动 / 手动管理全开；
  自启动管理里把 Termux、Termux:Boot 放行。
- Termux:Boot 的开机脚本放 `~/.termux/boot/`，例如把 `start-kali-desktop.sh` 软链/复制进去
  （开机后需要先解锁一次手机，FBE 数据才会可用）。
- 临时 root 重启就没了：AI CLI 在 Termux 里能跑不需要 root 的命令；需要 root 的（如 `harden.sh --fix`）
  先让用户重跑 `ebg-temproot.sh`。
- 不要把 `~/.termux/ai-env.sh`、`~/.claude/` 或 API key 同步进 git / 云盘。
