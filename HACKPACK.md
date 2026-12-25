# android15-huawei · HACK PACK

> 一句话：把一台 bootloader 锁死的 **荣耀 30 Pro+（EBG-AN10 / Kirin 990 / HarmonyOS 4.2.0.121）**
> 变成"华为只负责驱动，界面和生态尽量开源/Android 15 化"的受控设备。
> 全部内容为作者自己写的脚本与脱敏文档；**不含序列号、IMEI、MAC、账号、证书/私钥、照片、真实应用清单**。

## 这个包里有什么

| 模块 | 入口 | 状态 |
|---|---|---|
| 临时 root（CVE-2026-43499，内存态，不写分区） | [docs/02](docs/02-root-cve-2026-43499.md) · [docs/14](docs/14-stable-root.md) | ✅ 实测 |
| 重启后自动重 root（电脑侧看门狗） | [scripts/root-watch.sh](scripts/root-watch.sh) · [scripts/install-root-watch.sh](scripts/install-root-watch.sh) | ✅ 实测（~3–4 分钟恢复） |
| 备份 APK / 应用数据 | [scripts/backup-apks.sh](scripts/backup-apks.sh) · [scripts/backup-appdata.sh](scripts/backup-appdata.sh) | ✅ |
| 用户态去华为（可逆，不删数据） | [scripts/dehuawei.sh](scripts/dehuawei.sh) · [docs/04](docs/04-dehuawei.md) | ✅ |
| 开源替代 / Termux / Kali / AI CLI | [docs/11](docs/11-termux-ai.md) · [docs/12](docs/12-kali-desktop-cn.md) | ✅ |
| 防黑客加固 + 杀毒 | [scripts/harden.sh](scripts/harden.sh) · [docs/10](docs/10-security-antivirus.md) | ✅ |
| Pixel/iPhone 化 + 真 Nyan Cat 壁纸 | [docs/16](docs/16-cat-theme-and-desktop.md) · [scripts/nyan-theme.py](scripts/nyan-theme.py) | ✅ 已应用 |
| Winlator 画质/GPU 锁频修复 | [docs/16](docs/16-cat-theme-and-desktop.md) · [scripts/root-watch.sh](scripts/root-watch.sh) | ✅ 实测 |
| Meao 仿 iPhone 猫猫桌面（原生） | [docs/19](docs/19-meao-iphone-cat.md) · [scripts/meao/](scripts/meao/) | ✅ 默认主屏：Android 15 浅色 Material You 主屏+文件夹(Hacker/Tools/Huawei/…)+资源库/搜索/隐藏 + 按使用频率自动/可手动自定义 Dock；Android 15 风格 Meao Settings(~55 按钮，华为原厂页面，去华为账号/无用项)；自绘最近任务(上滑/□ 不再露华为)；三键模式+Meao 沉浸；晕车模式；可配置飞行模式(允许蜂窝/WiFi/蓝牙)；系统级 AdGuard DNS 去广告；静态/轮播猫壁纸(无猫爪/无文字)；多应用商店；Meao Photos 一键成片；底部 Android 三键栏 |
| 手机内 Redroid **Android 15** 容器（无 VM） | [docs/17](docs/17-redroid-android15.md) · [scripts/redroid/](scripts/redroid/) | ✅ 已启动到 Android 15 桌面/设置 |
| eRecovery wipe 前备份 Redroid（否则会被格式化） | [docs/18](docs/18-erecovery-and-cleanup.md) · [backup](scripts/redroid/backup-redroid.sh) / [restore](scripts/redroid/restore-redroid.sh) | ✅ 脚本就绪 |
| 电脑 KVM Android 15 AVD | [docs/15](docs/15-android15-vm.md) · [scripts/vm-android15.sh](scripts/vm-android15.sh) | ✅（用户裁定：太重，作为备选） |
| eRecovery / 音量上键白屏的只读核查 | [docs/18](docs/18-erecovery-and-cleanup.md) | ✅ 分区哈希与官方包一致，未测试未改动 |
| Bootloader/OTA 逆向结论（只读、无解锁工具） | [docs/08](docs/08-bootloader.md) · [docs/09](docs/09-fake-ota.md) | 📄 分析记录 |

## 安全承诺（这个包不会做的事）

- ❌ 不写/不擦任何分区，不刷 bootloader/recovery/eRecovery，不 `fastboot flash`，不拆机短接。
- ❌ 不包含解锁码、私钥、设备证书、泄露密钥，也不冒充其他设备或华为账号。
- ❌ 不用 eRecovery / factory reset 做实验（有清数据风险）；eRecovery 镜像已核对为原厂原样。
- ✅ Redroid 容器有：私有 namespace、隐藏宿主 selinuxfs/device-tree、memcg 1.5 GiB 上限、
  900s 看门狗、`stop-redroid.sh` kill switch、seccomp 拦截 `reboot`（禁止容器重启整机）。

## 一分钟速用

```bash
# 1) root（自己设备；上游仓库另拉，不随本包分发）
scripts/fetch-upstream.sh
scripts/root-watch.sh --once

# 2) 去华为（先看计划，可逆）
scripts/dehuawei.sh --list
scripts/dehuawei.sh --dry-run tier1

# 3) 在手机里起 Android 15 容器（详见 docs/17）
scripts/redroid/build.sh /tmp/redroid-bin
adb -d push /tmp/redroid-bin/redroid_ns    /data/local/tmp/redroid/
adb -d push /tmp/redroid-bin/redroid_pivot /data/local/tmp/redroid/
adb -d push scripts/redroid/*.sh           /data/local/tmp/redroid/
adb -d shell 'su -c "sh /data/local/tmp/redroid/run-redroid.sh"'
adb -d forward tcp:15555 tcp:5555 && adb connect 127.0.0.1:15555
```

完整目录见 [README.md](README.md)。

## 许可证

[MIT](LICENSE) © 2026 cat-huahua。只对你本人拥有或获授权的设备使用；风险自负，详见
[NOTICE.md](NOTICE.md) 与 [THIRD-PARTY.md](THIRD-PARTY.md)。
