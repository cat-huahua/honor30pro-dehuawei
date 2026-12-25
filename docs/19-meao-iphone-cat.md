# 19 · Meao：仿 iPhone + 猫猫按钮 + 自动猫壁纸/视频的原生桌面

> 状态（2026-12-25）：用户已把 Honor 手机切回**华为原厂桌面/手势导航**，Meao APK 已卸载、`meao-wallpapers.timer` 已停用；
> `root-stabilize.sh` 已去掉 Meao 专属导航/appops 逻辑，只保留 root 授权、广告拦截（AdGuard DNS）、Android 15 属性伪装等。
> 本目录代码保留，需要时可重新安装 `scripts/meao/install-meao.sh`。

## 为什么换掉 Redroid 全屏显示
Redroid（Android 15）+ AVNC 在手机上是通过 VNC 画面串流：
- SwiftShader 软件渲染 + droidVNC 截屏 → 卡顿/延迟，手感慢；
- 分辨率缩放 + 宿主隐藏后仍可能留边、画面糊；
- 而且宿主本身能原生流畅跑，不需要为「像 iPhone」绕一圈 VNC。

所以主屏改为原生运行的 **Meao**（本仓库 `scripts/meao/`，纯 Java 自定义 View，无第三方库、无 Gradle）：
- Android 12 宿主 / Android 15 Redroid 都能装；
- 打开就是仿 iPhone 主屏，速度快、铺满整块屏幕。

## Meao 做了什么
- **仿 iPhone 主屏 + 正常 Android 底部**：顶部自绘 iOS 风格状态栏（时间、信号、WiFi、电池）；4×6 图标网格、
  左右滑动翻页；页面圆点；底部毛玻璃 Dock；**最底部是正常 Android 三键导航栏（◁ / ○ / □）**，
  自绘在 Meao 里（返回/主页/最近任务），不再用 iPhone Home 条；
  修复了旧 targetSdk=23 在华为上被保留底部 193px、无法铺满的问题：targetSdk 提到 28 + FLAG_LAYOUT_NO_LIMITS，
  窗口 Requested h 从 2147 变为 2340，整块屏幕（顶部挖孔区 + 底部导航区）都用满。
- **不再上滑露出华为（自绘最近任务 + 三键模式）**：
  - 之前全局 `policy_control immersive.full=*` + 华为手势导航时，从底边上滑停顿会弹出华为桌面
    `com.huawei.android.launcher/.quickstep.RecentsActivity`（华为状态栏/华为 Nyan 壁纸/“最近无运行应用”）；
  - 现在系统设回 **三键导航**（`secure navigation_mode=0`、`secure_gesture_navigation=0`、`secure_gesture_navigation_normal=0`）
    并删除全局 `policy_control`；**Meao 自己的所有界面**（主屏/Settings/搜索/壁纸选择/最近任务/图库/视频）
    用 `SYSTEM_UI_FLAG_IMMERSIVE_STICKY` 隐藏宿主状态栏/导航栏并自绘；**其他第三方应用**保留系统正常三键栏可返回/回桌面；
  - 主屏内容区上滑或底边上滑都打开 **Meao 自绘 `RecentsActivity`**（UsageStats 最近应用列表：图标、名称、上次使用时间、
    单条 × 移除、清除全部、点击打开；无记录时可点按钮授予使用情况访问）；
  - 三键栏右侧 □ 也改为打开 Meao 最近任务，不再调用 `statusbar.showRecentApps`（华为 Recents）；
  - `GestureExclusion` 通过反射调用 `setSystemGestureExclusionRects` 排除底部 72dp + 左右边缘 32dp；
  - 实测：系统三键模式下从底边上滑停顿 → `com.meao.launcher/.RecentsActivity`（不再是华为 Recents）；华为设置等
    第三方应用里仍能正常看到宿主三键导航栏。
- **干净圆角图标 + 猫脸图库**：普通应用按钮改成干净的 iOS 圆角方形（真实应用图标）；
  Dock 最后一个是**粉色猫脸按钮**，点击打开**华为原版图库**（`com.huawei.photos`，自动成片/时刻功能用华为的）。
