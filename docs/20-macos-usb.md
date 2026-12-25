# 20 · macOS 上的 USB 维护和应用兼容性记录

适用范围为荣耀 30 Pro+（EBG-AN10）、HarmonyOS 4.2、Android API 31、机主用户 0。
下面的命令在项目根目录执行。当前设备上的桌面、安装包和配置可能已变化，先查实机状态。

## 只读应用核查

确认只连接了自己的目标手机。设备 ID、账号、密钥、应用清单、日志和备份均留在仓库外，参见[脱敏规则](07-sanitization.md)。

```sh
adb -d shell getprop ro.boot.product.hardware.sku
adb -d shell am get-current-user
umask 077
mkdir -p "$HOME/.local/share/honor-ssh"
adb -d shell sh < scripts/macos/app-audit.sh > "$HOME/.local/share/honor-ssh/apps.tsv"
```

清单覆盖当前用户的第三方应用。脚本只解析应用版本、桌面入口和系统保留的最近一次 Java 崩溃、原生崩溃或无响应记录。没有入口的后台服务也会出现在清单中。历史记录不能证明当前版本仍然崩溃。核对修复时应比较时间戳，另测启动、登录、同步和网络。

精简前先记录默认角色、键盘、共享 UID 和安装来源。保持系统安装器、WebView、电话、短信、当前桌面和至少一个可用键盘。检查是否有本地文档、游戏进度、离线地图或设备绑定需要单独备份。

- 先用 `pm disable-user --user 0` 做可逆测试，回退时恢复原先的启用状态。
- `pm uninstall -k --user 0` 请求保留数据，无法保证重装后保留登录。系统应用卸载更新后可能重新露出出厂版本。用不带 `-u` 的包列表和 `pm path` 复核。
- `install-existing` 返回成功仍要验证 APK 路径、启动入口和版本。没有 APK 时需要同签名兼容安装包。
- 本次测试中，移除 Termux:Widget 后 Termux 在发通知时因共享 UID 归属报错。恢复 [清单](../scripts/apk-manifest.txt)中的同签名 Widget 0.13.0 后，终端和 Termux:X11 可以启动。不要盲目删除共享 UID 插件。
- 华为电源管理可能冻结后台进程。前台 HTTPS 也超时时要分别检查解析、连接和 TLS，不能只据此判断应用缺联网权限。

## 仅通过 USB 连接 Termux

手机需要 Termux、OpenSSH 和已生成的 Ed25519 主机密钥。Mac 需要 Python 3、ADB 和 OpenSSH。
脚本适配本次维护用的本地目录布局，不会复制 ADB、安装密钥或自动注册后台任务。

1. 在可信 USB 连接上核对硬件型号和设备归属。首次绑定时，在 Mac 运行下面的命令。已有绑定请先比对，不要覆盖。
2. 在 Mac 为此用途单独生成 Ed25519 密钥，将**公钥**通过可信渠道放进手机 Termux 的 `~/.ssh/honor_usb_keys`。将 [启动脚本](../scripts/macos/start-honor-usb) 放进同目录。在 Termux 内将目录和脚本权限设为 700，公钥文件设为 600。私钥始终留在 Mac。
3. 从 Termux 的 `$PREFIX/etc/ssh/ssh_host_ed25519_key.pub` 取得主机公钥并独立核验指纹。在 Mac 的 `~/.ssh/honor30_usb.known_hosts` 写入一行 `honor30-usb ssh-ed25519 <主机公钥内容>`。不要关闭主机密钥检查。
4. 在手机 Termux 内执行 `~/.ssh/start-honor-usb`。监听地址限定为 127.0.0.1:8022，仅允许公钥认证。Mac 端使用临时 ADB 转发，结束时只移除本次端口。现有 SSH 会话不会自动重连。

```sh
# Mac 首次绑定，先确认设备归属
(
  set -euC
  umask 077
  dir="$HOME/.local/share/honor-ssh"
  mkdir -p "$dir" "$HOME/.ssh"
  test "$(adb -d shell getprop ro.boot.product.hardware.sku)" = EBG-AN10
  device_id=$(adb -d get-serialno)
  test -n "$device_id" && test "$device_id" != unknown || exit 1
  printf '%s\n' "$device_id" | shasum -a 256 | cut -d' ' -f1 > "$dir/device.sha256"
  ssh-keygen -t ed25519 -f "$HOME/.ssh/honor30_usb"
)
# 如果设置了口令，先用 ssh-add 将密钥加载到本机代理
python3 scripts/macos/honor.py ssh id
python3 scripts/macos/honor.py status
```

