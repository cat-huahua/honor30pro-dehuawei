# 让 root "稳定"：自动重 root 看门狗 + 卡住修复

## 先说实话：root 不能跨重启持久化

| 方案 | 为什么不行 |
|---|---|
| 改 boot.img / 刷 Magisk | bootloader 锁死 + AVB；写分区即变砖风险，本项目不做 |
| 常驻 init 服务 / `/data/adb/service.d` | Magisk 本体是 live 安装进 tmpfs（`/debug_ramdisk`），重启后 Magisk 不在，service.d 没人拉起 |
| 内核模块 / kexec / 改 SELinux 策略落盘 | 无模块加载、无 kexec、vbmeta 校验 |
| 硬件 BootROM 解锁 | 5G 平台未验证，需拆机+TEE 固件补丁，变砖风险，明确不做 |

**能做到的"稳定"** = 每次重启后 **自动** 重新拿回 root，且 root 在本次开机内保持可用：

- 电脑上常驻 `scripts/root-watch.sh`（systemd --user 服务）：
  - 手机一连上 USB 且 `boot_completed=1`、`su` 不可用 → 自动执行 `ebg-temproot.sh`
    （重启 → 提权 → permissive → Magisk 31.1 → 自检，约 3–4 分钟）；
  - 成功后自动 `root-stabilize.sh`：给 shell(2000) 和 Termux uid 授权 su、
    把 Termux / Termux:X11 / NetHunter 加进 Doze 白名单、`persist.sys.root.status=0`、确认 OTA 包禁用；
  - adb offline 时自动 `usb-recover.sh`（adb 重启 / USBDEVFS_RESET）；
- 也就是说：**手机重启后只要还插在这台电脑上，不用管，3–4 分钟 root 自动回来**。
- 若手机没连电脑：只能手动找一台有 adb 的电脑（或手机解锁后自己再跑，但手机内无法以 shell uid 起链）。

## 安装看门狗

```bash
chmod +x scripts/root-watch.sh scripts/usb-recover.sh scripts/root-stabilize.sh scripts/install-root-watch.sh
scripts/install-root-watch.sh
systemctl --user status honor30pro-root-watch.service
tail -f ~/honor30pro-notes-private/logs/root-watch.log
```

临时前台运行 / 单次检查：

```bash
scripts/root-watch.sh --once
scripts/root-watch.sh
```

环境变量：`EBG_DIR`（默认 `~/honor30pro-work/EBG-AN00-TempRoot`）、
`EBG_REPO`（默认 `~/honor30pro-work/IonStack-EBG`）、`EXPECT_MODEL`（默认 `EBG-AN10`）。

## 本次开机内"稳住 root"的注意点

- exploit 每个 boot 只能成功一次，单轮成功率约 50%；失败脚本会自行重启重试（watchdog 自动处理）。
- permissive 是内存态，上游观测长时间运行/框架重启后可能退化；退化时 `su -c "mount -t tmpfs none /mnt && echo MOUNT_OK"` 会失败，
  只能重启重新打链（watchdog 下 `ebg-temproot.sh` 会重启）。
- 不要在 root 会话里 `setprop ctl.restart zygote`（会触发几百个 App 重新 dexopt、发热、可能让 root 失效）；
  改 `ro.*` 属性用 `resetprop`，重启后自动还原。
- OTA 包（`com.huawei.android.hwouc`、`com.huawei.hms.dupdateengine`、`com.huawei.android.hwupgradeguide`）保持 disabled，
  防止系统更新换内核（换了内核 offset 表就失效，需要重新适配）。
- 只有 shell uid 2000 和 Termux uid 在 Magisk su 白名单里；其他 App 一律 deny（`scripts/harden.sh --fix` 可收紧）。

## 卡住 bug：USB 只充电 / adb offline / 设备消失

现象与排查顺序（`scripts/usb-recover.sh` 会按顺序自动试 1–2）：

1. `adb devices` 显示 `offline`，但 `lsusb` 能看到 `12d1:107e`：
   - 脚本会 `adb kill-server` + `reconnect offline` + `USBDEVFS_RESET`（ioctl 0x5514）复位 USB 设备；
   - 手机上：解锁 → 通知栏「正在通过 USB 充电」→ 点开选「传输文件」；
     开发者选项 → USB 调试 关开一次；必要时重启。
2. `lsusb` 里完全没有华为设备（10:00 日志里的 `USB disconnect` 后不再出现）：
   - **手机处于"仅充电"且未枚举 USB 数据口**，或线/口接触不良。
   - 解锁后下拉通知栏点 USB 通知切「传输文件」；开发者选项 →「默认 USB 配置」→「传输文件」；
   - 换数据线（很多线只能充电）、换电脑 USB 口（别经过 UGREEN hub）；
   - 手机长按电源键 10–15 秒重启。
3. 重启后 `ro.boot.flash.locked` 不变、分区没动过，重启是安全的；重启后 root 由 watchdog 自动补回。

> 相关：docs/10-security-antivirus.md（`harden.sh` 关无线调试/收紧 su）；docs/11-termux-ai.md（Termux 里 `phone-ctl su`）。