- **仿 Apple 主屏 + 文件夹分组**：
  - 精选常用/好用的应用到主屏（最多 24 个/页，含社交/支付/地图/办公/视频/应用商店/开源工具/Fossify 全套/相机等）；
  - 其余全部应用自动装进 iOS 风格**文件夹**（2×2 迷你图标预览，点开是毛玻璃卡片 + 4 列图标网格，多应用可上下滑动）：
    **Hacker**（Termux 全家桶、NetHunter/KEX/Store/NHTerm/NHVNC、cSploit、SuperSU、RethinkDNS 等黑客/安全/Termux 工具）、
    **Tools**（测量/投屏/NFC/遥控/打印/浏览器/输入法等）、
    **Huawei**（相机外的华为实用系统应用：图库、计算器、日历、时钟、指南针、联系人、邮件、文件管理、记事本、录音机、天气、手电筒、地图等；
    只保留白名单，其余华为广告/视频/阅读/浏览器/钱包/健康等预装不显示）、
    **Social / Media / Study / Games / Others**；
  - 长按任意应用（主屏/文件夹/资源库均可）可**隐藏到资源库的「隐藏应用 · Secret」组**，再次长按恢复。
- **App 资源库 + 搜索（仿 Apple）**：
  - 主屏左滑最后一页是 **App Library**：顶部搜索框 + 全部应用按上述分类分组、组内按名称排序；
  - 点搜索框打开 **Meao 搜索页**：可搜索所有应用（含隐藏/不常用应用），显示图标/名称/分类；
  - 华为/荣耀只收录白名单里的实用系统应用，其余预装包不进入列表。
- **应用商店**：Aurora Store（Google Play 客户端，F-Droid 版 v4.8.6 安装包已装）、APKPure、F-Droid、Droid-ify、HiGoPlay、NetHunter Store 等，
  常用商店直接固定在主屏（系统本身无 GMS，所以用 Aurora 登录 Google 账号后下载 Play 应用）。
