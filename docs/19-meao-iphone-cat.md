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
- **仿 iPhone 主屏**：顶部自绘 iOS 风格状态栏（时间、信号、WiFi、电池）；4×5 图标网格、左右滑动翻页；
  页面圆点；底部毛玻璃 Dock；最底部 Home Indicator；用满顶部挖孔区和底部导航区。
- **猫猫按钮**：所有应用图标裁成**猫头轮廓（带猫耳朵）**；Dock 里图库/相册按钮固定是**粉色猫脸**；
  Meao 自己的桌面图标也是猫脸（`make-cat-icon.py` 生成，不含私人照片）。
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
  Meao 自绘顶部/底部，所以上下区域都被利用。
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
