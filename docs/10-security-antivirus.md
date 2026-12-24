# 安全体检、反病毒与"别被真黑客黑掉"

> 目标：root 是自己用的，不是给陌生 App / 远程攻击者的。
> 体检脚本：[`scripts/harden.sh`](../scripts/harden.sh)（默认只读，`--fix` 才动手）。

## 1. 这台机器上已经知道/用到的"洞"

| 漏洞/入口 | 状态 | 说明 |
|---|---|---|
| CVE-2026-43499（futex-PI UAF → `ashmem_misc.fops` 劫持 → configfs 任意读写 → 改 cred / 假 policydb） | **已用于临时 root** | 内存态、不改分区，重启即失；docs/02 |
| 5G fastboot 明文（`xuanmou/kirin9905Gexploit` 泄漏 dump） | 仅分析 | `fastboot_cmd_lock_state_chk` 已被补丁成 `mov w0,#1;ret`；锁定态 allowlist 拒绝 `jtagtosd` 等调试命令 |
| BootROM 下载模式（CVE-2021-22434 / 22433 / 22426，Mate30 4G 链） | **未使用** | Ubuntu 侧 `xiaochen200000/mate30-bl-unlock` 是 4G 平台；5G 的 BootROM 描述符/HEAD 重发行为未验证，且需 TEE 加密固件补丁；风险 = 变砖 |
| TEE / HHEE / HKIP | 防逆向 | 固件熵 8.00（TEE 加密），`/dev/mem` 不存在、无内核模块、无 kexec；`CONFIG_TEE_ANTIROOT_CLIENT=y` |
| HwOUC 更新通道 | 可被本地 MITM | 需要 root + 改 hosts/BKS/CA + 关 root 检测才能让 HwOUC 发请求；**更新包签名（HOTA RSA-2048/ECDSA）仍过不了**，见 docs/09 |

**结论**：对远程攻击者来说，最现实的入口不是 bootloader，而是
①开着无线/网络调试、②装了来路不明的 APK、③给了设备管理员/无障碍权限、④自己留下的假 CA 和 hosts。

## 2. 加装开源反病毒 / 防火墙

| 应用 | 来源 | 作用 |
|---|---|---|
| **Hypatia**（`us.spotco.malwarescanner`，v314） | F-Droid | 开源杀毒：用 ClamAV / ESET / MalwareBazaar 签名库扫描本机 APK、文件、SD 卡 |
| **RethinkDNS**（`com.celzero.bravedns`，v709） | F-Droid | 开源防火墙 + DNS/域名拦截：按 App 断网、拦 tracker/恶意域名，可自建 DoH |
| **ClamAV**（Kali 内） | Kali apt | `freshclam` + `clamscan -r /data/data/com.termux/files/home` 扫 Termux/Kali 目录 |
| NetGuard（可选） | F-Droid | 不想用 VPN 型防火墙时的替代 |

安装：`scripts/fetch-userland-apks.sh` 下载后 `scripts/install-userland.sh` 安装。
装好后：Hypatia 里下载签名库并全盘扫描；RethinkDNS 里只给需要的 App 联网（重点：浏览器、微信、邮件、Termux）。

## 3. 加固清单（`scripts/harden.sh --fix` 可自动做一部分）

| 项 | 目标值 | 说明 |
|---|---|---|
| 无线调试 | `adb_wifi_enabled=0` | 路由器/局域网里别暴露 adbd；只用 USB |
| USB 调试 | 用完后在开发者选项关闭 | 需要 root/折腾时再开；**不做自动化关闭**，免得失联 |
| Magisk su 授权 | 只允许 `0`、`2000`(shell)、Termux uid | `harden.sh --fix` 把其它 uid 的 allow 改成 deny（先备份 `magisk.db`） |
| 假 OTA 残留 | BKS 恢复原厂哈希 `52572939…`；无 hosts bind mount；无 iptables 8443 重定向 | 重启会自动清 bind mount / iptables；`--fix` 可从设备内备份恢复 BKS |
| OTA 包 | `com.huawei.android.hwouc`、`com.huawei.hms.dupdateengine`、`com.huawei.android.hwupgradeguide` 全部 disabled | 防系统偷偷升级 |
| 设备管理员 | 只有系统自带/你认识的 | 设置 → 安全 → 设备管理应用 |
| 无障碍 / 通知监听 | 只留输入法（Fcitx5） | 这两个权限能读屏/读通知，是木马最爱 |
| 屏幕锁 | 现在的 4 位 PIN 太弱 | 建议改 6 位以上字母数字混合；FBE 已开 |
| SSR/代理 App | 只留可信的 | 装了 VPN 权限的 App 能看全部流量 |
| 远程服务 | Android 侧不开 sshd / 不跑公网监听 | 假 OTA 服务器只在写文档实验时临时用，用完关掉 |

## 4. root 会话的安全边界

- 临时 root 是**全系统**的：CVE 链同时把 SELinux 策略改成 permissive（`hvc3` 假 policydb）。
  所以 **只在需要时跑 `ebg-temproot.sh`；用完重启手机就回到 Enforcing + 无 root**。
- 临时 root 下**任何** App 都能尝试 `su`（Magisk 会问，但 SELinux permissive 本身减少了一层隔离）。
- 不要给 Chrome/微信/网银类 App 授 su。
- Termux:API 的 `phone-ctl su` 只给 Termux 内的 AI CLI 用；用完 `su` 会话退出即止。

## 5. 扫描结果怎么留档

- Hypatia / ClamAV 扫描后，把**结论**（不写具体 App 名/路径/邮箱）记到
  `docs/` 或私有笔记；`scripts/harden.sh` 输出也含设备信息，**不要直接贴进公开仓库**。
- 备份 APK 的哈希清单（`scripts/backup-apks.sh`）可用来判断 APK 是否被替换过。