- **Meao Settings（Android 15 浅色 Material You 风格，可上下滚动，约 55 个按钮/开关；用华为原厂页面，去掉华为账号/无用项）**：
  - **快捷 Quick**：华为设置（原厂完整设置主页面）、应用资源库（全部应用）、搜索应用；
  - **显示与主题**：晕车模式、主题、深色模式开关（`cmd uimode night yes/no`）、自动轮播壁纸、选择固定壁纸、显示和亮度、自动亮度开关、自动旋转开关；
  - **网络与连接**：飞行模式+分项（允许蜂窝/Wi-Fi/蓝牙）、WLAN 直接开关、WLAN 设置、WLAN 高级设置、
    蓝牙直接开关、蓝牙设置、移动网络、个人热点、NFC、VPN、打印、流量使用情况、系统广告拦截；
  - **声音与通知**：免打扰、声音和振动、通知管理；
  - **应用**：应用管理、默认应用、特殊访问权限、使用情况访问权限、应用内存、华为图库；
  - **电池与存储**：电池/省电模式、电池优化、耗电排行、手机管家、存储、清理加速；
  - **隐私与安全**：位置信息、安全、生物识别和密码、锁屏设置、更多安全设置、隐私、设备管理、受信任的凭据、支付保护中心、病毒查杀、备份和恢复；
  - **系统与无障碍**：语言和地区、输入法、日期和时间、无障碍、开发者选项、关于手机；
  - 直接开关：WLAN/蓝牙（root `svc`）、自动亮度/自动旋转（root `settings put system`）、深色模式（root `cmd uimode night`）；
    其余用标准 Action 或实测可用的华为组件打开原厂页面（如手机管家 `com.huawei.systemmanager/.mainscreen.MainScreenActivity`、
    病毒查杀 `...AntiVirusActivity`、清理加速 `...SpaceCleanActivity`、应用内存、锁屏设置、设备管理、受信任凭据、支付保护、WLAN 高级设置等）；
  - **已去掉不实用/华为账号相关**：华为账号/账号中心/云空间/会员/我的华为、超级终端、健康使用手机、隐私空间、应用分身、
    系统更新(OTA 已禁用)、恢复系统应用、用户与账户、查找设备、手机克隆/华为分享等均不放入列表；华为相关账号/云包本身也已禁用。
  - 原有 Meao 专属开关：
  - **晕车模式 Vehicle Motion Cues**（仿 Apple）：前台服务 + 透明悬浮层，在屏幕左右边缘各画 7 个白色圆点，
    随线性加速度/晃动反向漂移（无传感器时柔和周期运动），缓解坐车看屏幕晕车；需要 `SYSTEM_ALERT_WINDOW`
    与 `FOREGROUND_SERVICE`，`appops set com.meao.launcher SYSTEM_ALERT_WINDOW allow` 授予；通知渠道用反射兼容旧 android.jar 编译。
  - **可配置飞行模式**：
    - 主开关「飞行模式」+ 三个分项「允许蜂窝 / GSM」「允许 Wi-Fi」「允许蓝牙」，默认全不允许（标准飞行模式全关）；
    - 允许 Wi-Fi / 蓝牙：官方 `cmd connectivity airplane-mode enable` 后用 root `svc wifi/bluetooth enable` 拉回，
      实测空中模式开着仍可 Wi-Fi/蓝牙在线；
    - 允许蜂窝 / GSM：Android 12 官方飞行模式会把蜂窝射频 POWER_OFF，单纯 `svc data enable` 无法恢复；
      因此切到**软件飞行模式**：关闭官方飞行模式（蜂窝射频/通话/数据保持在线），只关 Wi-Fi/蓝牙，
      实测 `airplane_mode_on=0`、`mRadioPowerState=1`、`mobile_data=1`、Wi-Fi/蓝牙按分项关闭；取消允许蜂窝则切回官方飞行模式（射频 POWER_OFF）。
      关主开关时官方关闭并恢复 Wi-Fi/蓝牙/数据。
    - 全部 root 命令通过 `/debug_ramdisk/su -c`（Magisk 内存态 su），Meao uid 的 su 授权写入 `root-stabilize.sh` 每次 root 后自动执行。
  - **系统广告拦截 AdGuard DNS**：切换 Private DNS（`private_dns_mode=hostname` + `private_dns_specifier=dns.adguard-dns.com`），
    全系统 Wi-Fi/移动网络 DNS 层拦截广告/追踪域名；另在 `debloat-adblock.sh` 关闭华为广告/推荐设置项（`location_huawei_ads=0`、
    `harmony_launcher_recommend=0`、`load_online_resource=0` 等）。
  - **免打扰 Do Not Disturb**：直接开关（已通过 `settings put secure enabled_notification_policy_access_packages com.meao.launcher` 授权）；
  - **壁纸**：`自动轮播壁纸` 开关 + `选择固定壁纸`（WallpaperPickerActivity：自动轮播 tile + 12 张壁纸缩略图网格，
    选固定后写 `wallpaper_auto=false` + `wallpaper_selected=<文件名>`，HomeView 每秒检查 prefs 热刷新；默认自动轮播）；
  - **主题 Theme**：默认 **浅色 Android 15（Pixel Material You：柔和薄荷白底 + 白卡片 + Pixel 绿 `#006C4C` + 彩色圆图标）**，
    可一键切绿色黑客主题（黑 + 荧光绿）；系统侧也 `cmd uimode night no` 使用浅色模式（`install-meao.sh`/`root-stabilize.sh` 写入）；
    主屏无壁纸时的 fallback 渐变和 Dock/三键栏配色同步改成浅色 Material You；
  - 整个 Settings 已重写为 **Android 15 / Pixel Material You 浅色风格**：大标题、白色 24dp 圆角卡片、左侧彩色圆形图标
    （WLAN/蓝牙/飞行/显示/主题/壁纸/声音/通知/应用/电池/存储/安全/位置/系统等按类别配色 + Canvas 矢量小图标）、M3 开关；
  - **华为图库**、**Android 系统设置**入口。
- **去掉华为云空间购买提示 + 停用预装垃圾（可逆）**：`scripts/meao/debloat-adblock.sh` 统一执行
  `pm disable-user --user 0`：华为云/备份/会员（hicloud、assetsync、assetsyncservice、hwid、hms.dupdateengine、localBackup、
  privatespace、trustspace、hmsapp.litegames.hmservice、onekeylock.hmservice、ohos.healthservice、hifolder、contacts.sync）
  + 视频/阅读/应用市场/浏览器/钱包/健康/智能家居/音乐/游戏/推荐/我的华为等预装；
  并卸载旧桌面（Lawnchair、Olauncher）和 AVNC（`pm uninstall --user 0`）。恢复：`adb shell pm enable --user 0 <pkg>`。
  之前禁用的 OTA/更新与云空间包也保留在脚本里（幂等）。
