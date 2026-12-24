# Kali 桌面（Termux:X11 + XFCE）、中文输入与 CPU/GPU 监控

## 架构（诚实版）

```
锁死的 bootloader → HarmonyOS 4.2 / Android 12 内核 5.10.43（华为只做驱动/booter）
  ├─ Android 用户态：Fossify/开源源码 App（微信、相机、邮件、Authenticator…）
  ├─ Termux 0.118 + NetHunter/Kali chroot（proot）：XFCE 桌面、Kali 工具、AI CLI
  └─ Termux:X11（Android App）：把 Kali 的 X11 画面显示成全屏 App
```

- "boot → Kali" 实际是：开机 → Android 起来 → Termux:Boot → Termux:X11 拉起 Kali XFCE。
  Android 的 init/zygote/显示/基带还在底层，Kali 不能替换它们（bootloader 锁死、无主线驱动）。
- "Kali 管 RAM" 做到的是：在 chroot 里用 `sysmon`/`htop` 看和调 CPU/GPU/内存/温度；
  内核级内存管理仍由 Android 内核负责。

## 1. 安装（一次性）

Termux:X11 APK 已由 `scripts/install-userland.sh` 装好（`com.termux.x11`）。
在 Termux 里把脚本复制进 home，然后进 Kali 运行安装：

```bash
# Termux 里（把仓库 scripts/linux/*.sh 推到手机后）
cp start-kali-desktop.sh kali-desktop-setup.sh ~/bin/ 2>/dev/null
chmod +x ~/bin/start-kali-desktop.sh ~/bin/kali-desktop-setup.sh
nethunter -r
# 现在在 Kali root shell 里：
bash /path/to/kali-desktop-setup.sh
```

`kali-desktop-setup.sh` 安装：

- `xfce4` / `xfce4-goodies` / `xfce4-terminal` / `dbus-x11`
- `fcitx5` + `fcitx5-chinese-addons` + GTK 前端 + `fonts-noto-cjk`（中文界面/输入）
- `tigervnc-standalone-server`（备用：VNC 方式看桌面）
- `clamav` + `clamtk`（Kali 内杀毒）
- `/usr/local/bin/sysmon`（CPU/GPU/内存/温度/电池）

> 空间：先 `df -h`，Kali rootfs 建议留 ≥ 4 GB 空闲；装完约多 1.5–2 GB。

## 2. 启动桌面

```bash
# Termux 里
~/bin/start-kali-desktop.sh
```

脚本会：`termux-wake-lock` → `am start …com.termux.x11/.MainActivity` →
`termux-x11 :0 -ac` → `nethunter -r` 里 `startxfce4`。
开机自启：把 `start-kali-desktop.sh` 复制到 `~/.termux/boot/kali-desktop.sh`
（需装 Termux:Boot 并在系统里允许自启动；首次开机要解锁一次手机）。

## 3. 中文输入

### Android 界面（微信、浏览器、K-9…）

- 装 **Fcitx5 for Android**（`org.fcitx.fcitx5.android`，F-Droid 0.1.3，内置拼音/双拼/五笔/仓颉，LGPL）。
- 设置 → 系统 → 语言和输入法 → 虚拟键盘 → 管理键盘 → 启用 **Fcitx5**；
  再切当前输入法为 Fcitx5，输入方案选「拼音」。
- 原来的 HeliBoard 可作为英文备用；华为/百度输入法已在 OSS 模式禁用。
- 微信（`com.tencent.mm`）在 Android 层运行，用 Fcitx5 直接打中文；从 Kali 里也能用
  `phone-ctl open com.tencent.mm` 拉起它。

### Kali 桌面（XFCE 里的终端/浏览器等）

- `~/.xprofile` 已设 `GTK_IM_MODULE=fcitx / QT_IM_MODULE=fcitx / XMODIFIERS=@im=fcitx`，
  启动时 `fcitx5 -d`；默认输入法 `pinyin`。
- 桌面里按 **Ctrl+Space** 切英文/拼音；候选框跟随光标。

### 在 Termux:X11 窗口里打中文

- Termux:X11 支持 Android 输入法（点 X11 画面后出现软键盘/由 Fcitx5 提交文本），
  在 Termux:X11 的通知/偏好里打开输入法相关选项；
- 备选方案：`export DISPLAY=:0` 后通过 `xdotool type '中文'`（apt install xdotool）；
  或用 `phone-ctl clipboard set "中文"` + 中键/粘贴。

## 4. CPU / GPU / 温度 / 内存监控

Kali 里：

```bash
sysmon 10 1        # 采样 10 次、间隔 1 秒
sysmon             # 一直刷新
htop               # 进程级
```

`sysmon` 读的是内核真实节点：

- CPU：`/proc/stat` 两次采样，算每核与总占用（Kirin 990 8 核）；
- GPU：`/sys/class/devfreq/*gpu*|*mali*` 的 `cur_freq / load / governor`；
  debugfs 开着且 root 时还会读 `/sys/kernel/debug/mali*`（Mali 利用率）；
- 温度：`/sys/class/thermal/thermal_zone*`（取最高的几个）；
- 内存：`/proc/meminfo`；电池：`/sys/class/power_supply/battery/*`。

调频/调速器（Kali 里 root）：`cat /sys/class/devfreq/*/available_governors` 查看，
`echo performance > …/governor` 可临时拉满（注意发热/耗电，别长期用）。

## 5. 备用：VNC 看 Kali 桌面

Termux:X11 出问题时可在 Kali 里 `tigervncserver :1 -geometry 1280x720 -depth 24`，
再用 `com.offsec.nhvnc`（NetHunter VNC）连 `localhost:5901`。
