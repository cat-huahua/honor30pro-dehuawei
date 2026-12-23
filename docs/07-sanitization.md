# 脱敏规则

公开仓库只放**与设备无关**的方法、脚本、包名清单和结论。以下内容一律**不进仓库**，
只保存在本地私密目录（权限 700）：

| 类别 | 例子 | 去向 |
|---|---|---|
| 设备唯一标识 | 序列号、IMEI/MEID、MAC、Android ID、Build 指纹里的构建号 | `~/honor30pro-notes-private/DEVICE-FACTS.md` |
| 账号 | 华为账号、邮箱、手机号、应用登录态 | 私密目录 |
| 个人应用清单 | `pm list packages -3` 的真实结果 | 私密目录 `manifests/` |
| APK / 应用数据 / 照片 / 日志 | 备份文件、`/sdcard` 数据 | 私密目录 / `/mnt/vm` |
| 网络 | 内网 IP、Wi-Fi SSID/密码、路由器 | 不写入 |
| 取证材料 | kallsyms、pstore、exp.log、截屏 | 私密目录 `logs/` |

## 发布前检查（提交前跑一遍）

```bash
# 拿真实值逐一 grep（不要把这些值写进脚本本身）
grep -rnE "<序列号>|<IMEI>|<MAC>|<个人应用包名>" . --exclude-dir=.git && echo LEAK!
```

`.gitignore` 已排除 `*.apk`、`*.log`、`*config.gz`、`*kallsyms*`、`apks/`、`manifests/`、
`device-dump/`、`screenshots/` 等。

## 许可证注意

- 本仓库原创内容：MIT
- 上游（IonStack-EBG、EBG-AN00-TempRoot、Magisk、Kali NetHunter、Termux 等）**不打包**，只在
  `THIRD-PARTY.md` 里引用
- 系统/第三方 APK 著作权归各自开发者，**只做个人备份，不公开分发**
