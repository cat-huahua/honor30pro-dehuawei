# REA 静态分析记录（脱敏）

## 工具

- REA CLI 6.7.0（`npx -y rea-agents@6.7.0`）
- Android 引擎：调用方自备的 `jadx-headless-mcp-0.7.1-all.jar`（REA 校验版本必须是 0.7.1）
- `sed`/人工复核清单 XML；原始 APK、完整 Evidence JSON 存本地私密目录，不提交

## 方法

1. `adb shell pm path <pkg>` → `adb pull` 导出华为系统 APK（仅个人设备）
2. `rea inspect-android-package <apk>` 解码清单、权限、组件
3. 对可疑组件 `rea inspect-android-method` 反编译方法体，检查
   `getCallingUid/getCallingPackage/checkCallingPermission/enforce*Permission` 调用
4. 结论逐条对照 `AndroidManifest.xml` 的 `exported` 与 `permission/readPermission/writePermission`

## 观察（对象版本为本机 4.2.0.121 对应版本）

| 包 | 版本 | 权限数 | 高权限示例 | 导出组件概览 |
|---|---|---|---|---|
| com.huawei.hicloud | 12.1.0.303 | 24 | MANAGE_USERS、WRITE_SECURE_SETTINGS、INTERACT_ACROSS_USERS_FULL、HW_SIGNATURE_OR_SYSTEM | activity 6（导出 4）、provider 2（导出 0） |
| com.huawei.android.pushagent | 11.1.24.300 | 25 | — | receiver 6（导出 4） |
| com.huawei.security.privacycenter | 14.0.0.833 | 53 | MANAGE_USERS、WRITE_SECURE_SETTINGS、INTERNAL_SYSTEM_WINDOW、GET_INSTALLED_APPS | activity 42（导出 13）、service 7（导出 3）、receiver 1（导出 1）、provider 10（导出 8） |
| com.huawei.systemmanager | 14.0.0.750 | 136 | sharedUserId=android.uid.system、MANAGE_USERS、WRITE_SECURE_SETTINGS、READ_PHONE_STATE、READ_CONTACTS_PRIVATE_INFO | activity 143（导出 44）、service 52（导出 13）、receiver 25（导出 20）、provider 34（导出 28） |

## 初步“找 bug”尝试与结论（阴性）

重点看了 `com.huawei.systemmanager`（system uid 共享）的无 `permission` 属性导出 Provider：

- `BlockRulesProvider`（通话/短信骚扰拦截开关）
- `AdvMsgBlockProvider`（广告短信拦截）
- `FeatureLevelProvider`（特性等级查询）
- `PushProvider`（HMS 推送）
- 隐私中心 `PermissionDataProvider`（权限配置数据）

**结果：** 这些 Provider 在清单里都声明了 `readPermission`/`writePermission`（`protectionLevel=signatureOrSystem`
或 `com.huawei.permission.READ_HW_PERMISSION/WRITE_HW_PERMISSION`），普通第三方 App 无法直接调用。
方法体里没有额外 UID 校验，但权限层已经拦住，**不构成无权限导出漏洞**。

- `AdvMsgBlockProvider.call` 额外用 `getCallingPackage()=="com.android.mms"` 做白名单，`BlockRulesProvider.query/update`
  仅读写拦截开关数据库。`FeatureLevelProvider.call` 只返回固定特性值（`HivoiceSupport → 2`）。

> 注意：初次自动过滤只看 `android:permission` 会误报；必须同时检查 `readPermission` /
> `writePermission` / `path-permission`。本表已复核。

## 局限

- 仅做了清单/方法级静态检查，未做动态调用验证、未做 native 库分析
- `com.huawei.health`（290MB）等大包尚未逐一分析
- 结论只针对本机固件版本，不构成对其他版本的推断
