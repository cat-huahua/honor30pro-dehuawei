# Kali 放在 Android 里面（不刷机、不双系统）

## 最终形态

```
┌──────────────────────────────────────────────┐
│  HarmonyOS 4.2 / Android 12（内核 5.10.43）  │  ← 锁死的 bootloader，永远是它开机
│  ├─ 开源 Android 桌面（Lawnchair 等）+ 开源应用 │  ← 用户态去华为后的默认外壳
│  ├─ Kali Linux（NetHunter / Termux proot chroot）│  ← 当作一个 App 点开就用
│  └─ 保留的华为硬件/系统服务（相机/IMS/输入法…）  │
└──────────────────────────────────────────────┘
```

- **不做**独立双系统 Linux。原因见下。
- "启动选择器" = 开源桌面上的两个入口（**Android** / **Kali**），不是 bootloader 菜单。

## 为什么不能有真正的开机菜单（BIOS 式）

| 约束 | 实测值 |
|---|---|
| bootloader | `ro.boot.flash.locked=1`，`verifiedbootstate=green`，vbmeta `locked` |
| 官方解锁 | 华为 2018 年起停止解锁码，荣耀/华为 Kirin 990 无解锁通道 |
| 内核 kexec | `CONFIG_KEXEC` / `CONFIG_KEXEC_FILE` **未开** → 无法系统内切内核 |
| 主线 Linux | Kirin 990 无主线/ postmarketOS 支持（GPU/显示/触控/基带无驱动） |
| AOSP/LineageOS | Kirin 990 无公开设备树与可用 ROM；刷写本身就需要解锁 |
| BootROM 路线 | `xuanmou/kirin9905Gexploit` 半成品：拆机短接 0.1mm Test Point、TEE 加密固件内存补丁、无端到端解锁验证、有 PCB 损坏风险 → **本项目不碰** |

## 为什么 Kali chroot 可行

内核本身是 Linux 5.10.43，且 `CONFIG_NAMESPACES`、`USER_NS`、`OVERLAY_FS`、`FUSE_FS`、
`ANDROID_BINDERFS` 全开。Kali NetHunter 的 proot/chroot 只需要用户态支持：

- **proot 模式**：Termux 里跑，**不需要 root**（真正 root 后在 Kali 里能 mount/改文件）
- **NetHunter 真 root 模式**：需要 root；我们的临时 root + 行为层 permissive 可以支撑
- 手机已装：`com.offsec.nethunter`、`com.offsec.nethunter.store`、Termux 全家桶
  （`com.termux`、`api`、`boot`、`widget`、`tasker`、`window`）
- 之前的 Termux 安装脚本在 `/sdcard/Download/rea-*.sh`（kali-nethunter-rootfs-minimal-arm64）

## 在 Kali 里使用 Android 应用

Android 应用原生运行在宿主里，Kali 只是同内核上的另一个用户态：
从 Kali 里 `am start -n <pkg>/<activity>`（或通过 Termux:API / adb）即可拉起 Android 应用。
不需要在 Kali 里再套模拟器或 Waydroid。

## 模式切换（"GRUB" 的用户态等价物）

bootloader 菜单做不到，但"选华为还是开源"可以用包管理器实现，**不删任何东西**：

```bash
scripts/mode-switch.sh huawei   # 全部华为包启用 = 原厂体验（默认状态）
scripts/mode-switch.sh oss      # 停用 108 个华为捆绑/云/追踪包 = 开源/精简模式
scripts/mode-switch.sh status
```

手机端：Termux:Widget 快捷方式 `Huawei Mode` / `OSS Mode`（需本 boot 已临时 root 且 Termux 被授权 su），
`Kali` 快捷方式直接进 Kali。

## 启动选择器实现

- 默认启动器 → 开源桌面（F-Droid / Droid-ify 可装 Lawnchair、KISS 等）
- 桌面放 **Kali** 快捷方式（Termux:Widget）→ `scripts/linux/start-kali.sh` 一键进入 Kali 会话
  （实测：`nethunter -r` → Kali GNU/Linux Rolling，uid=0(fake root)，wifite 2.8.2-2 可用）
- 可选：Termux:Boot 开机自启模板 `scripts/linux/termux-boot-chooser.sh` →
  开机完成后弹「选择系统」通知（Android / Kali）
  （华为电池管理会杀 Termux，需要在设置里放行自启动）
- 注意：手机重启后未经 PIN 解锁（`RUNNING_LOCKED`）时，第三方 App 与 Termux 都无法启动；
  解锁后才可用
