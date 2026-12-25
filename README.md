# android15-huawei · 荣耀 30 Pro+ 去华为 / 临时 root / Redroid Android 15 / Kali

> 📦 **入口总览：[HACKPACK.md](HACKPACK.md)** —— 整个 hack pack 的目录、已验证状态与安全边界。

把一台 **HONOR 30 Pro+（EBG-AN10，Kirin 990 5G，HarmonyOS 4.2.0.121，bootloader 锁死）**
尽量变成自己能控制的设备：

- **临时 root**：内核漏洞 CVE-2026-43499（内存态，不改任何分区，重启即失效）
- **备份**：全部第三方 APK（含 split）+ 包清单；root 后备份应用内部数据
- **不做破坏**：华为应用全部保留、默认全部可用（huawei 模式）
- **模式切换（"GRUB"用户态实现）**：`mode-switch.sh huawei|oss` 一键在「原厂华为体验」与
  「开源/精简模式」之间切换，纯 `pm enable/disable-user`，不删任何数据
- **开源化**：F-Droid 生态应用（F-Droid、Droid-ify、Fennec、Open Camera、Organic Maps、Fossify 等）
- **Kali Linux**：Termux / NetHunter proot rootfs，作为 Android 里的一个 App 运行（已验证 Kali Rolling + wifite）
- **REA**：对华为系统应用做静态分析（记录脱敏后的结论）
- **Bootloader 探查**：只读 dump `boot/fastboot/oeminfo`，解析 `OEM_INFO v2.0`，说明为什么软件解锁不通（docs/08）

> **⚠️ 本仓库里的个人信息已全部脱敏**：不含序列号、IMEI、MAC、账号、真实应用清单、照片、
> 设备日志等。详见 [docs/07-sanitization.md](docs/07-sanitization.md)。
> **要拿去用，请换用你自己机器的值。**

## ⚖️ 许可证与使用范围

[**MIT License**](LICENSE) © 2026 cat-huahua —— 随便用、改、分发，**不附带任何担保**。

**⚠️ 使用前请读 [NOTICE.md](NOTICE.md) 和 [THIRD-PARTY.md](THIRD-PARTY.md)**：

- 只对你本人拥有或已获明确书面授权的设备使用。
- MIT **只覆盖作者自己写的代码与文档**；上游项目（IonStack-EBG、EBG-AN00-TempRoot、Magisk、
  Kali NetHunter、Termux 等）各自遵循原许可证，**本仓库不打包**它们的代码/二进制。
- 本仓库**不包含**任何解锁 bootloader、fastboot 刷写、写分区的步骤或工具。
- 作者不对使用后果作任何担保。

---

## 能做到 / 做不到（先说清楚）

| 目标 | 状态 | 说明 |
|---|---|---|
| 临时 root（uid=0 + SELinux 行为层 permissive + Magisk live） | ✅ | CVE-2026-43499；每次重启需重跑 |
| 备份全部 APK / 清单 | ✅ | 无需 root |
| 备份应用内部数据 | ✅ | 需要临时 root |
| 用户态去华为（可逆） | ✅ | `pm uninstall --user 0` / `pm disable-user` |
| 开源 Android 应用替代 | ✅ | F-Droid 等 |
| Kali Linux（chroot/proot） | ✅ | 内核是 5.10.43；namespace/overlay/binderfs 都开 |
| 开机选择器 | ⚠️ 用户态替代 | 真正的 bootloader 菜单做不到；用 Termux:Boot + 启动器快捷方式 |
| 刷 AOSP / LineageOS / 真 Linux ROM | ❌ | bootloader 锁死无官方解锁；Kirin 990 无主线/AOSP 支持 |
| 内核级双启动（kexec） | ❌ | 内核 `CONFIG_KEXEC` 未开 |
| BootROM 硬件解锁 | ⚠️ 不碰 | 社区半成品（拆机短接），变砖风险，本项目明确不做 |
| Termux 升级 + Python + Claude Code / Codex CLI | ✅ | NetHunter 同签名 0.95→0.118.0 原地升级，Kali rootfs 不动；`phone-ctl` 让手机上 AI 控制手机 |
| 真·Kali 商店 / NetHunter 官方套件 | ✅ | 更新 NetHunter Store 2026.4 + NetHunter/nhterm/nhvnc/kex |
| 中文输入（Android + Kali） | ✅ | Fcitx5 for Android（内置拼音）+ Kali 内 fcitx5-chinese-addons |
| Kali 图形桌面 + CPU/GPU 监控 | ✅ | Termux:X11 + XFCE + `sysmon`（/proc/stat、devfreq/Mali、thermal、电池） |
| 反病毒 + 防黑客加固 | ✅ | Hypatia、RethinkDNS、ClamAV；`scripts/harden.sh` 收紧 su/调试口/假 CA/OTA |
| 邮件账号不掉登录 | ✅ | `scripts/mail-backup.sh` 整包备份华为邮件数据；OSS 模式保持 `com.huawei.email` 启用 |
| 手机内 Redroid Android 15 容器（无 VM） | ✅ | 华为内核只当驱动；私有 namespace、memcg 1.5 GiB、900s 看门狗、kill switch、seccomp 禁 reboot；见 docs/17 |
| Meao 仿 iPhone 猫猫桌面（原生，非 VNC） | ✅ | `scripts/meao/`：Android 15 浅色 Material You 主屏+文件夹+资源库/搜索/隐藏、按使用频率自动/可手动自定义 Dock、Android 15 风格 Meao Settings(~55 按钮，仿华为完整设置去账号/去广告)、自绘最近任务(上滑不再露华为)、猫脸 Huawei 图库 + Meao Photos 一键成片、晕车模式、可配置飞行模式、AdGuard DNS 去广告、静态/轮播猫壁纸、底部正常 Android 三键栏；见 docs/19 |
| 音量上键 eRecovery 白屏 | 📄 只读核查 | 分区哈希与官方 4.2.0.121 包逐字节一致，未被改动；按要求不实测、不 wipe；见 docs/18 |