- **Meao Photos（仿 Apple 照片 + 华为式自动成片）**：
  - 打开是黑色仿 iOS Photos：3 列圆角缩略图网格，支持上下滚动、点选多张；
  - 顶部 `自动成片` / 底部 `一键成片`：用 **MediaCodec + EGL**（纯 Java，无 ffmpeg 依赖）在手机本地把照片编码成
    H.264 MP4（720×1280@24fps，Ken Burns 轻缩放 + 交叉淡入淡出），保存到
    `/sdcard/Meao/videos/meao_auto_<时间>.mp4`；实测 9 张猫壁纸 16.2 秒视频约 3 秒生成完；
  - 选中的照片优先，未选则默认取前 9 张（Meao 猫壁纸优先，然后是系统相册最近照片，共最多 150 张列表、成片最多 12 张）；
  - 底部 `播放视频` 用内置 VideoActivity 循环播放刚生成的视频，同样带底部正常 Android 三键导航栏。
- **猫猫壁纸**：读取 `/sdcard/Meao/wallpapers/meao_*.jpg`；默认每 18 秒淡入淡出自动轮播（可在 Settings 关掉并固定一张静态壁纸）。
- **自动生成猫壁纸/视频**（`meao-wallpapers.py`）：
  - 只读你放进私有目录的**已确认含猫照片**（默认不放公开仓库，公开仓库只有代码）；
  - 每张猫照自动生成 4 种 1080×2340 仿 iOS 壁纸：全屏铺满 `full`、虚化背景圆角卡片 `card`（已去掉被嫌丑的猫爪，只留一条细线）、
    毛玻璃大卡片 `glass`、渐变猫头 `cathead`（共 12 张；`card/glass/cathead` 均不再画底部 Meao 文字，避免被主屏图标/Dock 挡住）；
  - `--video` 用 ffmpeg 自动合成 720×1560 循环猫猫视频 `/sdcard/Meao/videos/meao_cat_loop.mp4`；
  - `MeaoWallpaperService` 是可选动态壁纸，循环播放该视频（系统选择动态壁纸时选 Meao 即可）。
- **自动更新**：`auto-wallpapers.sh` + systemd 用户定时器 `meao-wallpapers.timer`（每天 03:00 + 开机 2 分钟）
  会重新扫描私有猫照目录、生成壁纸和视频并推送到手机 `/sdcard/Meao`，再重启 Meao 刷新。
  猫照源目录路径放在私有 `~/.config/meao/cat-src`，不进入公开仓库。
- **宿主全屏**：`settings put global policy_control immersive.full=*` 隐藏华为状态栏/导航栏，
  Meao 自绘顶部状态栏 + 底部正常 Android 三键栏，所以上下区域都被利用且整屏 1080×2340 无黑边。
- **默认主屏**：`cmd package set-home-activity --user 0 com.meao.launcher/.MainActivity` 设为默认；
  Lawnchair/Olauncher 已卸载、AVNC 已卸载；Fossify Home 保留但界面中不显示（极端兜底）。Redroid 已停止并默认不自动展示
  （root-watch 中 `AUTO_TERMUX_BOOT`/`AUTO_REDROID_VIEW` 默认 0，需要时再设 1 开启）。

## 构建与安装
```bash
# 依赖: aapt apksigner zipalign android-sdk-platform-23 / javac / d8 / ffmpeg / python3-PIL
scripts/meao/build.sh /tmp/meao.apk

# 用私有猫照目录生成壁纸+视频并推到手机（路径仅本地私有）
printf '%s\n' "$HOME/meao-cat-photos" > ~/.config/meao/cat-src   # 换成你自己的猫照目录
scripts/meao/auto-wallpapers.sh

# 安装 APK、设为默认主屏、切系统三键导航+清全局沉浸、授权悬浮窗/DND/使用情况访问、开启系统级广告拦截、停用华为预装垃圾
scripts/meao/install-meao.sh

# 单独重跑去广告/去预装（可逆）
scripts/meao/debloat-adblock.sh

# root 后自动执行：授权 Meao uid su + 悬浮窗 appops + 私有 DNS
scripts/root-stabilize.sh
```

## 隐私
- 公开仓库只有代码/脚本/自绘猫脸图标生成器；**不包含**任何用户猫照片、生成壁纸、视频或 `.config` 路径。
- 猫照只取人工确认「画面里只有自家猫」的照片（之前 Nyan 主题筛选出的那组）。
