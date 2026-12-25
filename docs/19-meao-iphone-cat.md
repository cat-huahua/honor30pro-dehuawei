# 19 · Meao：仿 iPhone + 猫猫按钮 + 自动猫壁纸/视频的原生桌面

## 为什么换掉 Redroid 全屏显示
Redroid（Android 15）+ AVNC 在手机上是通过 VNC 画面串流：
- SwiftShader 软件渲染 + droidVNC 截屏 → 卡顿/延迟，手感慢；
- 分辨率缩放 + 宿主隐藏后仍可能留边、画面糊；
- 而且宿主本身能原生流畅跑，不需要为「像 iPhone」绕一圈 VNC。

所以主屏改为原生运行的 **Meao**（本仓库 `scripts/meao/`，纯 Java 自定义 View，无第三方库、无 Gradle）：
- Android 12 宿主 / Android 15 Redroid 都能装；
- 打开就是仿 iPhone 主屏，速度快、铺满整块屏幕。

## Meao 做了什么
- **仿 iPhone 主屏 + 正常 Android 底部**：顶部自绘 iOS 风格状态栏（时间、信号、WiFi、电池）；4×5 图标网格、
  左右滑动翻页；页面圆点；底部毛玻璃 Dock；**最底部是正常 Android 三键导航栏（◁ / ○ / □）**，
  自绘在 Meao 里（返回/主页/最近任务），不再用 iPhone Home 条；
  修复了旧 targetSdk=23 在华为上被保留底部 193px、无法铺满的问题：targetSdk 提到 28 + FLAG_LAYOUT_NO_LIMITS，
  窗口 Requested h 从 2147 变为 2340，整块屏幕（顶部挖孔区 + 底部导航区）都用满。
- **猫猫按钮**：所有应用图标裁成**猫头轮廓（带猫耳朵）**；Dock 里 Photos 按钮固定是**粉色猫脸**；
  Meao 自己的桌面图标也是猫脸（`make-cat-icon.py` 生成，不含私人照片）。
- **像华为但不用华为**：主屏隐藏 `com.huawei.*` / `com.honor.*` / Lawnchair / AVNC；
  Dock 用开源套件替代：Fossify Phone（猫头电话）、Fossify Messages（猫头信息）、
  Fennec F-Droid 浏览器（猫头浏览器）、Meao Photos（粉色猫脸相册）。其他已装的开源替代：
  Fossify Contacts / Calendar / Clock / Notes / File Manager / Music Player、F-Droid、Termux 等都在网格里。
- **Meao Photos（仿 Apple 照片 + 华为式自动成片）**：
  - 打开是黑色仿 iOS Photos：3 列圆角缩略图网格，支持上下滚动、点选多张；
  - 顶部 `自动成片` / 底部 `一键成片`：用 **MediaCodec + EGL**（纯 Java，无 ffmpeg 依赖）在手机本地把照片编码成
    H.264 MP4（720×1280@24fps，Ken Burns 轻缩放 + 交叉淡入淡出），保存到
    `/sdcard/Meao/videos/meao_auto_<时间>.mp4`；实测 9 张猫壁纸 16.2 秒视频约 3 秒生成完；
  - 选中的照片优先，未选则默认取前 9 张（Meao 猫壁纸优先，然后是系统相册最近照片，共最多 150 张列表、成片最多 12 张）；
  - 底部 `播放视频` 用内置 VideoActivity 循环播放刚生成的视频，同样带底部正常 Android 三键导航栏。
- **猫猫壁纸自动轮播**：读取 `/sdcard/Meao/wallpapers/meao_*.jpg`，每 18 秒淡入淡出切换下一张。
- **自动生成猫壁纸/视频**（`meao-wallpapers.py`）：
  - 只读你放进私有目录的**已确认含猫照片**（默认不放公开仓库，公开仓库只有代码）；
  - 每张猫照自动生成 3 种 1080×2340 仿 iOS 壁纸：全屏夜景 `full`、虚化背景卡片 `card`、猫头剪影 `cathead`；
  - `--video` 用 ffmpeg 自动合成 720×1560 循环猫猫视频 `/sdcard/Meao/videos/meao_cat_loop.mp4`（Ken Burns 轻动效）；
  - `MeaoWallpaperService` 是可选动态壁纸，循环播放该视频（系统选择动态壁纸时选 Meao 即可）。
- **自动更新**：`auto-wallpapers.sh` + systemd 用户定时器 `meao-wallpapers.timer`（每天 03:00 + 开机 2 分钟）
  会重新扫描私有猫照目录、生成壁纸和视频并推送到手机 `/sdcard/Meao`，再重启 Meao 刷新。
  猫照源目录路径放在私有 `~/.config/meao/cat-src`，不进入公开仓库。
- **宿主全屏**：`settings put global policy_control immersive.full=*` 隐藏华为状态栏/导航栏，
  Meao 自绘顶部状态栏 + 底部正常 Android 三键栏，所以上下区域都被利用且整屏 1080×2340 无黑边。
- **默认主屏**：`cmd package set-home-activity --user 0 com.meao.launcher/.MainActivity` 设为默认；
  Lawnchair 不再作为默认启动器（保留仅作极端兜底，界面中看不到）。Redroid 已停止并默认不自动展示
  （root-watch 中 `AUTO_TERMUX_BOOT`/`AUTO_REDROID_VIEW` 默认 0，需要时再设 1 开启）。

## 构建与安装
```bash
# 依赖: aapt apksigner zipalign android-sdk-platform-23 / javac / d8 / ffmpeg / python3-PIL
scripts/meao/build.sh /tmp/meao.apk

# 用私有猫照目录生成壁纸+视频并推到手机（路径仅本地私有）
printf '%s\n' "$HOME/meao-cat-photos" > ~/.config/meao/cat-src   # 换成你自己的猫照目录
scripts/meao/auto-wallpapers.sh

# 安装 APK、设为默认主屏、隐藏宿主状态栏
scripts/meao/install-meao.sh
```

## 隐私
- 公开仓库只有代码/脚本/自绘猫脸图标生成器；**不包含**任何用户猫照片、生成壁纸、视频或 `.config` 路径。
- 猫照只取人工确认「画面里只有自家猫」的照片（之前 Nyan 主题筛选出的那组）。
