# 备份

## 无 root 能做的

- **全量第三方 APK**：`shell` 用户对 `/data/app/**/base.apk` 有读权限，
  `pm path <pkg>` + `adb pull` 即可。拆分 APK 会返回多行 `package:` 路径，需全部拉取。
  实测 172 个第三方应用 / 182 个 APK 文件，合计约 16.5 GB。
- **包清单**：`pm list packages -3/-s --show-versioncode`
- **/sdcard 数据**：直接拉取（DCIM/Pictures/Download 等）；本机 153 GB 已用，
  其中 DCIM 22G / Android 16G / Download 5.2G。
- **内核配置**：`/proc/config.gz`（可读）

## 需要 root 才能做的

- **应用内部数据** `/data/data/<pkg>`、`/data/user_de/0/<pkg>`、`/data/media`
- 系统数据库（联系人/短信/通话等）备份；`su -c tar` 到 /sdcard 再拉出
- 完整分区镜像（boot/vbmeta 等）——**本项目不做分区写入，只读备份**

注意：
1. 所有备份都是**个人隐私数据**，只放本地私密目录（权限 700），**不要进公开仓库**。
2. `adb backup` 在 Android 12 上基本不可用；不要依赖。
3. APK 的著作权属于各开发者，仅作个人备份/迁移用，不要公开分发。

## 脚本

`scripts/backup-apks.sh [输出目录]`：
- 拉取全部第三方 APK（含 split）、写入 manifest、校验非空
- 不包含任何设备标识

## 实测坑：重启后锁屏未解锁时

- 设备状态 `RUNNING_LOCKED`（未输 PIN）时，CE 存储未解锁：
  - `/data/data/*` 与 `/data/user/0/*` 的**目录名和文件名都显示为密文**，读文件报
    `Required key not available`（这是 Android FBE 文件级加密的标准行为，不是华为独有）
  - `/sdcard` 内容不可见，第三方 App 无法解析/启动（仅系统 App 可用）
- 结论：**应用内部数据备份必须在解锁屏幕后进行**；未解锁时的密文备份没有意义
