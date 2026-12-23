# Bootloader / fastboot 分区探查（为什么软件解锁不通）

> 方法同 hacked-router：**只读 dump 自家设备分区 → 解析结构 → 对照公开资料**。
> 未做任何写入。

## 1. 分区地图（只读，`/dev/block/by-name/`）

| 分区 | 设备 | 大小 | 说明 |
|---|---|---|---|
| `boot` | sdd42 | 30 MiB | Android bootimg（内核 gzip，74 MB Image） |
| `fastboot` | sdd33 | 12 MiB | fastboot 模式固件 |
| `oeminfo` | sdd6 | 96 MiB | NV/配置分区（明文表 + 多段结构） |
| `vbmeta` | sdd65 | 4 MiB | AVB 校验（明文头 `AVB0`） |
| `bl2` / `fw_lpm3` / `isp_boot` / `hhee` / `teeos` … | — | — | 启动链/安全固件 |

## 2. `fastboot` 分区：整块加密

- 字节熵 **8.00 bits/byte**，无任何明文字符串（`strings` 全乱码），文件头无魔数
- 结论：**加载前由 TEE/eFuse 密钥解密**，离线无法反汇编
  （与公开的 `xuanmou/kirin9905gexploit` 描述一致：Kirin 990 启动固件 TEE 加密，
  只能从 BootROM 下载模式下用漏洞让 TEE 解密到 DDR 再 dump）

## 3. `oeminfo`：`OEM_INFO v2.0` 明文条目表

在偏移 `0xb000` 处有 `OEM_INFO` 记录，条目区从 `0xb260` 开始，**每条 32 字节**：

```
u32 id | u8 flags[4] | char name[16] | u64 value
```

解析出的字段（本机值均为 0 / 默认）：

| name | id | 含义（据字段名） |
|---|---|---|
| `usb-debug` | 0x1 | USB 调试开关 |
| `ptrace` | 0x183 | ptrace 限制策略 |
| `double-free` | 0x186 | 内核保护策略 |
| `security_guard` | 0x1ff | 安全守护 |
| `verifyboot` | 0x200 | 安全启动校验 |
| `verity-enable` | 0x201 | dm-verity |
| `key-files` | 0x202 | 密钥文件 |
| `verified-state` | 0x203 | 校验状态 |
| `fblock` | 0x206 | **factory lock / 刷写锁** |
| `userlock` | 0x207 | **user lock / AVB 锁** |
| `check-su` | 0x208 | su 检测策略 |
| `kcode` / `kcode-syscall` | 0x282 / 0x283 | 内核代码篡改检测 |
| `se-hook` | 0x284 | SELinux hook 保护 |
| `root-prop` | 0x300 | root 属性检测 |
| `sysrw` | 0x305 | 系统可写检测 |
| `setids` | 0x380 | setuid 检测 |
| `se-enforcing` | 0x383 | SELinux enforcing |
| `root-procs` | 0x385 | root 进程检测 |

> 条目之后还有 `OEM_INFO` 字样、`EmotionUI_10.1.0` 残留、`verify_success` 等区块。
> 这些值在本机全是 0，但 `ro.boot.flash.locked=1` —— 说明**当前锁状态不是这些明文值单独决定的**。

## 4. 为什么不能直接改 `oeminfo` 解锁

公开资料（postmarketOS wiki《Unlocking Bootloaders - Huawei》、bootloader-unlock-wall-of-shame）：
- **Kirin ≤ 960**：FBLOCK 状态在 `nvme` 明文里，PotatoNV 之类工具可改
- **Kirin 970+（本机 Kirin 990）**：FBLOCK 状态放进 `oeminfo`，**带 RSA 签名**，
  验签公钥硬编码在 fastboot 固件内；userlock 密钥由硬件派生
- **EMUI 10 / Android 10+**：fastboot 已删除 userlock 解锁命令；只有华为私钥签名的
  `RDLOCK` 能永久修改 FBLOCK（付费工具持有的是 Kirin 970 级别的证书）
- **HarmonyOS 4.2**：另有防回滚，旧路子全部失效

所以：软件层修改 `oeminfo` 里的 `fblock/userlock` 会因为 RSA 验签失败被拒（甚至触发反回滚）；
而 fastboot 校验逻辑所在分区是 TEE 加密的，**没有可静态审计的固件本体**。

## 5. 唯一理论路线（本项目不做）

1. 拆机短接主板背面 0.1mm 间距的 Test Point → 进 BootROM 下载模式
2. 利用 BootROM 头部重发 / tail-chunk 递增 bug 绕过下载地址限制 → 任意地址写
3. 劫持 `usb/download_xloader` 返回地址跳过验签，patch fastboot 的 `fblock/userlock` 检查
4. 公开项目 `xuanmou/kirin9905gexploit` 仍在实验阶段：无端到端解锁验证、可能损坏 PCB

风险：拆机、短路、硬件变砖；且即使解锁也**没有** Kirin 990 的 AOSP/主线 Linux ROM。

## 6. boot.img → 内核反汇编（自用工具）

`boot` 分区里内核是 gzip 压缩的 arm64 Image（73 MB）。把 root 后拿到的 `/proc/kallsyms`
（234,461 个符号）贴回去，可生成带全部符号名的 ELF：

```bash
scripts/kernel-to-elf.py Image kallsyms_all.txt Image.elf
llvm-objdump-18 --disassemble --start-address=0xffffffc010466d38 Image.elf
# ffffffc010466d38 <noop_llseek> ...  与 EBG 偏移表 0x466d38 一致
```

之后可用 Hopper / REA 按符号名阅读内核代码（例如 futex PI、ashmem、configfs 路径）。
`Image.elf` 体积 85 MB，存在本地备份目录，不进仓库。

## 7. 内核侧也没有解锁接口

在解压出的内核 Image 的 234,461 个符号与字符串里 grep
`fastboot|oeminfo|userlock|fblock|rdlock|slock|hwdog`：只命中普通锁原语（`*_unlock`），
**没有任何 oeminfo/fastboot/解锁相关的驱动或 syscall 接口**。
即解锁校验完全在加密的 bootloader/TEE 里，内核提权够不到。
