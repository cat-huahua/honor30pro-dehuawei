# Nyan Cat 猫主题 + 按类型分类桌面

## 1. 猫照片筛选（只选真正有猫的图）

- 手机相册 2000+ 张图片先通过 adb 拉到电脑（只读，不改/不删原图）。
- 用 `torchvision` 的 SSDLite MobileNetV3（COCO，含 `cat` 类）批量检测，阈值 0.2 得到候选；
  **检测器会误报**（实测把鸡、截图/卡通里的猫也报出来），所以必须人工看 CONTACT SHEET 确认。
- 只采用确认是用户家猫（棕白猫）的照片，含小孩/截图的不用。

## 2. 生成 Nyan Cat 主题（[scripts/nyan-theme.py](../scripts/nyan-theme.py)）

- 以 Pixel Perfect.hwt 解包目录为底：保留它的 `com.android.systemui` 等二进制（Pixel 通知栏/状态栏不变）。
- 替换壁纸/预览/锁屏：
  - 主屏壁纸：用户猫照片（封面裁切）+ 星空 + 像素风 Nyan Cat（Pink pop-tart 身体 + 彩色拖尾 + 猫头/腿）+ 底部彩虹条；竖屏 1440x3200。
  - 锁屏壁纸：另一张猫照片 + 彩虹条 + 小 Nyan Cat。
  - 预览图：用生成后的壁纸更新 `preview/cover.jpg` 等。
  - `description.xml` 改名 Nyan Cat 猫咪；补 `info.json`（本地主题识别需要）。
- 构建出的 `.hwt` 可直接推 `/sdcard/Huawei/Themes/Nyan_Cat.hwt`，原主题另存 `Pixel_Perfect_Orig.hwt`。

### 华为主题管理器的坑

- 直接应用自定义 hwt 时，主题管理器弹「您的主题引擎版本过低，请点击下载并安装升级至最新版本」，
  连原版 Pixel Perfect 重新应用也弹（说明是华为主题引擎升级校验/本地缓存状态导致的），不是 hwt 损坏。
- **绕法**：不用它应用壁纸，直接设置系统壁纸：
  ```bash
  # 在 Termux 里（termux-api 已装，Termux 服务需在运行）
  termux-wallpaper -f ~/nyan_home_portrait.jpg      # 主屏
  termux-wallpaper -l -f ~/nyan_lock.jpg            # 锁屏
  ```
  （adb 下以 Termux uid 运行 `termux-wallpaper` 也可；输出 `Wallpaper set successfully!`）
- 通知栏/状态栏的 Pixel 风格仍由已应用的 Pixel Perfect 主题提供；猫/彩虹视觉来自系统壁纸。
- 原图、原 Pixel Perfect.hwt 都保留，不删除。

## 3. 桌面：先试过 Fast Draw 分类（已换掉）

- （历史方案）启动器：**Fast Draw**（F-Droid `peterfajdiga.fastdraw`，GPLv3，内置分类图标）。
  它无论怎么调都会保留一条分类标签栏（`headerbtm` 只能挪到底部），用户最终要求「不要横条，直接抄 Pixel/iPhone」，
  所以默认桌面已换成下面的 Lawnchair。Fast Draw 和分类配置保留作备用。
- 设为默认 HOME：`cmd role add-role-holder --user 0 android.app.role.HOME peterfajdiga.fastdraw`
- Fast Draw 首次启动会把所有可启动 Activity 写进
  `/data/data/peterfajdiga.fastdraw/shared_prefs/categories.xml`（键 `app&#0;包名&#0;Activity`，值为分类名）；
  分类顺序在 `categoryorder.xml`（`<int name="分类" value="顺序"/>`）。
- 用规则脚本把全部包归到 11 个主类（避免 26 类把顶部标签挤在一起）：
  通讯（微信/QQ/邮件/电话/短信/输入法）、社交、相册相机、影音、游戏、学习办公、
  购物出行、网络、工具、电脑（终端/Kali/模拟器）、系统设置。
- 写入后重启 Fast Draw；顶部 11 个分类图标可左右滑动，所有可启动 App 都在对应页里。

## 4. 其他同时修好的

- Termux:X11 touchMode 改 `2`（模拟触摸屏），Kali 终端中文输入用微信输入法实测通过。
- 微信输入法在 Android 15 VM 里也设为默认 IME；VM 由 `scripts/vm-android15.sh` 启动。
- 主题管理器/app 崩溃（kvstore/coreSa）是 OSS 模式停用了华为核心服务导致的；需要时临时启用再重启即可，
  之后仍可重新按 OSS 清单禁用（本次已恢复禁用 99 个）。