`status` 会查询现有 su 权限。普通 SSH 连接并不需要 su。只有显式执行 `monitor` 才会尝试在已有 Root 时以 Termux 的普通应用 UID 启动监听。此步骤依赖本机 Magisk 的降权参数。监控不获取 Root、不重启、不修改系统分区。检测到端口监听不代表 SSH 验证已通过，应再运行 `ssh id`。
创建 `~/.local/share/honor-ssh/pause-ssh` 即可暂停自动恢复。启动脚本与监控配合使用时不要在该路径放置其他程序。

## 可选的 launchd 定时检查

下面的示例只生成用户级配置。先将审核过的 honor.py 保存到私有目录，避免定时运行会随 Git 更新的代码。若已有同名任务，沿用原任务，不要重复注册。ADB 的路径需长期有效。

```sh
python3 - <<'PY'
from pathlib import Path
import os, plistlib, shutil, sys
os.umask(0o077)
base = Path.home() / ".local/share/honor-ssh"
adb = shutil.which("adb") or str(base / "adb")
if not os.access(adb, os.X_OK) or not (base / "device.sha256").is_file():
    raise SystemExit("先检查 ADB 和设备绑定")
label = "local.honor.usb-monitor"
plist = Path.home() / "Library/LaunchAgents" / (label + ".plist")
plist.parent.mkdir(parents=True, exist_ok=True)
if plist.exists():
    raise SystemExit("已有配置，停止")
script = base / "honor.py"
with script.open("xb") as out:
    out.write(Path("scripts/macos/honor.py").read_bytes())
with plist.open("xb") as out:
    plistlib.dump(dict(Label=label, RunAtLoad=True, StartInterval=90,
                       EnvironmentVariables={"ADB": adb},
                       ProgramArguments=[sys.executable, str(script), "monitor"]), out)
PY
```

确认后用 `launchctl bootstrap "gui/$(id -u)" "$HOME/Library/LaunchAgents/local.honor.usb-monitor.plist"` 加载。
用 `launchctl print "gui/$(id -u)/local.honor.usb-monitor"` 核对状态。
用 `launchctl bootout "gui/$(id -u)/local.honor.usb-monitor"` 停止任务。停止监控不会关闭手机上已经启动的 sshd。

## 界面和 Google 兼容性

- 本次使用原生 1080×2340、480 dpi、字体 1.0、动画倍率 0.5。调整前记下 `wm density`、`settings get system font_scale` 和三项全局动画倍率。低视力用户可能需要保留放大设置。
- [Meao](19-meao-iphone-cat.md) 的固定底栏和分组由用户选择。旧版本在安装后可能保留旧的应用列表。新版在包变更后合并刷新，保持原有隐藏列表和底栏设置。桌面搜索可输入包名来区分同名日历。源码更新需要原签名重新构建后才在手机上生效。
- 在此固件上普通安装的 Google Play 服务和商店报过跨用户交互、查询用户和读取设备配置错误。权限定义中的 INSTALLED 不代表授予应用。以 `dumpsys package` 的 granted 值和当前崩溃时间为准。参考 [Android 特权权限文档](https://source.android.com/docs/core/permissions/perms-allowlist)。
- 测试 [microG 官方发布版](https://github.com/microg/GmsCore/releases/tag/v0.3.19.252432) 的 Huawei 构建前核对官方摘要和 APK 签名。Services、Companion 与原版服务及商店存在同包名签名冲突，框架也有 provider 冲突。替换会丢失相关组件的本地数据，需单独授权。Companion 不提供商店界面。
- 首轮出现 SERVICE_INVALID，后两轮客户端均与服务建立绑定。Keep 出现账号选择入口。启动和服务绑定均不能证明 Google 登录、同步、推送或播放成功。本次未完成这些验证，结果也不保证适用于其他固件。

## 本地验证

```sh
python3 -m unittest discover -s scripts/macos -v
sh -n scripts/macos/app-audit.sh
sh -n scripts/macos/start-honor-usb
```
