# 去华为（用户态）

原则：**不删系统分区**，只用 Android 包管理器做**可逆**操作：

- `pm uninstall --user 0 <pkg>`：为当前用户移除（`cmd package install-existing <pkg>` 可装回）
- `pm disable-user --user 0 <pkg>`：冻结（`pm enable <pkg>` 解冻）
- 执行前把当前状态导出留档；每阶段只动少量包并立即验证（拨号、短信、Wi-Fi、相机、输入法、重启）

> 华为/荣耀的框架与硬件相关服务（`systemserver`、`harmonyos.foundation`、`systemmanager`、
> `ims`、`webview`、`security*`、`camera`、`msdp/motionservice`、`iaware`、`dsdscardmanager` 等）
> **不要动**。Launcher / 输入法 / 联系人 必须先装好开源替代再换。
> 依赖 HMS Core（`com.huawei.hwid`）的应用（华为渠道游戏、部分国内 App 的推送登录）在移除后会失效。

## 第一层：安全移除（广告/推荐/内容/云/服务）

应用市场、浏览器、Celia、搜索、HiBoard、杂志锁屏、视频、音乐、阅读、游戏中心、
快应用、服务App、Tips、华为云备份、查找手机、远程密码、主题、壁纸、AI 语音、HiCar、
智慧家居、多屏协同/一碰传/隔空投送、PC 助手、工程/诊断/日志回传等。

完整清单见 `scripts/dehuawei.sh` 的 `TIER1` 数组（dry-run 默认）。

## 第二层：可选移除（取决于你是否用）

- 华为账号 / HMS Core（`com.huawei.hwid`）、HMS 推送（`com.huawei.android.pushagent`）
- 华为钱包 / 公交卡 / 支付（`com.huawei.wallet*`）——**先确认卡和余额已迁走**
- 运动健康（`com.huawei.health`）——有华为手表/手环则别动
- 华为云同步（`com.huawei.contacts.sync`、`com.huawei.assetsync*`）
- 系统更新（`com.huawei.android.hwouc`）——临时 root 场景下建议冻结，避免 OTA 冲突

## 第三层：必须先装开源替代再换

- 桌面 `com.huawei.android.launcher` → Lawnchair / KISS
- 输入法 `com.huawei.ohos.inputmethod` / `com.baidu.input_huawei` → HeliBoard / FUTO 等
- 联系人/拨号/短信/日历/照片/文件/相机/备忘录/邮件/录音/时钟/计算器/天气 → Fossify 套件、Open Camera、K-9 等

## 回滚

```bash
# 恢复被 uninstall --user 0 移除的包
adb shell cmd package install-existing <pkg>
# 解冻
adb shell pm enable <pkg>
```

若桌面/输入法被换坏：`adb shell am start -n <launcher activity>` 或进安全模式（长按关机→安全模式）处理。

## 本机执行结果（EBG-AN10）

- `dehuawei.sh --freeze tier1` + `--freeze tier2` 共冻结 108 个包（全部 `disabled-user`，可一键 `pm enable` 恢复）
- 核心/硬件包保持启用（launcher、输入法、systemserver、foundation、systemmanager、ims、webview、camera、
  contacts、settings、蓝牙、msdp、motionservice、iaware、powergenie 等）
- 个别包（如 `com.huawei.parentcontrol`）返回 `not allowed to disable this package`，跳过
- 解冻：`scripts/dehuawei.sh --revert-freeze tier1`（tier2 同理）
- 注意：`pm disable-user` 只是冻结、数据保留；若确认不再需要可改用 `pm uninstall --user 0`
  （会删除该用户数据，`cmd package install-existing` 可装回 APK）