## 目录

```
docs/
  01-device.md               设备事实（脱敏）
  02-root-cve-2026-43499.md  漏洞原理、为何本机适用、安全边界
  03-backup.md               备份方法
  04-dehuawei.md             去华为分层清单与回滚
  05-linux-on-android.md     Kali Linux / 启动选择器 / 现实边界
  06-rea-analysis.md         REA 静态分析记录
  07-sanitization.md         脱敏规则
  08-bootloader.md           fastboot/oeminfo 分析：为何软件解锁不通
  09-fake-ota.md             假 OTA 服务器实验（hosts+BKS 替换，止步于包签名）
  10-security-antivirus.md   已知漏洞面、Hypatia/RethinkDNS/ClamAV、防黑加固清单
  11-termux-ai.md            Termux 0.95→0.118、Python、Claude Code/Codex CLI、phone-ctl
  12-kali-desktop-cn.md      Termux:X11 + XFCE、Fcitx5 中文输入、CPU/GPU sysmon
  13-mail-and-wechat.md      邮件账号/授权备份恢复（不掉登录）、微信
  14-stable-root.md          root 稳定性边界：自动重 root 看门狗、USB 卡住修复
  15-android15-vm.md         真·开源 Android 15 虚拟机（电脑 KVM，无华为锁，已测微信/微信键盘）
  16-cat-theme-and-desktop.md 真 Nyan Cat 壁纸（YouTube 帧+用户猫照）、Lawnchair Pixel 桌面（无分类栏）、Winlator 画质/GPU 修复
  17-redroid-android15.md     手机内 Redroid Android 15 容器：原理、安全边界、部署与实测
  18-erecovery-and-cleanup.md eRecovery 分区只读比对、白屏分析、去华为不动 eRecovery 的边界
  19-meao-iphone-cat.md        Meao 原生 Android 15 浅色风桌面、文件夹分组、Android 15 风格完整设置、自绘最近任务、晕车模式、可配置飞行模式、去广告、静态/轮播猫壁纸
  20-macos-usb.md              macOS USB 维护、Termux SSH、应用核查和 Google 兼容性记录
scripts/
  fetch-upstream.sh          拉取 root 上游仓库（不随仓库分发）
  backup-apks.sh             备份全部第三方 APK + 清单
  dehuawei.sh                分层去华为（dry-run 默认，可逆）
  verify-offsets.sh          root 后偏移自检（kallsyms 5 锚点）
  apk-manifest.txt           用户态开源 APK（Termux/NetHunter/杀毒/输入法）URL+SHA256
  fetch-userland-apks.sh     下载并校验上面清单
  install-userland.sh        adb install -r 安装（Termux 同签名升级不丢数据）
  termux-ai-host.sh          把本机 API 配置推到 Termux（不打印/不进 git）
  mail-backup.sh             备份华为邮件账号/授权数据
  harden.sh                  安全体检（--fix 加固）
  root-watch.sh              常驻看门狗：重启/掉 root 后自动重跑 ebg-temproot.sh
  root-stabilize.sh          root 后稳定化：Termux su 授权、Doze 白名单、禁 OTA
  usb-recover.sh             adb offline / 只充电卡住时的自动恢复
  install-root-watch.sh      安装 systemd --user 自启服务
  vm-android15.sh            电脑 KVM 跑 AOSP Android 15 虚拟机（setup/start/stop/status/install-apks）
  nyan-theme.py              用猫照片 + 像素 Nyan Cat 生成 .hwt 主题壁纸/预览
  linux/                     Kali / 选择器 / 桌面 / AI 安装脚本
  redroid/                   手机内 Android 15 容器：start/run/stop、backup/restore、namespace+seccomp helper、build.sh
  meao/                      仿 iPhone 猫猫原生桌面：Java 源码、build/install、猫壁纸+视频生成器
```

## 速查

```bash
# 1) 拉上游 + 临时 root（在自己设备上）
scripts/fetch-upstream.sh
EBG_REPO=$HOME/honor30pro-work/IonStack-EBG EXPECT_MODEL=EBG-AN10 \
  bash $HOME/honor30pro-work/EBG-AN00-TempRoot/ebg-temproot.sh

# 2) 备份 APK
scripts/backup-apks.sh ~/honor30pro-backup/apks

# 3) 去华为（先看计划）
scripts/dehuawei.sh --list
scripts/dehuawei.sh --dry-run tier1
scripts/dehuawei.sh --apply tier1      # 可 --revert-uninstall tier1 还原

# 4) 偏移自检
scripts/verify-offsets.sh
```

Mac 维护与验证记录见 [macOS USB 维护](docs/20-macos-usb.md)。
