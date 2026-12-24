# 18 · eRecovery / 音量上键"白屏"与"只留驱动、清掉里面"的边界

## 先说结论

- **eRecovery 分区本身是完好的、原厂的**。只读比对结果：手机上的 `erecovery` 与
  `erecovery_ramdisk` 分区 SHA256，和官方 4.2.0.121 固件包里的镜像**逐字节一致**：

  | 分区 | 大小 | SHA256（与官方包一致） |
  |---|---|---|
  | `erecovery` | 47,185,920 | `97e6e7e2…d5fa317b` |
  | `erecovery_ramdisk` | 33,554,432 | `5e641a9a…edd4c4be` |

  比对方式是通过 `adb exec-out` 以只读流读取分区再算哈希，**没有写入、没有刷任何分区**。
- 因此音量上键进 eRecovery 时看到白屏，**不是我们的去华为/root/主题/Redroid 操作破坏的**；
  eRecovery 的二进制和资源文件都没被动过。
- 按你的要求：**保留 eRecovery，不测试、不触发、不 wipe 数据**。下面只做静态分析。

## 白屏可能是什么

华为 EMUI/HarmonyOS 的 eRecovery 本身是**浅色（白底）UI**，里面包含 `eRecovery` 标题、
"下载最新版本并恢复 / 恢复出厂设置 / 重启 / 关机"等菜单，资源里同时有 `dark_flash_*`
暗色动画帧；不同版本/主题下会显示白底界面。

- 如果白屏后**能出现菜单**，那是原厂浅色主题，属于正常外观；
- 如果白屏后**一直没有任何文字/菜单**，常见原因是 eRecovery 在等待/检测更新包、
  电量不足、或内部 `/data`/`/cache` 处于加密/不可挂载状态——但这只能在进入 eRecovery 后才能确认，
  **而进入 eRecovery 有触发恢复/清数据的风险，所以本项目不实测**，也不建议为了"修白屏"去刷
  recovery/eRecovery 分区（bootloader 锁死 + AVB，刷了反而可能真砖）。

## 哪些东西没有动 eRecovery

- `scripts/dehuawei.sh` / `harden.sh` / `root-stabilize.sh` 全部是用户态 `pm disable-user` / `settings` /
  `resetprop`，不写分区、不碰 recovery。
- `scripts/spoof-android15.sh` 只改内存属性，不碰 eRecovery。
- Redroid 容器只挂载 `/data/local/tmp/redroid`，私有 namespace，不碰 `/dev/block/by-name/*`。
- 没有任何脚本包含 `dd of=/dev/block`、`fastboot flash`、`recovery --wipe_data` 之类操作。

## "清掉 Android 里面、只留华为做驱动"能做什么

在**不删数据、不破坏 eRecovery、不刷机**的前提下，可以做的"清里面"是用户态可逆裁剪：

| 层 | 做法 | 可逆 |
|---|---|---|
| OTA/系统更新 | `pm disable-user` 禁用 `com.huawei.android.hwouc`、`com.huawei.hms.dupdateengine`、`com.huawei.android.hwupgradeguide` | 是 |
| 华为桌面/自带应用 | `scripts/dehuawei.sh` 的 tier1/oss 模式，`pm disable-user --user 0` 或 `pm uninstall --user 0` | 是 |
| 主题/通知栏 | 换成 Lawnchair Pixel 桌面 + 猫主题（见 16） | 是 |
| Android 15 界面 | Redroid 容器（见 17），与宿主隔离 | 重启即消失 |
| 核心驱动/系统 | **保留**：内核、HAL、SystemUI、设置、电话、eRecovery、recovery 分区一律不动 | — |

**不能也不该做**的：删 `/system` 里的华为组件、格式化为"纯 AOSP"、改写 eRecovery、清 `/data`
（那会丢数据且可能触发找回/激活锁）。"清空 Android 内部"如果指 factory reset，本质就是 wipe 数据，
与保留数据/个人应用的目标冲突，因此没有执行，也不会在未备份且未授权的情况下去测试。

## 如果以后真的用 eRecovery 选 "wipe data"，Redroid 会不会被清？

**会。** Redroid 当前数据放在 `/data/local/tmp/redroid/`（rootfs + data + 脚本），
它就在 userdata（`/data`）分区里；eRecovery 的清数据/恢复出厂会格式化整个 userdata，
所以 `/data/local/tmp/redroid` 会和其它用户数据一起被清掉。

为什么不能"改 eRecovery 只清别的、保留 redroid"：

- `erecovery` / `erecovery_ramdisk` 是华为签名镜像，并且有 `erecovery_vbmeta` + AVB 校验；
  改动任意字节都会校验失败。本机 bootloader 锁死、没有签名私钥，**没有任何安全办法修改
  eRecovery 的 wipe 逻辑**；强行刷写只会变砖，本项目不做。
- 手机内部没有"工厂重置不清"的可用大分区：`/cache` 太小，`/vendor`/`/system` 是只读+校验，
  `/data` 全在 userdata 里；当前也没有插 NM 卡/外置存储（`/storage` 只有内部 emulated）。

所以要在 wipe data 后保留 Android 15 容器，只能把副本放在**不会被格式化**的地方：

1. **电脑备份（推荐）**：擦除前运行
   `scripts/redroid/backup-redroid.sh /path/redroid-backup.tar.gz`
   （只保应用数据可加 `--data-only`，rootfs 可用公开 Redroid 镜像重新解包）；
   擦除并重新开 USB 调试、恢复临时 root 后，用
   `scripts/redroid/restore-redroid.sh /path/redroid-backup.tar.gz` 恢复。
2. **外置 NM 卡 / USB OTG（可选，本机目前未插）**：把备份放外置存储；注意普通 vfat/exfat
   不支持 symlink 和 Unix 权限，rootfs 不能直接放上面，需要放一个 ext4 镜像文件再 loop 挂载，
   而且要先确认 eRecovery 没有勾选"同时清除外置存储"。
3. **注意**：factory reset 后 FRP / 华为账号找回可能要求验证，且 USB 调试授权会清空，
   需要重新打开 USB 调试才能让电脑侧 root-watch 再提权。所以 wipe 前务必先做备份。
