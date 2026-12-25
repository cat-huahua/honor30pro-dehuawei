package com.meao.launcher;

import android.app.Activity;
import android.content.Intent;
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
            boolean plane = MotionCuesService.isOn(SettingsActivity.this);
            boolean dnd = CarMode.isDndOn(SettingsActivity.this);
            boolean white = MeaoTheme.isWhite(SettingsActivity.this);
            boolean adb = RadioControl.isAdBlockOn(SettingsActivity.this);
            boolean wpAuto = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getBoolean("wallpaper_auto", true);
            String wpSel = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getString("wallpaper_selected", "");

            addSection("显示与无障碍 Display");
            Row r = row("motion", "晕车模式 Vehicle Motion Cues",
                    plane ? "已开启 · 左右屏幕边缘动态圆点" : "关闭 · 屏幕边缘动态圆点，缓解乘车晕车", true, plane); rows.add(r);
            r = row("theme", "主题 Theme",
                    white ? "白色主题 White（点击切换绿色黑客主题）" : "绿色黑客主题 Green Hacker（点击切换白色主题）", true, white); rows.add(r);

            addSection("网络与飞行 Network & Airplane");
            boolean soft = RadioControl.isSoftAirplane(SettingsActivity.this);
            r = row("airplane", "飞行模式 Airplane Mode",
                    radioBusy ? "正在切换…" : (ap ? (soft ? "已开启（保留蜂窝：软件飞行模式，仅关 Wi-Fi/蓝牙）" : "已开启 · 下方分项决定保留哪些无线连接") : "关闭 · 开启后可按分项允许蜂窝 / Wi-Fi / 蓝牙"), true, ap); rows.add(r);
            if (ap) {
                r = row("gsm", "允许蜂窝 / GSM", "保留蜂窝射频/通话/数据（开启后改用软件飞行模式：只关 Wi-Fi/蓝牙）", true, RadioControl.allowGsm(SettingsActivity.this));
                r.dim = true; rows.add(r);
                r = row("wifi", "允许 Wi-Fi", "飞行模式下保留 Wi-Fi", true, RadioControl.allowWifi(SettingsActivity.this));
                r.dim = true; rows.add(r);
                r = row("bt", "允许蓝牙", "飞行模式下保留蓝牙", true, RadioControl.allowBt(SettingsActivity.this));
                r.dim = true; rows.add(r);
            }
            r = row("adblock", "系统广告拦截 AdGuard DNS",
                    adb ? "已开启 · Private DNS 全系统拦截广告与追踪域名" : "关闭 · 开启后全系统（浏览器/App）DNS 层去广告", true, adb); rows.add(r);

            addSection("通知 Notifications");
            r = row("dnd", "免打扰 Do Not Disturb",
                    dnd ? "已开启（Do Not Disturb）" : "已关闭（Do Not Disturb）", true, dnd);
            if (!CarMode.hasDndAccess(SettingsActivity.this)) r.sub = "未授权 · 点击授权后开关";
            rows.add(r);

            addSection("壁纸 Wallpaper");
            r = row("wp_auto", "自动轮播壁纸", wpAuto ? "已开启 · 每 18 秒切换一张猫猫壁纸" : "已关闭 · 使用固定壁纸", true, wpAuto); rows.add(r);
            r = row("wp_pick", "选择固定壁纸",
                    (!wpAuto && wpSel != null && !wpSel.isEmpty()) ? ("当前固定：" + wpSel + " · 点击重新选择") : "点击选择一张固定壁纸（静态）", false, false); rows.add(r);

            addSection("应用与系统 Apps & System");
            r = row("gallery", "华为图库", "照片 / 自动成片（华为原版图库）", false, false); rows.add(r);
            r = row("sys", "Android 系统设置", "打开原厂系统设置", false, false); rows.add(r);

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
            // 末尾留白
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
            canvas.drawText("Meao · 晕车 / 飞行模式 / 广告拦截 / 壁纸 / 主题", 21 * d, 88 * d, tp);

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
        else if ("theme".equals(key)) {
            MeaoTheme.toggle(this);
            toast(MeaoTheme.isWhite(this) ? "白色主题" : "绿色黑客主题");
            refresh();
        } else if ("gallery".equals(key)) openHuaweiGallery();
        else if ("sys".equals(key)) openSystemSettings();
    }
}
