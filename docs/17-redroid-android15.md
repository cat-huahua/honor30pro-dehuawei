# 17 · 在荣耀 30 Pro+ 里跑 Redroid Android 15（无 VM / 仅借用华为内核与驱动）

目标：不换内核、不刷机、不碰 bootloader，把华为/HarmonyOS 当成"驱动层"，
在其 Linux 内核上直接跑一个 **Android 15（API 35）arm64 容器**（Redroid）。

> 结论先说：**能启动**。已验证开机到 Android 15 Launcher3、系统设置、`sys.boot_completed=1`、
> 720×1280 / 320dpi、adb 可连（`127.0.0.1:15555`）、截图正常；内存被 memcg 限制在 1.5 GiB，
> 900 秒看门狗 + `stop-redroid.sh` 可随时杀掉容器，且 seccomp 已堵死 guest init 调 `reboot` 重启整机。
>
> 但它**不是**把手机主屏整体换成 Android 15：它跑在私有 namespace 里，是"手机里的第二套 Android"，
> 重启后消失，必须现起；宿主 HarmonyOS 的桌面/系统 UI 仍然存在（只做了去华为 + Pixel 主题）。

## 为什么能跑

Kirin 990 的 5.10.43 内核开了 Redroid 需要的全部特性：

- `binderfs`（binder/hwbinder/vndbinder）
- user/mount/pid/uts/ipc namespace
- overlayfs、memfd、loop device、device-mapper、PSI、cgroup v1 memcg

所以没有 KVM 也能像 Docker 一样把 Android 15 用户态直接跑在华为内核上。
容器内进程和宿主共用同一个内核，但通过 namespace 隔离了挂载点/进程视图/主机名/IPC。

## 安全边界（很重要）

Redroid 本身不是为"在真机宿主上裸跑"设计的，直接跑曾把整机搞重启过。本方案加了四道闸：

1. **私有 mount namespace**：`redroid_ns` 先 `unshare(CLONE_NEWNS|NEWPID|NEWUTS|NEWIPC)`，
   子进程 `mount(MS_PRIVATE|MS_REC)` 后再做任何挂载，宿主看不到容器的 mount 泄漏。
2. **隐藏宿主敏感内核接口**：
   - `/sys/fs/selinux` 用 tmpfs 盖住（绝不让 guest init 把另一套 SELinux policy 加载进手机内核）
   - `/proc/device-tree` 用 tmpfs 盖住（否则 `ro.hardware` 会变成 `kirin990`）
   - `/proc/cmdline`、`/proc/bootconfig` 换成纯 Android 15 的启动参数
   - `/sys/kernel/{debug,tracing,security}` 盖住
   - `/data` 绑定到容器自己的目录 `/data/local/tmp/redroid/data`，不碰宿主真实 `/data`
   - `/dev` 是独立 tmpfs，只造必要的设备节点；loop 0..63 的 minor 写 `i*8`，dm 节点 `b 253 i`
     （主机 loop0..25 被占用，踩过坑）
3. **禁止容器重启手机**：`redroid_pivot` 先 `pivot_root` 切断旧根，然后
   - `prctl(PR_CAPBSET_DROP, CAP_SYS_BOOT)`
   - 装 seccomp BPF 过滤器，`__NR_reboot (142)` 直接返回 `EPERM`
   （只 drop capability 不够，第一次实测 guest init 依旧把手机重启了；seccomp 才彻底拦住）
4. **资源上限 + kill switch**：
   - `/dev/memcg/redroid/memory.limit_in_bytes = 1610612736`（1.5 GiB，同时限 memsw、关 swap）
   - `redroid_ns` 父进程做看门狗：900 秒后若容器还活着，`SIGKILL` 整个 PID namespace
   - 随时可手动执行 `stop-redroid.sh`（按 `container.pid` + 扫描 exe/cmdline + 清 cgroup）
   - 容器启动后实测 memcg 使用约 1.48 GiB，宿主 `MemAvailable` 仍有约 4.6 GiB，未触发整机 OOM

## 部署步骤（自己设备）

1. 临时 root（见 [02](02-root-cve-2026-43499.md) / [14](14-stable-root.md)）。
2. 取 Redroid 官方 arm64 Android 15 rootfs（`redroid/redroid:15.0.0_64only-latest`）：
   用 `skopeo` / `crane` 拉取镜像，按层解包到一个目录，推到手机
   `/data/local/tmp/redroid/root`（约 2.5 GB，启动时解压到 `/data`，需留足空间）。
3. 编译并部署两个静态 helper：

   ```bash
   scripts/redroid/build.sh /tmp/redroid-bin
   adb -d push /tmp/redroid-bin/redroid_ns    /data/local/tmp/redroid/
   adb -d push /tmp/redroid-bin/redroid_pivot /data/local/tmp/redroid/
   ```

