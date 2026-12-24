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

## 3. 桌面：所有 App 按类型分类（Fast Draw）

- 启动器：**Fast Draw**（F-Droid `peterfajdiga.fastdraw`，GPLv3，内置分类图标）。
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