## 5. 当前生效：Pixel 风格桌面（Lawnchair，无分类栏）

- 安装 [Lawnchair 14 Beta 3](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v14.0.0-beta3)
  （`app.lawnchair`，开源 Pixel Launcher 复刻），设默认 HOME：
  `cmd role add-role-holder --user 0 android.app.role.HOME app.lawnchair`
- 效果（已截屏核对）：
  - 主屏：壁纸 + 左上 At a Glance + 底部圆角 Dock（电话/短信/联系人/浏览器）+ Google 搜索条，**没有任何分类横条**。
  - 上滑（pull up）：Pixel 风格应用抽屉，顶部搜索框，4 列图标，系统全部应用按字母顺序。
  - 下拉（pull down）：Pixel Perfect 主题提供的圆角大卡片通知栏 + 大时钟 + 毛玻璃壁纸；
    展开的快捷开关是系统自带的圆角卡片控制中心（蓝圆按钮 + 亮度条）。
- Fast Draw 的 11 类分类配置（`/data/data/peterfajdiga.fastdraw/shared_prefs/categories.xml`）仍保留，需要时可切回。

## 6. 真·Nyan Cat（YouTube 视频截图，不是手绘像素）

- 官方原视频 `QH2-TGUlwu4` 已失效；用 `yt-dlp --js-runtimes node` 下载官方
  `2yJgwwDcgV8`（Nyan Cat! [Official]）720x480 片段，ffmpeg 抽帧。
- 抠图修正：画面内容实际从 x=92 到 x=627；x=88..91、628..631 是压缩混色黑边/过渡列，
  裁剪 `(92,0,628,480)` 后用「与蓝底颜色距离 < 55 的像素做四边连通域填充」把背景变透明，
  比单纯阈值少了白星空边的蓝晕，也不会留下竖黑线。
- 合成（[scripts/nyan-theme.py](../scripts/nyan-theme.py) 里的猫照片路径不变）：
  - 主屏 `nyan_home_real.jpg`：用户家猫坐姿照暗化 + 真 Nyan 放在**左下角毯子上方**（不挡猫脸）；
  - 锁屏 `nyan_lock_real.jpg`：用户家猫脸部特写 + 真 Nyan 放在**右上角黑色毛发处**（不挡眼睛）。
- 应用方式仍是 Termux `termux-wallpaper -f/-l`（见上面第 2 节）；文件在 Termux home `~/nyan_home_real.jpg` / `~/nyan_lock_real.jpg`。
- 注：视频帧版权归原作者，仓库里不放视频/帧图，只记录方法和本地路径。

## 7. Winlator（Taiko819 分支）图形修复与 GPU 提速

- 设备：Kirin 990 / Mali-G76。问题：画面糊、GPU 频率一直 166MHz（`gpu_scene_aware` 调速器不认 Wine）。
- 修复（细节和源码留在本机 `~/文档/ChatGPT/REA/taigu819/phone/`，不进公开仓库）：
  1. **纹理缩放从最近邻改为面积平均（box filter）+ alpha 预乘**：`d3d11_texture_budget.c` 的 `resize()`；
     D3D11 代理 DLL 仍把静态单 mip 彩色纹理压到 512（内存限制，手机只有 7.6GB，1024 会 OOM），
     但采样不再锯齿/闪烁，边缘无黑边。已在 Wine 上跑像素级自测（2048/1024/540/1920x1080/1024x2048 全 0 误差）。
  2. **游戏分辨率 960x544 → 1920x1080**：容器的 `screenSize` 和快捷方式 `-screen-width/height` 同步改，
     画面不再被合成器二次放大，清晰度明显提高。
  3. **GPU 锁频**：root 下 `echo 600000000 > /sys/class/devfreq/gpufreq/min_freq`（最高频）；
     `root-watch.sh` 检测到 `com.taiko819.winlator` 在前台就每 10 秒维持 600MHz，离开前台恢复 166MHz。
  4. 原 DMA 同步图层（每次 `vkQueueSubmit` 后 `vkQueueWaitIdle`）**保留**：试过去掉强制等待（探针 0 误差），
     但真实游戏会卡在加载黑屏，所以没采用。
- VM（Android 15 模拟器）太吃电脑资源：默认停用、无自启，脚本 `scripts/vm-android15.sh` 仍可手动启动，需要时再用。