4. 推脚本：

   ```bash
   adb -d push scripts/redroid/start-redroid.sh /data/local/tmp/redroid/
   adb -d push scripts/redroid/run-redroid.sh   /data/local/tmp/redroid/
   adb -d push scripts/redroid/stop-redroid.sh  /data/local/tmp/redroid/
   adb -d shell 'chmod 755 /data/local/tmp/redroid/*.sh /data/local/tmp/redroid/redroid_ns /data/local/tmp/redroid/redroid_pivot'
   ```

5. 启动（root，约 1–3 分钟；首次 dexopt 较慢）：

   ```bash
   adb -d shell 'su -c "sh /data/local/tmp/redroid/run-redroid.sh"'
   # 另一个终端：连进容器
   adb -d forward tcp:15555 tcp:5555
   adb connect 127.0.0.1:15555
   adb -s 127.0.0.1:15555 shell getprop sys.boot_completed
   adb -s 127.0.0.1:15555 exec-out screencap -p > a15.png
   ```

6. 停止（kill switch）：

   ```bash
   adb -d shell 'su -c "sh /data/local/tmp/redroid/stop-redroid.sh"'
   adb disconnect 127.0.0.1:15555
   ```

## 实测记录（脱敏）

| 项 | 结果 |
|---|---|
| `ro.build.version.release` / `sdk` | `15` / `35` |
| `ro.product.model` / `ro.hardware` | `redroid15_arm64_only` / `redroid` |
| 分辨率 / dpi / fps | 720×1280 / 320 / 15（SwiftShader guest GPU） |
| 开机完成 | `sys.boot_completed=1`，前台 `Launcher3/.uioverrides.QuickstepLauncher` |
| 系统设置 | `am start -a android.settings.SETTINGS` 正常打开 Android 15 设置 |
| adb | `adb connect 127.0.0.1:15555` 可用，可 screencap |
| 内存 | memcg 约 1.48 GiB / 1.5 GiB 上限；宿主未 OOM |
| 看门狗 / kill switch | 900s 看门狗曾实测到点触发（`ns: watchdog timeout, killing container`，容器进程清空）；为日常「手机只显示 Redroid」常驻，现改为 **7 天兜底**（3024000×200ms），仍保留 `stop-redroid.sh` 手动 kill + memcg 1.5GiB 上限 |
| 重启宿主保护 | guest 调 `reboot` 被 seccomp 返回 EPERM，整机不重启 |

## 已知限制

- **内存态**：容器数据在 `/data/local/tmp/redroid/data`，重启宿主后进程消失，需重新启动；
  root 本身也是内存态（见 14）。
- **VNC/串流未验证**：虽然 cmdline 里带 `use_redroid_vnc=1`，但没确认 VNC 端口可用；
  目前可靠的是 adb + screencap（或电脑端 scrcpy）。
- **没有独立 WiFi/蓝牙/基带**：容器与宿主共用网络；通话/SIM 仍由宿主负责。
- **不是替换 Host SystemUI**：宿主 HarmonyOS 的 SystemUI/设置仍存在；去华为只做用户态可逆禁用。
- **不碰 eRecovery / 分区 / bootloader**：全部操作只在 `/data/local/tmp` 与内存里。
- **首次启动 dexopt 慢**：看门狗从 180s 提高到 900s 就是为了让首次启动能完成；正常二次启动更快。
- **SELinux**：guest 内是 permissive 且宿主的 selinuxfs 被藏起来；不要指望容器内 SELinux 隔离。

## 与电脑 KVM 的 Android 15 VM 对比

| | Redroid（本机手机） | KVM AVD（电脑，见 15） |
|---|---|---|
| 需要 KVM/虚拟化 | 不需要 | 需要 |
| 性能 | 直接跑在 990 内核，启动略慢但省资源 | 受电脑虚拟机开销影响 |
| 图形 | SwiftShader 软渲染（720p@15） | host GPU 直通更快 |
| 持久化 | 内存态，重启消失 | 磁盘持久 |
| 风险面 | 与宿主共用内核，必须靠 namespace/memcg/seccomp 兜底 | 隔离完整 |

适合拿来做"真 Android 15 界面/系统设置/开源 App 验证"；真日常用宿主 HarmonyOS 更稳。

## 相关脚本

