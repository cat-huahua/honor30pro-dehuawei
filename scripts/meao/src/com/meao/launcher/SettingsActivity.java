package com.meao.launcher;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;

/** Meao Settings：Android 15 (Pixel Material You) 浅色风格；完整设置按钮（去华为账号/无用项），Meao 专属开关。 */
public class SettingsActivity extends Activity {
    private SettingsView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean alive = true;
    private boolean radioBusy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            java.lang.reflect.Field f = lp.getClass().getField("layoutInDisplayCutoutMode");
            f.setInt(lp, 1);
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
        view = new SettingsView(this);
        setContentView(view);
    }

    private void applyImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersive();
            refresh();
        }
    }

    private void refresh() {
        if (view != null) { GestureExclusion.apply(view); view.rebuildRows(); view.invalidate(); }
    }

    @Override public void onResume() { super.onResume(); alive = true; refresh(); }
    @Override public void onPause() { alive = false; super.onPause(); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private boolean isWifiOn() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Throwable t) { return false; }
    }

    private boolean isBtOn() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            return a != null && a.isEnabled();
        } catch (Throwable t) { return false; }
    }

    private boolean isNightOn() {
        try { return Settings.Secure.getInt(getContentResolver(), "ui_night_mode", 1) == 2; }
        catch (Throwable t) { return false; }
    }

    private void toggleWifi() {
        if (radioBusy) return;
        final boolean nv = !isWifiOn();
        toast(nv ? "正在开启 WLAN…" : "正在关闭 WLAN…");
        new Thread(new Runnable() {
            @Override public void run() {
                RadioControl.setWifi(nv);
                try { Thread.sleep(700); } catch (InterruptedException ignored) { }
                runOnUiThread(new Runnable() { @Override public void run() { refresh(); } });
            }
        }).start();
    }

    private void toggleBt() {
        if (radioBusy) return;
        final boolean nv = !isBtOn();
        toast(nv ? "正在开启蓝牙…" : "正在关闭蓝牙…");
        new Thread(new Runnable() {
            @Override public void run() {
                RadioControl.setBt(nv);
                try { Thread.sleep(700); } catch (InterruptedException ignored) { }
                runOnUiThread(new Runnable() { @Override public void run() { refresh(); } });
            }
        }).start();
    }

    private void toggleSystemToggle(final String key, final boolean nv) {
        final String cmd;
        final String okMsg;
        if ("autorotate".equals(key)) { cmd = "settings put system accelerometer_rotation " + (nv ? 1 : 0); okMsg = nv ? "自动旋转已开启" : "自动旋转已关闭"; }
        else if ("autobright".equals(key)) { cmd = "settings put system screen_brightness_mode " + (nv ? 1 : 0); okMsg = nv ? "自动亮度已开启" : "自动亮度已关闭"; }
        else { cmd = "cmd uimode night " + (nv ? "yes" : "no"); okMsg = nv ? "深色模式已开启" : "浅色模式已开启"; }
        toast("正在设置…");
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = RadioControl.execSu(cmd) != null;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!ok) toast("设置失败：需要 root 权限");
                        else toast(okMsg);
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void toggleMotion() {
        if (MotionCuesService.isOn(this)) {
            stopService(new Intent(this, MotionCuesService.class));
            getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("motion_cues_on", false).apply();
            toast("晕车模式已关闭");
            refresh();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            toast("请允许 Meao 显示在其他应用上层");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) { }
            return;
        }
        Intent i = new Intent(this, MotionCuesService.class);
        try {
            startService(i);
            toast("晕车模式已开启：屏幕两侧动态圆点");
        } catch (Throwable t) {
            toast("晕车模式启动失败: " + t.getClass().getSimpleName());
        }
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (alive) {
                    if (!MotionCuesService.isOn(SettingsActivity.this)) toast("晕车模式未启动（请检查悬浮窗权限）");
                    refresh();
                }
            }
        }, 700L);
    }

    private void toggleDnd() {
        boolean want = !CarMode.isDndOn(this);
        boolean ok = CarMode.setDnd(this, want);
        if (!ok) {
            toast("请允许 Meao 使用免打扰权限");
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }
            catch (Throwable t) {
                try { startActivity(new Intent("android.settings.ZEN_MODE_SETTINGS")); } catch (Throwable ignored) { }
            }
        }
        refresh();
    }

    private void toggleAirplane() {
        if (radioBusy) return;
        final boolean want = !RadioControl.isAirplane(this);
        radioBusy = true;
        toast(want ? "正在开启飞行模式…" : "正在关闭飞行模式…");
        refresh();
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = RadioControl.setAirplane(SettingsActivity.this, want);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        radioBusy = false;
                        if (!ok) toast("切换失败：需要 root 权限");
                        else toast(want ? "飞行模式已开启" : "飞行模式已关闭");
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void toggleAllow(final String key) {
        if (radioBusy) return;
        final boolean cur;
        if (RadioControl.KEY_ALLOW_GSM.equals(key)) cur = RadioControl.allowGsm(this);
        else if (RadioControl.KEY_ALLOW_WIFI.equals(key)) cur = RadioControl.allowWifi(this);
        else cur = RadioControl.allowBt(this);
        final boolean nv = !cur;
        if (RadioControl.KEY_ALLOW_GSM.equals(key)) {
            radioBusy = true;
            refresh();
            new Thread(new Runnable() {
                @Override public void run() {
                    final boolean ok = RadioControl.setAllowGsmDuringAirplane(SettingsActivity.this, nv);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            radioBusy = false;
                            if (!ok) toast("蜂窝切换失败：需要 root 权限");
                            else toast(nv ? "已允许蜂窝/GSM（软件飞行模式）" : "已关闭蜂窝/GSM（官方飞行模式）");
                            refresh();
                        }
                    });
                }
            }).start();
            return;
        }
        RadioControl.setAllow(this, key, nv);
        refresh();
        if (RadioControl.isAirplane(this)) {
            new Thread(new Runnable() {
                @Override public void run() {
                    if (RadioControl.KEY_ALLOW_WIFI.equals(key)) RadioControl.setWifi(nv);
                    else RadioControl.setBt(nv);
                }
            }).start();
        }
    }

    private void toggleAdBlock() {
        final boolean want = !RadioControl.isAdBlockOn(this);
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = RadioControl.setAdBlock(want);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!ok) toast("设置失败：需要 root 权限");
                        else toast(want ? "广告拦截已开启（AdGuard DNS）" : "广告拦截已关闭");
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void toggleWallpaperAuto() {
        boolean cur = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getBoolean("wallpaper_auto", true);
        getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("wallpaper_auto", !cur).apply();
        toast(!cur ? "壁纸：自动轮播" : "壁纸：固定当前壁纸");
        refresh();
    }

    private void openWallpaperPicker() {
        try { startActivity(new Intent(this, WallpaperPickerActivity.class)); }
        catch (Throwable t) { toast("无法打开壁纸选择"); }
    }

    private void openHuaweiGallery() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage("com.huawei.photos");
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.huawei.ohos.photos");
            if (i == null) i = new Intent(this, GalleryActivity.class);
            startActivity(i);
        } catch (Throwable t) {
            try { startActivity(new Intent(this, GalleryActivity.class)); } catch (Throwable ignored) { }
        }
    }

    private void openSystemSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) { }
    }

    private void openActions(String... actions) {
        for (String a : actions) {
            try {
                Intent i = new Intent(a);
                i.addCategory(Intent.CATEGORY_DEFAULT);
                startActivity(i);
                return;
            } catch (Throwable ignored) { }
        }
        toast("无法打开该设置页");
    }

    private void openComponent(String pkg, String cls, String... fallbackActions) {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(pkg, cls));
            startActivity(i);
            return;
        } catch (Throwable ignored) { }
        openActions(fallbackActions);
    }

    private void openAppLibrary() {
        try {
            getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("open_library_pending", true).apply();
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            i.putExtra("open_library", true);
            startActivity(i);
            finish();
        } catch (Throwable t) {
            try { startActivity(new Intent(this, MainActivity.class)); } catch (Throwable ignored) { }
        }
    }

    private void openSearch() {
        try { startActivity(new Intent(this, SearchActivity.class)); }
        catch (Throwable t) { toast("无法打开搜索"); }
    }

    class Row {
        String key, title, sub;
        boolean toggle, on, dim, section;
        float h;
        RectF r = new RectF();
    }

    class SettingsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final ArrayList<Row> rows = new ArrayList<>();
        private float scrollY = 0, maxScroll = 0, contentTop, contentBottom;
        private float downX, downY, startScroll;
        private boolean dragging = false;
        private float pressDownX = -1, pressDownY = -1;

        SettingsView(Activity a) {
            super(a);
            d = getResources().getDisplayMetrics().density;
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        void rebuildRows() {
            rows.clear();
            boolean ap = RadioControl.isAirplane(SettingsActivity.this);
            boolean soft = RadioControl.isSoftAirplane(SettingsActivity.this);
            boolean plane = MotionCuesService.isOn(SettingsActivity.this);
            boolean dnd = CarMode.isDndOn(SettingsActivity.this);
            boolean white = MeaoTheme.isWhite(SettingsActivity.this);
            boolean adb = RadioControl.isAdBlockOn(SettingsActivity.this);
            boolean wpAuto = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getBoolean("wallpaper_auto", true);
            String wpSel = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getString("wallpaper_selected", "");
            boolean wifi = isWifiOn();
            boolean bt = isBtOn();
            boolean night = isNightOn();
            boolean autorot = false, autobright = false;
            try {
                autorot = Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) != 0;
                autobright = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                        == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
            } catch (Throwable ignored) { }

            addSection("快捷 Quick");
            rows.add(row("huawei_settings", "华为设置（原厂完整设置）", "直接打开华为原厂设置主页面（不含华为账号）", false, false));
            rows.add(row("library", "应用资源库（全部应用）", "Hacker / Tools / Huawei / 社交 / 媒体 / 学习 / 游戏", false, false));
            rows.add(row("search", "搜索应用", "搜索所有应用（含隐藏应用）", false, false));
            rows.add(row("dock", "Dock 应用（底部 4 个）", "默认按使用频率自动选；点进去可手动替换 4 个应用", false, false));

            addSection("显示与主题 Display & Theme");
            rows.add(row("motion", "晕车模式 Vehicle Motion Cues",
                    plane ? "已开启 · 左右屏幕边缘动态圆点" : "关闭 · 屏幕边缘动态圆点，缓解乘车晕车", true, plane));
            rows.add(row("theme", "主题 Theme",
                    white ? "浅色 Android 15（Material You，默认）" : "绿色黑客主题 Green Hacker", true, white));
            rows.add(row("darkmode", "深色模式 Dark theme", night ? "已开启 · 系统与华为应用使用深色模式" : "已关闭 · 系统浅色模式", true, night));
            rows.add(row("wp_auto", "自动轮播壁纸", wpAuto ? "已开启 · 每 18 秒切换一张猫猫壁纸" : "已关闭 · 使用固定壁纸", true, wpAuto));
            rows.add(row("wp_pick", "选择固定壁纸",
                    (!wpAuto && wpSel != null && !wpSel.isEmpty()) ? ("当前固定：" + wpSel + " · 点击重新选择") : "点击选择一张固定壁纸（静态）", false, false));
            rows.add(row("display", "显示和亮度", "亮度 / 护眼模式 / 休眠 / 色彩模式", false, false));
            rows.add(row("autobright", "自动亮度", autobright ? "已开启 · 根据环境光自动调节亮度" : "已关闭 · 使用手动亮度", true, autobright));
            rows.add(row("autorotate", "自动旋转屏幕", autorot ? "已开启 · 旋转手机时自动横竖屏切换" : "已关闭 · 锁定竖屏", true, autorot));

            addSection("网络与连接 Network");
            rows.add(row("airplane", "飞行模式 Airplane Mode",
                    radioBusy ? "正在切换…" : (ap ? (soft ? "已开启（保留蜂窝：软件飞行模式，仅关 Wi-Fi/蓝牙）" : "已开启 · 下方分项决定保留哪些无线连接") : "关闭 · 开启后可允许蜂窝 / Wi-Fi / 蓝牙"), true, ap));
            if (ap) {
                Row g = row("gsm", "允许蜂窝 / GSM", "保留蜂窝射频/通话/数据（软件飞行模式：只关 Wi-Fi/蓝牙）", true, RadioControl.allowGsm(SettingsActivity.this));
                g.dim = true; rows.add(g);
                Row wf = row("wifi", "允许 Wi-Fi", "飞行模式下保留 Wi-Fi", true, RadioControl.allowWifi(SettingsActivity.this));
                wf.dim = true; rows.add(wf);
                Row btr = row("bt", "允许蓝牙", "飞行模式下保留蓝牙", true, RadioControl.allowBt(SettingsActivity.this));
                btr.dim = true; rows.add(btr);
            }
            rows.add(row("wlan", "WLAN", wifi ? "已开启 · 点击右侧开关切换" : "已关闭 · 点击右侧开关切换", true, wifi));
            rows.add(row("wlan_settings", "WLAN 设置", "WLAN 列表 / 已保存网络", false, false));
            rows.add(row("wlan_advanced", "WLAN 高级设置", "WLAN 直连 / WPS / 高级选项", false, false));
            rows.add(row("bt_toggle", "蓝牙", bt ? "已开启 · 点击右侧开关切换" : "已关闭 · 点击右侧开关切换", true, bt));
            rows.add(row("bt_settings", "蓝牙设置", "已配对设备 / 设备名称 / 接收文件", false, false));
            rows.add(row("mobile", "移动网络", "移动数据 / 接入点 / 漫游", false, false));
            rows.add(row("hotspot", "个人热点", "WLAN 热点 / 蓝牙共享 / USB 共享", false, false));
            rows.add(row("nfc", "NFC", "NFC 开关与默认付款应用", false, false));
            rows.add(row("vpn", "VPN", "虚拟专用网络设置", false, false));
            rows.add(row("print", "打印", "系统打印服务", false, false));
            rows.add(row("datausage", "流量使用情况", "移动数据 / Wi-Fi 流量统计", false, false));
            rows.add(row("adblock", "系统广告拦截 AdGuard DNS",
                    adb ? "已开启 · Private DNS 全系统拦截广告与追踪域名" : "关闭 · 开启后全系统 DNS 层去广告", true, adb));

            addSection("声音与通知 Sound & Notifications");
            Row dr = row("dnd", "免打扰 Do Not Disturb",
                    dnd ? "已开启（Do Not Disturb）" : "已关闭（Do Not Disturb）", true, dnd);
            if (!CarMode.hasDndAccess(SettingsActivity.this)) dr.sub = "未授权 · 点击授权后开关";
            rows.add(dr);
            rows.add(row("sound", "声音和振动", "铃声 / 媒体音量 / 振动 / 静音模式", false, false));
            rows.add(row("notif", "通知管理", "应用通知 / 锁屏通知 / 横幅通知", false, false));

            addSection("应用 Apps");
            rows.add(row("apps", "应用管理", "查看 / 停用 / 卸载 / 强制停止应用", false, false));
            rows.add(row("default_apps", "默认应用", "默认浏览器 / 电话 / 短信 / 桌面等", false, false));
            rows.add(row("special", "特殊访问权限", "悬浮窗 / 修改系统设置 / 通知使用权等", false, false));
            rows.add(row("usage_access", "使用情况访问权限", "授予 Meao 后最近任务可记录最近应用", false, false));
            rows.add(row("app_memory", "应用内存", "各应用内存占用 / 正在运行", false, false));
            rows.add(row("gallery", "华为图库", "照片 / 自动成片（华为原版图库）", false, false));

            addSection("电池与存储 Battery & Storage");
            rows.add(row("battery", "电池 / 省电模式", "省电模式 / 电池设置", false, false));
            rows.add(row("battery_opt", "电池优化", "忽略电池优化的应用", false, false));
            rows.add(row("power_usage", "耗电排行", "查看各应用耗电情况", false, false));
            rows.add(row("phone_mgr", "手机管家", "华为手机管家：安全 / 清理 / 权限", false, false));
            rows.add(row("storage", "存储", "内部存储空间 / 存储管理", false, false));
            rows.add(row("cleanup", "清理加速", "垃圾清理 / 存储压缩", false, false));

            addSection("隐私与安全 Privacy & Security");
            rows.add(row("location", "位置信息", "定位开关 / 权限 / 高精度定位", false, false));
            rows.add(row("security", "安全", "安全中心 / 锁屏 / 支付保护", false, false));
            rows.add(row("biometrics", "生物识别和密码", "锁屏密码 / 指纹 / 人脸识别", false, false));
            rows.add(row("lockscreen", "锁屏设置", "锁屏样式 / 杂志锁屏 / 个性签名", false, false));
            rows.add(row("more_security", "更多安全设置", "加密和凭据 / 设备管理 / SIM 卡锁", false, false));
            rows.add(row("privacy", "隐私", "权限管理 / 隐私保护 / 敏感权限提醒", false, false));
            rows.add(row("device_admin", "设备管理", "设备管理器应用", false, false));
            rows.add(row("credentials", "受信任的凭据", "系统 / 用户证书", false, false));
            rows.add(row("payment", "支付保护中心", "支付应用安全保护", false, false));
            rows.add(row("antivirus", "病毒查杀", "华为手机管家病毒查杀", false, false));
            rows.add(row("backup", "备份和恢复", "备份 / 恢复 / 重置选项", false, false));

            addSection("系统与无障碍 System");
            rows.add(row("locale", "语言和地区", "系统语言 / 地区", false, false));
            rows.add(row("input", "输入法", "当前输入法 / 键盘管理", false, false));
            rows.add(row("datetime", "日期和时间", "自动时间 / 时区 / 24 小时制", false, false));
            rows.add(row("accessibility", "无障碍", "屏幕朗读 / 字体大小 / 放大手势等", false, false));
            rows.add(row("dev", "开发者选项", "USB 调试 / 动画缩放 / 后台进程限制", false, false));
            rows.add(row("about", "关于手机", "型号 / 版本 / 状态信息", false, false));

            float y = 0;
            float left = 14 * d, right = getWidth() > 0 ? getWidth() - 14 * d : 400 * d;
            boolean prevSub = false;
            for (Row rr : rows) {
                if (rr.section) {
                    rr.r.set(left, y, right, y + rr.h);
                    y += rr.h;
                    prevSub = false;
                    continue;
                }
                if (prevSub && !rr.dim) y += 8 * d;
                rr.r.set(left, y, right, y + rr.h);
                y += rr.h + 8 * d;
                prevSub = true;
            }
            float contentH = y + 12 * d;
            contentTop = 108 * d;
            contentBottom = getHeight() - NavBar.HEIGHT_DP * d;
            float avail = contentBottom - contentTop;
            maxScroll = Math.max(0, contentH - avail);
            if (scrollY > maxScroll) scrollY = maxScroll;
            if (scrollY < 0) scrollY = 0;
        }

        private void addSection(String title) {
            Row s = new Row(); s.section = true; s.title = title; s.h = 36 * d;
            rows.add(s);
        }

        private Row row(String key, String title, String sub, boolean toggle, boolean on) {
            Row r = new Row(); r.key = key; r.title = title; r.sub = sub; r.toggle = toggle; r.on = on; r.h = 78 * d;
            return r;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            GestureExclusion.apply(this);
            rebuildRows();
        }

        // ---------------- Android 15 / Material You 行图标 ----------------
        private int[] iconPalette(String key) {
            boolean white = MeaoTheme.isWhite(SettingsActivity.this);
            if (!white) return new int[]{0xFF10231A, MeaoTheme.accent(SettingsActivity.this)};
            String k = key == null ? "" : key;
            if (k.matches(".*(wlan|wifi|nfc|hotspot|adblock|airplane|bluetooth|bt_.*|mobile|datausage).*"))
                return new int[]{0xFFD6EEF5, 0xFF00639B};
            if (k.matches(".*(motion|theme|wp_.*|display|autobright|autorotate|darkmode).*"))
                return new int[]{0xFFDCE6FA, 0xFF1A5FD0};
            if (k.matches(".*(dnd|sound|notif).*"))
                return new int[]{0xFFFFE8D2, 0xFF9A4A00};
            if (k.matches(".*(library|search|apps|default_apps|special|usage_access|app_memory|gallery|cleanup|storage|battery|phone_mgr).*"))
                return new int[]{0xFFD7F2E5, 0xFF006C4C};
            if (k.matches(".*(location|security|biometrics|lockscreen|more_security|privacy|device_admin|credentials|payment|antivirus|backup).*"))
                return new int[]{0xFFFADBD8, 0xFFB3261E};
            if (k.matches(".*(locale|input|datetime|accessibility|dev|about|huawei_settings).*"))
                return new int[]{0xFFE7E0EC, 0xFF5A4A78};
            return new int[]{0xFFE3E8E5, 0xFF3C4A42};
        }

        private void drawRowIcon(Canvas canvas, String key, float cx, float cy) {
            int[] pal = iconPalette(key);
            int bg = pal[0], fg = pal[1];
            float rad = 18 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(bg);
            canvas.drawCircle(cx, cy, rad, p);
            Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setColor(fg);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1.9f * d);
            st.setStrokeCap(Paint.Cap.ROUND);
            st.setStrokeJoin(Paint.Join.ROUND);
            Paint fl = new Paint(Paint.ANTI_ALIAS_FLAG);
            fl.setColor(fg);
            fl.setStyle(Paint.Style.FILL);
            String k = key == null ? "" : key;
            if (k.matches(".*(wlan|wifi).*")) {
                canvas.drawArc(new RectF(cx - 10 * d, cy - 2 * d, cx + 10 * d, cy + 17 * d), 225, 90, false, st);
                canvas.drawArc(new RectF(cx - 6 * d, cy + 3 * d, cx + 6 * d, cy + 15 * d), 225, 90, false, st);
                canvas.drawCircle(cx, cy + 8 * d, 1.8f * d, fl);
            } else if (k.contains("bluetooth") || k.startsWith("bt")) {
                Path bt = new Path();
                bt.moveTo(cx - 4 * d, cy - 5 * d); bt.lineTo(cx + 5 * d, cy + 4 * d); bt.lineTo(cx, cy + 9 * d); bt.lineTo(cx, cy - 9 * d);
                bt.lineTo(cx + 5 * d, cy - 4 * d); bt.lineTo(cx - 4 * d, cy + 5 * d);
                canvas.drawPath(bt, st);
            } else if (k.contains("airplane")) {
                Path pl = new Path();
                pl.moveTo(cx - 9 * d, cy + 3 * d); pl.lineTo(cx + 9 * d, cy + 3 * d);
                pl.lineTo(cx + 4 * d, cy - 1 * d); pl.lineTo(cx + 1 * d, cy - 1 * d); pl.lineTo(cx, cy - 9 * d);
                pl.lineTo(cx - 2 * d, cy - 9 * d); pl.lineTo(cx - 3 * d, cy - 1 * d); pl.lineTo(cx - 7 * d, cy - 1 * d); pl.close();
                canvas.drawPath(pl, fl);
            } else if (k.matches(".*(display|wp_|autobright|autorotate|theme|darkmode).*")) {
                canvas.drawRoundRect(new RectF(cx - 9 * d, cy - 8 * d, cx + 9 * d, cy + 5 * d), 2.5f * d, 2.5f * d, st);
                canvas.drawLine(cx - 4 * d, cy + 9 * d, cx + 4 * d, cy + 9 * d, st);
                if (k.contains("wp") || k.contains("theme")) {
                    Path m = new Path(); m.moveTo(cx - 6 * d, cy + 3 * d); m.lineTo(cx - 2 * d, cy - 2 * d); m.lineTo(cx + 1 * d, cy + 1 * d); m.lineTo(cx + 3 * d, cy - 1 * d); m.lineTo(cx + 6 * d, cy + 3 * d);
                    canvas.drawPath(m, st);
                }
            } else if (k.contains("motion")) {
                for (int i = -1; i <= 1; i++) canvas.drawCircle(cx + i * 5.5f * d, cy, 1.8f * d, fl);
            } else if (k.matches(".*(adblock|security|privacy|payment|antivirus|lockscreen|more_security|device_admin|credentials).*")) {
                Path sh = new Path();
                sh.moveTo(cx, cy - 9 * d); sh.lineTo(cx + 8 * d, cy - 5 * d); sh.lineTo(cx + 7 * d, cy + 3 * d);
                sh.quadTo(cx + 4 * d, cy + 8 * d, cx, cy + 10 * d); sh.quadTo(cx - 4 * d, cy + 8 * d, cx - 7 * d, cy + 3 * d);
                sh.lineTo(cx - 8 * d, cy - 5 * d); sh.close();
                canvas.drawPath(sh, st);
                canvas.drawLine(cx - 3 * d, cy, cx + 3 * d, cy, st);
            } else if (k.contains("dnd")) {
                canvas.drawCircle(cx - 1 * d, cy, 8 * d, fl);
                p.setColor(bg); canvas.drawCircle(cx + 4 * d, cy - 3 * d, 7 * d, p);
            } else if (k.contains("sound")) {
                Path sp = new Path();
                sp.moveTo(cx - 8 * d, cy - 3 * d); sp.lineTo(cx - 4 * d, cy - 3 * d); sp.lineTo(cx + 1 * d, cy - 8 * d);
                sp.lineTo(cx + 1 * d, cy + 8 * d); sp.lineTo(cx - 4 * d, cy + 3 * d); sp.lineTo(cx - 8 * d, cy + 3 * d); sp.close();
                canvas.drawPath(sp, fl);
                canvas.drawArc(new RectF(cx - 1 * d, cy - 6 * d, cx + 9 * d, cy + 6 * d), -55, 110, false, st);
            } else if (k.contains("notif")) {
                canvas.drawArc(new RectF(cx - 7 * d, cy - 9 * d, cx + 7 * d, cy + 6 * d), 180, 180, false, st);
                canvas.drawLine(cx - 8 * d, cy + 5 * d, cx + 8 * d, cy + 5 * d, st);
                canvas.drawLine(cx, cy + 5 * d, cx, cy + 8 * d, st);
                canvas.drawCircle(cx, cy + 9 * d, 1.3f * d, fl);
            } else if (k.contains("search")) {
                canvas.drawCircle(cx - 2 * d, cy - 2 * d, 6 * d, st);
                canvas.drawLine(cx + 2.5f * d, cy + 2.5f * d, cx + 8 * d, cy + 8 * d, st);
            } else if (k.matches(".*(apps|library|default_apps|special|app_memory).*")) {
                for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++)
                    canvas.drawRoundRect(new RectF(cx - 8 * d + i * 9 * d, cy - 8 * d + j * 9 * d, cx - 2 * d + i * 9 * d, cy - 2 * d + j * 9 * d), 1.5f * d, 1.5f * d, fl);
            } else if (k.matches(".*(battery|power_usage|phone_mgr).*")) {
                canvas.drawRoundRect(new RectF(cx - 8 * d, cy - 5 * d, cx + 7 * d, cy + 5 * d), 2 * d, 2 * d, st);
                canvas.drawRect(cx + 8 * d, cy - 2 * d, cx + 10 * d, cy + 2 * d, fl);
                canvas.drawRect(cx - 5 * d, cy - 2.5f * d, cx + 3 * d, cy + 2.5f * d, fl);
            } else if (k.matches(".*(storage|cleanup).*")) {
                canvas.drawOval(new RectF(cx - 8 * d, cy - 8 * d, cx + 8 * d, cy - 2 * d), st);
                canvas.drawLine(cx - 8 * d, cy - 5 * d, cx - 8 * d, cy + 5 * d, st);
                canvas.drawLine(cx + 8 * d, cy - 5 * d, cx + 8 * d, cy + 5 * d, st);
                canvas.drawArc(new RectF(cx - 8 * d, cy + 2 * d, cx + 8 * d, cy + 8 * d), 0, 180, false, st);
            } else if (k.contains("location")) {
                canvas.drawCircle(cx, cy - 2 * d, 6 * d, st);
                canvas.drawCircle(cx, cy - 2 * d, 2 * d, fl);
                Path l = new Path(); l.moveTo(cx - 4 * d, cy + 3 * d); l.lineTo(cx, cy + 9 * d); l.lineTo(cx + 4 * d, cy + 3 * d);
                canvas.drawPath(l, fl);
            } else {
                // 默认：齿轮/圆环
                canvas.drawCircle(cx, cy, 7 * d, st);
                canvas.drawCircle(cx, cy, 2.2f * d, fl);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            canvas.drawColor(MeaoTheme.bg(SettingsActivity.this));
            if (rows.isEmpty()) rebuildRows();

            canvas.save();
            canvas.clipRect(0, contentTop, w, contentBottom);
            canvas.translate(0, contentTop - scrollY);
            for (Row r : rows) {
                if (r.section) {
                    tp.setColor(MeaoTheme.accent(SettingsActivity.this));
                    tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    tp.setTextSize(12.5f * d);
                    tp.setTextAlign(Paint.Align.LEFT);
                    canvas.drawText(r.title, 22 * d, r.r.top + 25 * d, tp);
                    continue;
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(r.dim ? MeaoTheme.inputBg(SettingsActivity.this) : MeaoTheme.card(SettingsActivity.this));
                canvas.drawRoundRect(r.r, 24 * d, 24 * d, p);
                drawRowIcon(canvas, r.key, r.r.left + 30 * d, r.r.top + 39 * d);
                float textLeft = r.r.left + 60 * d;
                float rightReserve = r.toggle ? 70 * d : 30 * d;
                float maxTextW = r.r.right - rightReserve - textLeft;
                tp.setTextAlign(Paint.Align.LEFT);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(15.8f * d);
                tp.setColor(MeaoTheme.text(SettingsActivity.this));
                canvas.drawText(ellipsizeWidth(tp, r.title, maxTextW), textLeft, r.r.top + 33 * d, tp);
                tp.setColor(MeaoTheme.sub(SettingsActivity.this));
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(11.2f * d);
                canvas.drawText(ellipsizeWidth(tp, r.sub, maxTextW), textLeft, r.r.top + 56 * d, tp);
                if (r.toggle) {
                    RectF sw = new RectF(r.r.right - 62 * d, r.r.top + 24 * d, r.r.right - 14 * d, r.r.top + 54 * d);
                    drawSwitch(canvas, sw, r.on);
                } else {
                    drawChevron(canvas, r.r.right - 26 * d, r.r.centerY());
                }
            }
            canvas.restore();

            // 固定头部（Android 15 大标题）
            p.setStyle(Paint.Style.FILL);
            p.setColor(MeaoTheme.bg(SettingsActivity.this));
            canvas.drawRect(0, 0, w, contentTop, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(34 * d);
            tp.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Settings", 20 * d, 66 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(11.8f * d);
            canvas.drawText("Meao · Android 15 · 完整设置（去华为账号 / 去广告）", 21 * d, 91 * d, tp);

            if (maxScroll > 0) {
                float trackTop = contentTop + 4 * d, trackBottom = contentBottom - 4 * d;
                p.setColor(MeaoTheme.sub(SettingsActivity.this));
                p.setAlpha(70);
                float th = (trackBottom - trackTop) * Math.min(1f, (contentBottom - contentTop) / (contentBottom - contentTop + maxScroll));
                float ty = trackTop + (trackBottom - trackTop - th) * (scrollY / maxScroll);
                canvas.drawRoundRect(new RectF(w - 5 * d, ty, w - 2 * d, ty + th), 1.5f * d, 1.5f * d, p);
                p.setAlpha(255);
            }
            NavBar.draw(canvas, w, h, d, SettingsActivity.this);
        }

        private String ellipsizeWidth(Paint paint, String text, float maxW) {
            if (text == null) return "";
            if (paint.measureText(text) <= maxW) return text;
            int n = text.length();
            while (n > 1 && paint.measureText(text.substring(0, n) + "…") > maxW) n--;
            return text.substring(0, n) + "…";
        }

        private void drawSwitch(Canvas c, RectF r, boolean on) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? MeaoTheme.accent(SettingsActivity.this) : MeaoTheme.switchOff(SettingsActivity.this));
            c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
            if (!on && MeaoTheme.isWhite(SettingsActivity.this)) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f * d);
                p.setColor(0xFF8E918F);
                c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
            }
            p.setStyle(Paint.Style.FILL);
            float rad = r.height() / 2f - 3.5f * d;
            float cx = on ? r.right - r.height() / 2f : r.left + r.height() / 2f;
            p.setColor(on ? (MeaoTheme.isWhite(SettingsActivity.this) ? 0xFFFFFFFF : MeaoTheme.accentText(SettingsActivity.this)) : 0xFFFFFFFF);
            c.drawCircle(cx, r.centerY(), rad, p);
        }

        private void drawChevron(Canvas c, float x, float cy) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(MeaoTheme.sub(SettingsActivity.this));
            Path ck = new Path();
            ck.moveTo(x, cy - 6 * d);
            ck.lineTo(x + 6 * d, cy);
            ck.lineTo(x, cy + 6 * d);
            c.drawPath(ck, p);
        }

        private Row rowAt(float x, float y) {
            if (y < contentTop || y > contentBottom) return null;
            float cy = y - contentTop + scrollY;
            for (Row r : rows) {
                if (!r.section && r.r.contains(x, cy)) return r;
            }
            return null;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                downX = x; downY = y; startScroll = scrollY;
                dragging = false;
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dy = y - downY, dx = x - downX;
                if (!dragging && Math.abs(dy) > 10 * d && Math.abs(dy) > Math.abs(dx)) dragging = true;
                if (dragging) {
                    scrollY = Math.max(0, Math.min(maxScroll, startScroll - dy));
                    invalidate();
                }
                return true;
            } else if (act == MotionEvent.ACTION_UP) {
                if (!dragging) {
                    if (NavBar.handleTap(SettingsActivity.this, getWidth(), getHeight(), d, x, y, new NavBar.Callbacks() {
                        @Override public void onBack() { finish(); }
                    })) return true;
                    Row hit = rowAt(downX, downY);
                    if (hit != null) handleRow(hit.key);
                }
                dragging = false;
                return true;
            } else if (act == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                return true;
            }
            return super.onTouchEvent(e);
        }
    }

    void handleRow(String key) {
        if ("motion".equals(key)) toggleMotion();
        else if ("airplane".equals(key)) toggleAirplane();
        else if ("gsm".equals(key)) toggleAllow(RadioControl.KEY_ALLOW_GSM);
        else if ("wifi".equals(key)) toggleAllow(RadioControl.KEY_ALLOW_WIFI);
        else if ("bt".equals(key)) toggleAllow(RadioControl.KEY_ALLOW_BT);
        else if ("adblock".equals(key)) toggleAdBlock();
        else if ("dnd".equals(key)) toggleDnd();
        else if ("wp_auto".equals(key)) toggleWallpaperAuto();
        else if ("wp_pick".equals(key)) openWallpaperPicker();
        else if ("wlan".equals(key)) toggleWifi();
        else if ("bt_toggle".equals(key)) toggleBt();
        else if ("darkmode".equals(key)) toggleSystemToggle("darkmode", !isNightOn());
        else if ("autorotate".equals(key)) toggleSystemToggle("autorotate",
                Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 0);
        else if ("autobright".equals(key)) toggleSystemToggle("autobright",
                Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                        != Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
        else if ("theme".equals(key)) {
            MeaoTheme.toggle(this);
            toast(MeaoTheme.isWhite(this) ? "浅色 Android 15 主题" : "绿色黑客主题");
            refresh();
        }
        else if ("huawei_settings".equals(key)) openSystemSettings();
        else if ("library".equals(key)) openAppLibrary();
        else if ("search".equals(key)) openSearch();
        else if ("dock".equals(key)) {
            try { startActivity(new Intent(this, DockPickerActivity.class)); }
            catch (Throwable t) { toast("无法打开 Dock 设置"); }
        }
        else if ("display".equals(key)) openActions("android.settings.DISPLAY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("wlan_settings".equals(key)) openActions("android.settings.WIFI_SETTINGS", Settings.ACTION_WIFI_SETTINGS);
        else if ("wlan_advanced".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$AdvancedWifiSettingsActivity", "android.settings.WIFI_SETTINGS");
        else if ("bt_settings".equals(key)) openActions("android.settings.BLUETOOTH_SETTINGS", Settings.ACTION_BLUETOOTH_SETTINGS);
        else if ("mobile".equals(key)) openActions("android.settings.DATA_ROAMING_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("hotspot".equals(key)) openActions("android.settings.TETHER_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("nfc".equals(key)) openActions("android.settings.NFC_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("vpn".equals(key)) openActions("android.settings.VPN_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("print".equals(key)) openActions("android.settings.ACTION_PRINT_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("datausage".equals(key)) openActions("android.settings.DATA_USAGE_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("sound".equals(key)) openActions("android.settings.SOUND_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("notif".equals(key)) openActions("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("apps".equals(key)) openActions("android.settings.APPLICATION_SETTINGS", "android.settings.MANAGE_APPLICATIONS_SETTINGS");
        else if ("default_apps".equals(key)) openActions("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "android.settings.APPLICATION_SETTINGS");
        else if ("special".equals(key)) openActions("android.settings.SPECIAL_ACCESS_SETTINGS", "android.settings.MANAGE_APPLICATIONS_SETTINGS");
        else if ("usage_access".equals(key)) openActions("android.settings.USAGE_ACCESS_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("app_memory".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$AppMemoryUsageActivity", "android.settings.APPLICATION_SETTINGS");
        else if ("gallery".equals(key)) openHuaweiGallery();
        else if ("battery".equals(key)) openActions("android.settings.BATTERY_SAVER_SETTINGS", "android.intent.action.POWER_USAGE_SUMMARY", Settings.ACTION_SETTINGS);
        else if ("battery_opt".equals(key)) openActions("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS", "android.settings.BATTERY_SAVER_SETTINGS");
        else if ("power_usage".equals(key)) openActions("android.intent.action.POWER_USAGE_SUMMARY", "android.settings.BATTERY_SAVER_SETTINGS");
        else if ("phone_mgr".equals(key)) openComponent("com.huawei.systemmanager",
                "com.huawei.systemmanager.mainscreen.MainScreenActivity", Settings.ACTION_SETTINGS);
        else if ("storage".equals(key)) openActions("android.settings.INTERNAL_STORAGE_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("cleanup".equals(key)) openComponent("com.huawei.systemmanager",
                "com.huawei.systemmanager.appfeature.spacecleaner.SpaceCleanActivity", "android.settings.INTERNAL_STORAGE_SETTINGS");
        else if ("location".equals(key)) openActions("android.settings.LOCATION_SOURCE_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("security".equals(key)) openActions("android.settings.SECURITY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("biometrics".equals(key)) openActions("android.settings.SECURITY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("lockscreen".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$LockScreenSettingsActivity", "android.settings.SECURITY_SETTINGS");
        else if ("more_security".equals(key)) openActions("android.settings.SECURITY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("privacy".equals(key)) openActions("android.settings.PRIVACY_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("device_admin".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$DeviceAdminSettingsActivity", "android.settings.SECURITY_SETTINGS");
        else if ("credentials".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$TrustedCredentialsSettingsActivity", "android.settings.SECURITY_SETTINGS");
        else if ("payment".equals(key)) openComponent("com.android.settings",
                "com.android.settings.Settings$PaymentSettingsActivity", "android.settings.SECURITY_SETTINGS");
        else if ("antivirus".equals(key)) openComponent("com.huawei.systemmanager",
                "com.huawei.securitycenter.antivirus.ui.AntiVirusActivity", "android.settings.SECURITY_SETTINGS");
        else if ("backup".equals(key)) openActions("android.settings.BACKUP_AND_RESET_SETTINGS", "android.settings.PRIVACY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("locale".equals(key)) openActions("android.settings.LOCALE_SETTINGS");
        else if ("input".equals(key)) openActions("android.settings.INPUT_METHOD_SETTINGS", "android.settings.LOCALE_SETTINGS");
        else if ("datetime".equals(key)) openActions("android.settings.DATE_SETTINGS");
        else if ("accessibility".equals(key)) openActions("android.settings.ACCESSIBILITY_SETTINGS");
        else if ("dev".equals(key)) openActions("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("about".equals(key)) openActions("android.settings.DEVICE_INFO_SETTINGS", Settings.ACTION_SETTINGS);
    }
}
