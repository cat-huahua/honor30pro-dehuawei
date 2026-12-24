# 邮件账号/授权保留（不掉登录）与微信

## 结论先说

- **华为邮件（`com.huawei.email`）留在 OSS 模式里保持启用**，不要 disable/uninstall，也不要清它的数据。
  账号、OAuth/授权令牌、邮件缓存都在它的 `/data/data` + `/data/user_de/0` 私有目录里，
  重启/切模式/升级 Termux 都不会让它掉登录。
- 它的 **授权令牌是 App 绑定的（Keystore + 私有加密库）**，不能直接"搬"给 K-9 Mail / Thunderbird；
  换开源邮件客户端需要重新登录（用户手动输账号密码或 OAuth）。
  所以"搬账号和授权、不掉登录"的正确做法是：**保留原 App 并整包备份/可恢复**，不是把 token 导给别的 App。
- 微信（`com.tencent.mm`）同理：第三方 App，不动数据；在 OSS 模式下保持启用；用 Fcitx5 中文输入。

## 备份（需要临时 root + 已解锁）

```bash
scripts/mail-backup.sh
# 默认输出到 ~/honor30pro-notes-private/backups/mail/<时间>/
#   data_data.tgz   /data/data/com.huawei.email（账号、授权、缓存）
#   user_de_0.tgz   /data/user_de/0/com.huawei.email（设备加密区数据）
#   accounts.txt    dumpsys account（含邮箱地址，属私密）
```

产物含邮箱地址与令牌，**只放私有目录，绝不提交 git**。

## 恢复（换机/误删/重置后）

前提：同签名同版本华为邮件（系统包，通常跟着固件在），已临时 root、已解锁。

```bash
adb push data_data.tgz /data/local/tmp/
adb push user_de_0.tgz /data/local/tmp/
adb shell "su -c '
  pm enable com.huawei.email 2>/dev/null
  tar -xzf /data/local/tmp/data_data.tgz -C /data/data
  tar -xzf /data/local/tmp/user_de_0.tgz -C /data/user_de/0
  chown -R \$(stat -c %u:%g /data/data/com.huawei.email) /data/data/com.huawei.email
  chown -R \$(stat -c %u:%g /data/user_de/0/com.huawei.email) /data/user_de/0/com.huawei.email
  restorecon -R /data/data/com.huawei.email /data/user_de/0/com.huawei.email
'"
```

如果只是普通重启：不需要恢复，数据一直在。

## 检查清单

- [ ] `pm list packages -d | grep huawei.email` 应该**没有输出**（没被禁用）。
- [ ] OSS 模式用的 `scripts/huawei-oss-list.txt` **不包含** `com.huawei.email`（已确认不包含）。
- [ ] 不要用 `pm clear com.huawei.email`（会清登录）。
- [ ] 备份至少留一份到 `/mnt/vm/honor30pro-backup/` 或 NAS（私密目录）。

## 微信与中文输入

- 微信从 Kali 启动：`phone-ctl open com.tencent.mm`（实际在 Android 层显示，Termux:X11 可以切后台）。
- 打字：用 Fcitx5 for Android 拼音（见 docs/12）；微信内长按输入框粘贴 `phone-ctl clipboard set "中文"` 也行。
- 微信的聊天记录/登录保存在 `/data/data/com.tencent.mm`，不要清数据；是否备份由用户决定（体积大、含隐私）。