- [`scripts/redroid/redroid_ns.c`](../scripts/redroid/redroid_ns.c) —— namespace + 看门狗 + memcg
- [`scripts/redroid/redroid_pivot.c`](../scripts/redroid/redroid_pivot.c) —— pivot_root + seccomp 禁 reboot
- [`scripts/redroid/start-redroid.sh`](../scripts/redroid/start-redroid.sh) —— 私有挂载与设备节点
- [`scripts/redroid/run-redroid.sh`](../scripts/redroid/run-redroid.sh) —— memcg 限额 + 启动
- [`scripts/redroid/stop-redroid.sh`](../scripts/redroid/stop-redroid.sh) —— kill switch
- [`scripts/redroid/build.sh`](../scripts/redroid/build.sh) —— 静态交叉编译 helper

## Termux:Boot 自动启动（实测结论 + 绕过办法）

- 实测 HarmonyOS 4.2 / Android 12 上 **Termux:Boot v0.7 的 BootReceiver 能收到广播并调度 `BootJobService`**，
  但 `BootJobService` 里调用 `startForegroundService(TermuxService)` 无法把 TermuxService 拉起来，
  `~/.termux/boot/` 脚本不会执行（手动 `am start-foreground-service --user 0 ...` 则正常）。
- 另外在真机开机解锁时，系统 `BOOT_COMPLETED` 有序广播在部分情况下会排队很慢/卡住
  （`dumpsys activity broadcasts` 里 `dispatchTime=--`）；因此不能把日常自动启动完全押在 Termux:Boot 上。
- 已修好的两个前置问题：
  - `.termux/termux.properties` 缺换行导致 `allow-external-apps` 被拼坏（`trueallow-external-apps=true`）；
  - `root-stabilize.sh` 原来用 `dumpsys deviceidle whitelist +pkg` 不会真正加白名单，已改为
    `cmd deviceidle whitelist +pkg`。
- 绕过方案（已写进 `scripts/root-watch.sh`）：电脑侧 root-watch 在临时 root 恢复、屏幕解锁后，
  用 `am start-foreground-service --user 0 -n com.termux/com.termux.app.TermuxService ...` 直接触发
  `~/.termux/boot/50-redroid.sh`。脚本模板见
  [`scripts/redroid/termux-boot-50-redroid.sh`](../scripts/redroid/termux-boot-50-redroid.sh)：
  等 `su -c id` 为 uid=0 后执行 `run-redroid.sh` 启动 Redroid Android 15。
- 实测：用 TermuxService 执行 `50-redroid.sh` 后，Redroid Android 15 在约 35 秒内
  `sys.boot_completed=1`（`ro.build.version.release=15` / `sdk=35`），前台 Launcher3，
  memcg 约 1.31 GiB；全程不依赖 Lawnchair/华为桌面。

## 手机屏幕只显示 Redroid（AVNC 全屏 + droidVNC-NG）

目标：手机物理屏幕只看到 Android 15 Redroid，不看到 Lawnchair / 华为桌面。

Reds 自带 `/vendor/bin/vncserver` 在 `gpu_mode=guest`（SwiftShader）下报
`error creating EGLImage: 0x300c`（已知 issue，社区结论是 SwiftShader 不支持该 EGLImage 路径）。
因此改用容器内 **droidVNC-NG**（MediaProjection 截屏 + VNC，兼容 SwiftShader）+ 宿主 **AVNC** 全屏客户端：

- 容器内安装 `/data/local/tmp` 无关的 app：`net.christianbeier.droidvnc_ng`（APK 从 GitHub releases 获取，装在 Redroid 自己的 `/data`）；
- droidVNC-NG 设置：端口 5900、Scaling 100%（720×1560→VNC 720×1560）、Start on Boot；
- 容器内 `wm size 720x1560; wm density 320`（与手机 1080×2340 同宽高比，AVNC 放大 1.5 倍无黑边）；
- 容器内 `cmd uimode night yes` 夜间模式；`svc power stayon true` + 无限息屏；
- 宿主装 AVNC（`com.gaurav.avnc`），偏好文件写入 `run_info_show_virtual_keys=false` 关闭底部虚拟按键栏；
- 宿主 `settings put global policy_control immersive.full=*` 隐藏宿主状态栏/导航栏；
- `scripts/redroid/show-redroid.sh` 自动完成：等 Redroid 开机 → 设置分辨率/夜间模式 →
  启动 droidVNC-NG 并用 uiautomator 按文字点 `START` / MediaProjection `SHARE SCREEN` →
  回 Redroid 桌面 → 宿主 AVNC `vnc://127.0.0.1:5900` 全屏。
- `scripts/root-watch.sh` 在 root 恢复且解锁后触发 `50-redroid.sh` 并后台运行 `show-redroid.sh`；
  实测手机屏幕只显示 Redroid Android 15 桌面，无 Lawnchair、无宿主状态栏（宿主 Launcher 仍在后台仅作兜底）。
- 注意：需要电脑侧 adb 参与（临时 root 本身也依赖电脑 root-watch）；Redroid 不重启手机，宿主解锁后即可。
