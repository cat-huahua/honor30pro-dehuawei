# 假 OTA 服务器（"假官网"）实验：可以骗过 DNS/TLS，但骗不过包签名

方法同 hacked-router 的"假云端"：DNS/hosts 劫持 + 自签 CA + 本机 HTTPS 假服务器 + `adb reverse`。

## 1. 找 OTA 域名

从 HwOUC（`com.huawei.android.hwouc`）反编译源码与 `/data/data/.../shared_prefs`、日志里提取：
`query.hicloud.com`、`update-drcn.platform.hicloud.com`、`cqs-drcn.emui.hicloud.com`、
`grs.dbankcloud.cn/.com`、`hivoiceadmin-drcn.platform.dbankcloud.cn`、`petalmaps.com`、
`update.dbankcdn.com`、`configserver.platform.hicloud.com`、`psi-global.emui.dbankcloud.com` 等。

## 2. 绕过的两个华为拦截点

1. **root 检测**（`PayCenterUtils.isRootedByUserForPay`，已反编译确认）：
   读 `persist.sys.root.status`（非 0 即拦）与 `Settings.Secure is_trustspace_enabled`。
   Magisk `resetprop persist.sys.root.status 0` 即可放行。
2. **证书固定**（`SecureX509SingleInstance` → `SecureX509TrustManager`）：
   它**优先加载** `/data/user_de/0/com.huawei.android.hwouc/files/aegis/hmsrootcas.bks`（若存在，无 hash 校验），
   不存在才用 APK assets 里的 `hmsrootcas.bks`。
   用 BouncyCastle 生成只含自签 CA 的 BKS 写进去（root），HwOUC 就会信任假服务器的 TLS 证书。

配合：`hosts`（在 init mount namespace 里 bind mount）把域指向 `127.0.0.1`，
`adb reverse tcp:8443` + `iptables -t nat REDIRECT 443→8443`，假服务器收到：

```
POST https://update-drcn.platform.hicloud.com/BL/v1/VersionCheck
POST https://cqs-drcn.emui.hicloud.com/service/out/sds/v1/queryEnterpriseByDeviceId
```

请求体含设备型号/指纹/证书等（**含序列号等标识，原始日志只存私密目录**）。
我们的假响应（空版本列表）被接受 → HwOUC 显示"已是最新版本"。

## 3. 为什么到此为止

- 假服务器可以诱导 HwOUC 下载我们提供的 URL，但**真正安装**在 recovery / update 引擎里：
  包要过 `CryptHelper::verifySignature`（RSA-2048 + ECDSA 证书，见 docs/08），
  还要过版本/deviceID/防回滚检查；没有华为私钥，伪造升级包进不了安装阶段。
- 实验后已恢复：原 `hmsrootcas.bks`（34118 字节）、原 hosts、移除 iptables 规则与 CA。
- 可复现脚本/配置存于本地 `~/honor30pro-work/fakeota/`（不随仓库分发自签私钥）。

## 4. 结论

DNS/LAN 假 OTA 能把"检查更新"整条链路接管到本地，但**升级包的密码学验签 + 硬件安全启动**
仍在华为控制下；与 Singtel 不同（对方信任链可被自签证书打穿），这里卡在 RSA 签名。

## 5. Android 15 伪装的坑（实测）

把 `ro.build.version.sdk` 改成 35 后，华为桌面等 App 会按 `Build.VERSION.SDK_INT>=33` 走新 API 分支
（如 `PackageManager.PackageInfoFlags.of(long)`），但 Android 12 framework 没有这些类方法 →
`NoSuchMethodError` 崩溃循环。因此最终采用 **safe 伪装**：`release=15`、型号 `Pixel 8`/`Google`、
指纹 `google/shiba/shiba:15/...`、`ro.build.version.emui=EmotionUI_15.0.0`，而 **`sdk` 保持 31**；
软重启框架后桌面正常，Settings「型号代码」显示 Pixel 8。完整 sdk=35 仅作实验选项（`android15`）。
