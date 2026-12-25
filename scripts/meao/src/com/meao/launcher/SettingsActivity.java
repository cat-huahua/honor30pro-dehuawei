package com.meao.launcher;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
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

/** Meao 设置（可滚动）：晕车模式 / 飞行模式分项 / 广告拦截 / 免打扰 / 壁纸 / 主题 / 华为图库 / 系统设置。 */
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
        if (view != null) { view.rebuildRows(); view.invalidate(); }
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
        if ("autorotate".equals(key)) cmd = "settings put system accelerometer_rotation " + (nv ? 1 : 0);
        else cmd = "settings put system screen_brightness_mode " + (nv ? 1 : 0);
        toast("正在设置…");
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = RadioControl.execSu(cmd) != null;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!ok) toast("设置失败：需要 root 权限");
                        else toast(nv ? "已开启" : "已关闭");
                        refresh();
                    }
                });
            }
        }).start();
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
            // 蜂窝涉及官方飞行模式 <-> 软件飞行模式切换（保持蜂窝射频），放到后台线程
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
        private boolean moved = false;
        private int downRow = -1;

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
            boolean autorot = false, autobright = false;
            try {
                autorot = Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) != 0;
                autobright = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                        == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
            } catch (Throwable ignored) { }

            addSection("显示与无障碍 Display");
            rows.add(row("motion", "晕车模式 Vehicle Motion Cues",
                    plane ? "已开启 · 左右屏幕边缘动态圆点" : "关闭 · 屏幕边缘动态圆点，缓解乘车晕车", true, plane));
            rows.add(row("theme", "主题 Theme",
                    white ? "白色主题 White（点击切换绿色黑客主题）" : "绿色黑客主题 Green Hacker（点击切换白色主题）", true, white));
            rows.add(row("wp_auto", "自动轮播壁纸", wpAuto ? "已开启 · 每 18 秒切换一张猫猫壁纸" : "已关闭 · 使用固定壁纸", true, wpAuto));
            rows.add(row("wp_pick", "选择固定壁纸",
                    (!wpAuto && wpSel != null && !wpSel.isEmpty()) ? ("当前固定：" + wpSel + " · 点击重新选择") : "点击选择一张固定壁纸（静态）", false, false));
            rows.add(row("display", "显示和亮度", "亮度 / 护眼模式 / 休眠 / 深色模式（系统显示设置）", false, false));
            rows.add(row("autobright", "自动亮度", autobright ? "已开启 · 根据环境光自动调节亮度" : "已关闭 · 使用手动亮度", true, autobright));
            rows.add(row("autorotate", "自动旋转屏幕", autorot ? "已开启 · 旋转手机时自动横竖屏切换" : "已关闭 · 锁定竖屏", true, autorot));

            addSection("网络与飞行 Network & Airplane");
            rows.add(row("airplane", "飞行模式 Airplane Mode",
                    radioBusy ? "正在切换…" : (ap ? (soft ? "已开启（保留蜂窝：软件飞行模式，仅关 Wi-Fi/蓝牙）" : "已开启 · 下方分项决定保留哪些无线连接") : "关闭 · 开启后可按分项允许蜂窝 / Wi-Fi / 蓝牙"), true, ap));
            if (ap) {
                Row g = row("gsm", "允许蜂窝 / GSM", "保留蜂窝射频/通话/数据（开启后改用软件飞行模式：只关 Wi-Fi/蓝牙）", true, RadioControl.allowGsm(SettingsActivity.this));
                g.dim = true; rows.add(g);
                Row wf = row("wifi", "允许 Wi-Fi", "飞行模式下保留 Wi-Fi", true, RadioControl.allowWifi(SettingsActivity.this));
                wf.dim = true; rows.add(wf);
                Row btr = row("bt", "允许蓝牙", "飞行模式下保留蓝牙", true, RadioControl.allowBt(SettingsActivity.this));
                btr.dim = true; rows.add(btr);
            }
            rows.add(row("wlan", "WLAN", wifi ? "已开启 · 点击右侧开关切换" : "已关闭 · 点击右侧开关切换", true, wifi));
            rows.add(row("wlan_settings", "WLAN 设置", "打开 WLAN 列表 / 已保存网络 / 高级设置", false, false));
            rows.add(row("bt_toggle", "蓝牙", bt ? "已开启 · 点击右侧开关切换" : "已关闭 · 点击右侧开关切换", true, bt));
            rows.add(row("bt_settings", "蓝牙设置", "已配对设备 / 设备名称 / 接收文件", false, false));
            rows.add(row("mobile", "移动网络", "移动数据 / 双卡管理 / 接入点 / 漫游", false, false));
            rows.add(row("more_conn", "更多连接", "NFC / 无线投屏 / 打印 / VPN / 超级终端", false, false));
            rows.add(row("nfc", "NFC", "NFC 开关与默认付款应用", false, false));
            rows.add(row("vpn", "VPN", "虚拟专用网络设置", false, false));
            rows.add(row("print", "打印", "系统打印服务", false, false));
            rows.add(row("datausage", "流量管理", "流量使用情况 / 套餐设置", false, false));
            rows.add(row("adblock", "系统广告拦截 AdGuard DNS",
                    adb ? "已开启 · Private DNS 全系统拦截广告与追踪域名" : "关闭 · 开启后全系统（浏览器/App）DNS 层去广告", true, adb));

            addSection("声音与通知 Sound & Notifications");
            Row dr = row("dnd", "免打扰 Do Not Disturb",
                    dnd ? "已开启（Do Not Disturb）" : "已关闭（Do Not Disturb）", true, dnd);
            if (!CarMode.hasDndAccess(SettingsActivity.this)) dr.sub = "未授权 · 点击授权后开关";
            rows.add(dr);
            rows.add(row("sound", "声音和振动", "铃声 / 媒体音量 / 振动 / 静音模式", false, false));
            rows.add(row("notif", "通知管理", "应用通知 / 锁屏通知 / 横幅通知", false, false));
            rows.add(row("notif_use", "通知使用权", "允许哪些应用读取通知", false, false));

            addSection("应用 Apps");
            rows.add(row("library", "应用资源库（全部应用）", "按 Hacker / Tools / Huawei / 社交 / 媒体 / 学习 / 游戏 分组", false, false));
            rows.add(row("search", "搜索应用", "搜索所有应用（含隐藏应用）", false, false));
            rows.add(row("apps", "应用管理", "查看 / 停用 / 卸载 / 强制停止应用", false, false));
            rows.add(row("default_apps", "默认应用", "默认浏览器 / 电话 / 短信 / 桌面等", false, false));
            rows.add(row("special", "特殊访问权限", "悬浮窗 / 使用情况访问 / 修改系统设置等", false, false));
            rows.add(row("usage_access", "使用情况访问权限", "授予 Meao 后最近任务可记录最近应用", false, false));
            rows.add(row("gallery", "华为图库", "照片 / 自动成片（华为原版图库）", false, false));

            addSection("电池与存储 Battery & Storage");
            rows.add(row("battery", "电池 / 省电模式", "电量使用情况 / 省电模式 / 一键省电", false, false));
            rows.add(row("storage", "存储", "内部存储空间 / 文件管理 / 清理", false, false));

            addSection("隐私与安全 Privacy & Security");
            rows.add(row("location", "位置信息", "定位开关 / 权限 / 高精度定位", false, false));
            rows.add(row("security", "安全", "锁屏密码 / 指纹 / 人脸 / 查找设备", false, false));
            rows.add(row("privacy", "隐私", "权限管理 / 隐私保护 / 敏感权限提醒", false, false));
            rows.add(row("backup", "备份和恢复", "备份 / 恢复 / 重置选项", false, false));

            addSection("系统与无障碍 System");
            rows.add(row("sys", "Android 系统设置", "打开原厂华为完整设置首页", false, false));
            rows.add(row("locale", "语言", "系统语言 / 地区", false, false));
            rows.add(row("input", "输入法", "当前输入法 / 键盘管理", false, false));
            rows.add(row("datetime", "日期和时间", "自动时间 / 时区 / 24 小时制", false, false));
            rows.add(row("accessibility", "无障碍", "屏幕朗读 / 字体大小 / 放大手势等", false, false));
            rows.add(row("dev", "开发者选项", "USB 调试 / 动画缩放 / 后台进程限制", false, false));
            rows.add(row("about", "关于手机", "型号 / 版本 / 状态信息", false, false));

            // 布局（内容坐标系，从 0 开始）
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
            contentTop = 104 * d;
            contentBottom = getHeight() - NavBar.HEIGHT_DP * d;
            float avail = contentBottom - contentTop;
            maxScroll = Math.max(0, contentH - avail);
            if (scrollY > maxScroll) scrollY = maxScroll;
            if (scrollY < 0) scrollY = 0;
        }

        private void addSection(String title) {
            Row s = new Row(); s.section = true; s.title = title; s.h = 34 * d;
            rows.add(s);
        }

        private Row row(String key, String title, String sub, boolean toggle, boolean on) {
            Row r = new Row(); r.key = key; r.title = title; r.sub = sub; r.toggle = toggle; r.on = on; r.h = 72 * d;
            return r;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            GestureExclusion.apply(this);
            rebuildRows();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            canvas.drawColor(MeaoTheme.bg(SettingsActivity.this));
            if (rows.isEmpty()) rebuildRows();

            // 固定头部
            canvas.save();
            canvas.clipRect(0, contentTop, w, contentBottom);
            canvas.translate(0, contentTop - scrollY);
            for (Row r : rows) {
                if (r.section) {
                    tp.setColor(MeaoTheme.accent(SettingsActivity.this));
                    tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    tp.setTextSize(12 * d);
                    tp.setTextAlign(Paint.Align.LEFT);
                    canvas.drawText(r.title, 20 * d, r.r.top + 24 * d, tp);
                    continue;
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(MeaoTheme.card(SettingsActivity.this));
                canvas.drawRoundRect(r.r, 18 * d, 18 * d, p);
                tp.setTextAlign(Paint.Align.LEFT);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(15.8f * d);
                tp.setColor(MeaoTheme.text(SettingsActivity.this));
                float maxTextW = r.r.width() - 16 * d - (r.toggle ? 78 * d : 44 * d);
                canvas.drawText(ellipsizeWidth(tp, r.title, maxTextW), r.r.left + 16 * d, r.r.top + 30 * d, tp);
                tp.setColor(MeaoTheme.sub(SettingsActivity.this));
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(11.2f * d);
                canvas.drawText(ellipsizeWidth(tp, r.sub, maxTextW), r.r.left + 16 * d, r.r.top + 52 * d, tp);
                if (r.toggle) {
                    RectF sw = new RectF(r.r.right - 64 * d, r.r.top + 21 * d, r.r.right - 16 * d, r.r.top + 51 * d);
                    drawSwitch(canvas, sw, r.on);
                } else {
                    drawChevron(canvas, r.r.right - 28 * d, r.r.centerY());
                }
            }
            canvas.restore();

            // 头部覆盖（遮挡滚动内容）
            p.setStyle(Paint.Style.FILL);
            p.setColor(MeaoTheme.bg(SettingsActivity.this));
            canvas.drawRect(0, 0, w, contentTop, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(35 * d);
            tp.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Settings", 20 * d, 64 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(11.5f * d);
            canvas.drawText("Meao · 仿华为完整设置 · 晕车 / 飞行 / 去广告 / 壁纸", 21 * d, 88 * d, tp);

            // 滚动条提示
            if (maxScroll > 0) {
                float trackTop = contentTop + 4 * d, trackBottom = contentBottom - 4 * d;
                p.setColor(0x33000000 | (MeaoTheme.sub(SettingsActivity.this) & 0xFFFFFF));
                float th = (trackBottom - trackTop) * Math.min(1f, (contentBottom - contentTop) / (contentBottom - contentTop + maxScroll));
                float ty = trackTop + (trackBottom - trackTop - th) * (scrollY / maxScroll);
                canvas.drawRoundRect(new RectF(w - 5 * d, ty, w - 2 * d, ty + th), 1.5f * d, 1.5f * d, p);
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
            float rad = r.height() / 2f - 2.5f * d;
            float cx = on ? r.right - r.height() / 2f : r.left + r.height() / 2f;
            p.setColor(Color.WHITE);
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
                dragging = false; moved = false;
                downRow = -1;
                Row r = rowAt(x, y);
                if (r != null) downRow = rows.indexOf(r);
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dy = y - downY, dx = x - downX;
                if (!dragging && Math.abs(dy) > 10 * d && Math.abs(dy) > Math.abs(dx)) dragging = true;
                if (dragging) {
                    moved = true;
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
        else if ("autorotate".equals(key)) toggleSystemToggle("autorotate",
                Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 0);
        else if ("autobright".equals(key)) toggleSystemToggle("autobright",
                Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                        != Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
        else if ("theme".equals(key)) {
            MeaoTheme.toggle(this);
            toast(MeaoTheme.isWhite(this) ? "白色主题" : "绿色黑客主题");
            refresh();
        }
        else if ("display".equals(key)) openActions("android.settings.DISPLAY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("wlan_settings".equals(key)) openActions("android.settings.WIFI_SETTINGS", Settings.ACTION_WIFI_SETTINGS);
        else if ("bt_settings".equals(key)) openActions("android.settings.BLUETOOTH_SETTINGS", Settings.ACTION_BLUETOOTH_SETTINGS);
        else if ("mobile".equals(key)) openActions("android.settings.DATA_ROAMING_SETTINGS", "android.settings.NETWORK_OPERATOR_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("more_conn".equals(key)) openActions("android.settings.WIRELESS_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("nfc".equals(key)) openActions("android.settings.NFC_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("vpn".equals(key)) openActions("android.settings.VPN_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("print".equals(key)) openActions("android.settings.ACTION_PRINT_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("datausage".equals(key)) openActions("android.settings.DATA_USAGE_SETTINGS", "android.settings.WIRELESS_SETTINGS");
        else if ("sound".equals(key)) openActions("android.settings.SOUND_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("notif".equals(key)) openActions("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("notif_use".equals(key)) openActions("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", "android.settings.NOTIFICATION_SETTINGS");
        else if ("library".equals(key)) openAppLibrary();
        else if ("search".equals(key)) openSearch();
        else if ("apps".equals(key)) openActions("android.settings.APPLICATION_SETTINGS", "android.settings.MANAGE_APPLICATIONS_SETTINGS");
        else if ("default_apps".equals(key)) openActions("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "android.settings.APPLICATION_SETTINGS");
        else if ("special".equals(key)) openActions("android.settings.SPECIAL_ACCESS_SETTINGS", "android.settings.MANAGE_APPLICATIONS_SETTINGS");
        else if ("usage_access".equals(key)) openActions("android.settings.USAGE_ACCESS_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("gallery".equals(key)) openHuaweiGallery();
        else if ("battery".equals(key)) openActions("android.settings.BATTERY_SAVER_SETTINGS", "android.intent.action.POWER_USAGE_SUMMARY", Settings.ACTION_SETTINGS);
        else if ("storage".equals(key)) openActions("android.settings.INTERNAL_STORAGE_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("location".equals(key)) openActions("android.settings.LOCATION_SOURCE_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("security".equals(key)) openActions("android.settings.SECURITY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("privacy".equals(key)) openActions("android.settings.PRIVACY_SETTINGS", Settings.ACTION_SECURITY_SETTINGS);
        else if ("backup".equals(key)) openActions("android.settings.BACKUP_AND_RESET_SETTINGS", "android.settings.PRIVACY_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("sys".equals(key)) openSystemSettings();
        else if ("locale".equals(key)) openActions("android.settings.LOCALE_SETTINGS");
        else if ("input".equals(key)) openActions("android.settings.INPUT_METHOD_SETTINGS", "android.settings.LOCALE_SETTINGS");
        else if ("datetime".equals(key)) openActions("android.settings.DATE_SETTINGS");
        else if ("accessibility".equals(key)) openActions("android.settings.ACCESSIBILITY_SETTINGS");
        else if ("dev".equals(key)) openActions("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", Settings.ACTION_SETTINGS);
        else if ("about".equals(key)) openActions("android.settings.DEVICE_INFO_SETTINGS", Settings.ACTION_SETTINGS);
    }
}
