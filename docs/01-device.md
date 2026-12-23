# 设备事实

| 项 | 值 |
|---|---|
| 机型 | HONOR 30 Pro+（EBG-AN10，device `HWEBG`，Kirin 990 5G） |
| 系统 | HarmonyOS 4.2.0.121（EMUI 14.2 / Android 12，API 31） |
| 指纹 | `HONOR/EBG-AN10/HWEBG:12/HUAWEIEBG-AN10/...:user/release-keys`（省略构建号细节） |
| 内核 | `5.10.43 #1 SMP PREEMPT Thu Nov 27 14:40:58 CST 2025`，clang 12.0.7，aarch64 |
| bootloader | 锁定：`ro.boot.flash.locked=1`，`verifiedbootstate=green`，vbmeta `locked` |
| 调试 | `ro.debuggable=0`，`adb root` 被拒，无 `su` |
| SELinux | Enforcing |
| 内核配置 | `/proc/config.gz` 可读（不要提交到仓库） |

## 相对 EBG-AN00（荣耀 30 Pro）的差异

- EBG-AN10 是**荣耀 30 Pro+**，EBG-AN00 是荣耀 30 Pro；两者同属 `EBG` 平台、同 SoC、共用固件包。
- 实测（同一天的两台机）：
  - 内核 `uname -v` 构建时间**逐字相同**（`Thu Nov 27 14:40:58 CST 2025`）
  - `/proc/config.gz` 关键 516 项配置对比 **0 差异**
  - C00E 版本同为 `C00E121R6P4`（EBG-AN00 实测记录里为 R4P4/C00E121R6P4 同系 4.2.0.121 构建）
- 结论：EBG-AN00 的符号偏移表**高度可能**直接适用于 EBG-AN10；root 后必须用
  `/proc/kallsyms` 对 5 个锚点符号做运行期自检（见 02）。

## 内核能力速查（来自 `/proc/config.gz`）

- `CONFIG_KEXEC` / `CONFIG_KEXEC_FILE`：**未开** → 无法从系统内 kexec 切内核
- `CONFIG_KPROBES`：未开 → KernelSU 不可用
- `CONFIG_MODULE_SIG_FORCE=y`：内核模块必须华为签名
- `CONFIG_PANIC_ON_OOPS=y`：exploit 一旦写错地址 → 直接 panic 重启
- `CONFIG_NAMESPACES`、`CONFIG_USER_NS`、`CONFIG_OVERLAY_FS`、`CONFIG_FUSE_FS`、`CONFIG_ANDROID_BINDERFS`：都开
  → 用户态 chroot / proot / 容器类 Linux 可运行
- `CONFIG_BINFMT_MISC`：未开
- `CONFIG_SECURITY_LOCKDOWN_LSM`：未开
