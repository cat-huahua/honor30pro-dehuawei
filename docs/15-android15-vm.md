# 真·开源 Android 15 虚拟机（电脑 KVM，无华为锁）

手机本身装不了 Android 15（bootloader 锁死 + 华为删掉了 DSU 的 `com.android.dynsystem`/`gsid`）。
于是改走 **虚拟机**：在电脑上用 KVM 跑官方 Android 15 模拟器镜像——真正的 AOSP Android 15
（API 35, `userdebug` 可 `adb root`），和华为系统完全隔离，无锁、无墙、可随时删除。

脚本：[`scripts/vm-android15.sh`](../scripts/vm-android15.sh)

## 实测结果（本机 Surface Pro 8，/dev/kvm 可用）

| 项 | 实测 |
|---|---|
| 系统 | Android **15**（API 35），`userdebug`，`ro.build.fingerprint=google/sdk_gphone64_x86_64/emu64xa:15/...` |
| root | `adb root` 直接 uid=0（`userdebug` 镜像，无 Magisk 也能 root shell） |
| 开机 | KVM 加速约 **30 秒**（`-no-window` 可无头） |
| CPU/ABI | `x86_64,arm64-v8a`，`ro.dalvik.vm.native.bridge=libndk_translation.so`（Google APIs 镜像自带 ARM64 翻译） |
| 装 App | 已装 **微信（com.tencent.mm，arm64 原生包可运行）**、**微信输入法（com.tencent.wetype，设为默认 IME）**、**F-Droid**、**Microsoft Authenticator** |
| 桌面 | Google APIs 镜像自带 Pixel Launcher（Android 15 原生 Pixel 风格） |

> 两个镜像：
> - `system-images;android-35;default;x86_64` —— 纯 AOSP（AOSP Launcher3/Gallery），无 Google 闭源组件，但 x86_64 only（不能跑 arm64 App）。
> - `system-images;android-35;google_apis;x86_64` —— AOSP + Google APIs + ARM64 翻译（libndk_translation），**日常用这个**（能装微信等 arm64 APK）。

## 用法

```bash
# 1) 下载 SDK/emulator/镜像并创建 AVD（默认 google_apis 版，约 5GB）
scripts/vm-android15.sh setup google_apis

# 2) 启动（KVM，窗口显示在电脑桌面；约 30 秒）
scripts/vm-android15.sh start
scripts/vm-android15.sh lite    # 轻量模式：aosp15-lite（2GB/2核/720x1280/宿主机 GPU），日常省资源

# 3) 状态（Android 15 / abilist / root / native bridge）
scripts/vm-android15.sh status

# 4) 把备份的 APK 安装进去（每个包一个目录，自动处理 split）
scripts/vm-android15.sh install-apks ~/honor30pro-notes-private/apks/third-party

# 5) 关闭
scripts/vm-android15.sh stop
```

环境变量：`ANDROID_VM_ROOT`（默认 `/mnt/vm/android-sdk`）、`ANDROID_AVD_HOME`（默认 `/mnt/vm/android-avd`）、`AVD`（默认 `aosp15`）。

ADB：`/mnt/vm/android-sdk/platform-tools/adb -s emulator-5554 shell ...`

## 为什么不在手机里跑 VM

- 手机 `/dev/kvm` 不存在（Kirin 990 EL2 被 HKIP 占住）；QEMU TCG（纯软件模拟）跑 Android 15 会慢到不可用。
- DSU 路线已实测不通：`dynamic_system` 只是占位服务，无 `com.android.dynsystem`、无 `gsid`，内置安装器无弹窗。
- 电脑有 `/dev/kvm`，所以 VM 放电脑；手机可以通过 VNC 客户端（NetHunter VNC 等）连电脑桌面看 VM（需要时可加 VNC）。

## 限制

- VM 的 `/data` 默认约 6GB，装很多大 APK 前先扩 `disk.dataPartition.size` 或只装常用 App。
- ARM 翻译（libndk_translation）对微信可用；部分重原生/反调试 App 可能仍拒绝运行或闪退，换 `google_apis_playstore` 镜像重试。
- 模拟器是 Google APIs 镜像，含 Google 闭源服务；要 100% 开源用 `default` 镜像（但不能跑 arm64 APK）。
- 默认 `hw.ramSize=2G`（启动参数强制 `-memory 4096`）；如果电脑内存紧张可改 `-memory 2048 -cores 2`。
