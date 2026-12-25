package com.meao.launcher;

import android.app.Activity;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Meao 自绘最近任务（替代会露出华为桌面/状态栏的 RecentsActivity）。 */
public class RecentsActivity extends Activity {
    private RecentsView view;
    private volatile boolean alive = true;

    static class RecItem {
        String pkg;
        String label;
        Intent intent;
        Bitmap icon;
        long lastUsed;
    }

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
        view = new RecentsView(this);
        setContentView(view);
    }

    private void applyImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) { applyImmersive(); GestureExclusion.apply(view); }
    }

    @Override protected void onResume() { super.onResume(); alive = true; if (view != null) { view.reload(); } }
    @Override protected void onPause() { alive = false; super.onPause(); }
    @Override protected void onDestroy() { alive = false; super.onDestroy(); }

    static Bitmap makeIcon(Drawable src, int size) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Path p = new Path();
        p.addRoundRect(new RectF(4, 4, size - 4, size - 4), size * 0.22f, size * 0.22f, Path.Direction.CW);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFFF3EDE6);
        c.drawPath(p, fill);
        c.save(); c.clipPath(p);
        if (src != null) {
            try { src.setBounds(0, 0, size, size); src.draw(c); } catch (Throwable ignored) { }
        }
        c.restore();
        return bmp;
    }

    private static boolean skipPkg(String pkg) {
        String p = pkg.toLowerCase(Locale.US);
        if (p.equals("com.meao.launcher") || p.equals("com.android.systemui")
                || p.startsWith("com.huawei.android.launcher") || p.startsWith("com.huawei.systemmanager")
                || p.startsWith("com.huawei.hiaction") || p.startsWith("com.huawei.intelligent")
                || p.startsWith("com.huawei.search") || p.startsWith("com.huawei.ohos.suggestion")
                || p.equals("com.android.settings") || p.equals("org.fossify.home")
                || p.startsWith("com.huawei.hwid") || p.startsWith("com.huawei.hms")
                || p.startsWith("com.google.android.gms") || p.startsWith("com.google.android.gsf"))
            return true;
        return false;
    }

    void loadRecentsAsync(final RecentsView v) {
        new Thread(new Runnable() {
            @Override public void run() {
                final ArrayList<RecItem> out = new ArrayList<>();
                try {
                    UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
                    long now = System.currentTimeMillis();
                    List<UsageStats> stats = usm == null ? null
                            : usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 4L * 24 * 3600 * 1000, now);
                    final HashMap<String, Long> last = new HashMap<>();
                    if (stats != null) {
                        for (UsageStats s : stats) {
                            if (s == null || s.getPackageName() == null) continue;
                            long t = s.getLastTimeUsed();
                            if (t <= 0) continue;
                            Long cur = last.get(s.getPackageName());
                            if (cur == null || t > cur) last.put(s.getPackageName(), t);
                        }
                    }
                    ArrayList<Map.Entry<String, Long>> entries = new ArrayList<>(last.entrySet());
                    Collections.sort(entries, new Comparator<Map.Entry<String, Long>>() {
                        @Override public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                            return Long.compare(b.getValue(), a.getValue());
                        }
                    });
                    PackageManager pm = getPackageManager();
                    for (Map.Entry<String, Long> en : entries) {
                        if (out.size() >= 24) break;
                        String pkg = en.getKey();
                        if (skipPkg(pkg)) continue;
                        Intent li;
                        try { li = pm.getLaunchIntentForPackage(pkg); } catch (Throwable t) { li = null; }
                        if (li == null) continue;
                        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                        RecItem it = new RecItem();
                        it.pkg = pkg; it.lastUsed = en.getValue(); it.intent = li;
                        try {
                            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                            it.label = String.valueOf(pm.getApplicationLabel(ai));
                            Drawable dr = pm.getApplicationIcon(ai);
                            it.icon = makeIcon(dr, 144);
                        } catch (Throwable t) { it.label = pkg; }
                        out.add(it);
                    }
                } catch (Throwable ignored) { }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        v.setItems(out);
                    }
                });
            }
        }).start();
    }

    class RecentsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final ArrayList<RecItem> items = new ArrayList<>();
        private final ArrayList<RectF> rows = new ArrayList<>();
        private final ArrayList<RectF> closeRects = new ArrayList<>();
        private final RectF clearRect = new RectF();
        private final RectF authRect = new RectF();
        private float scrollY = 0, maxScroll = 0;
        private float downX, downY, startScroll, lastY;
        private boolean dragging = false;
        private int downRow = -1;
        private boolean loading = false;
        private boolean loadedOnce = false;

        RecentsView(Context ctx) {
            super(ctx);
            d = getResources().getDisplayMetrics().density;
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        void reload() {
            loading = true; loadedOnce = false;
            invalidate();
            loadRecentsAsync(this);
        }

        void setItems(ArrayList<RecItem> list) {
            items.clear(); items.addAll(list);
            rows.clear(); closeRects.clear();
            for (RecItem it : items) { rows.add(new RectF()); closeRects.add(new RectF()); }
            scrollY = 0;
            loading = false; loadedOnce = true;
            invalidate();
        }

        private String timeAgo(long t) {
            long diff = Math.max(0, System.currentTimeMillis() - t);
            if (diff < 60000L) return "刚刚";
            if (diff < 3600000L) return (diff / 60000L) + " 分钟前";
            if (diff < 86400000L) return (diff / 3600000L) + " 小时前";
            return new SimpleDateFormat("M月d日 H:mm", Locale.CHINA).format(new Date(t));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            GestureExclusion.apply(this);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            canvas.drawColor(MeaoTheme.bg(RecentsActivity.this));
            int fg = MeaoTheme.text(RecentsActivity.this);
            int sub = MeaoTheme.sub(RecentsActivity.this);
            int accent = MeaoTheme.accent(RecentsActivity.this);
            int card = MeaoTheme.card(RecentsActivity.this);

            // 头部
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(34 * d);
            tp.setColor(fg);
            tp.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Recents", 20 * d, 64 * d, tp);
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(11.5f * d);
            tp.setColor(sub);
            canvas.drawText("最近任务 · Meao", 21 * d, 88 * d, tp);

            if (!items.isEmpty()) {
                float cw = 76 * d, ch = 30 * d;
                clearRect.set(w - cw - 16 * d, 38 * d, w - 16 * d, 38 * d + ch);
                p.setStyle(Paint.Style.FILL);
                p.setColor(card);
                canvas.drawRoundRect(clearRect, ch / 2f, ch / 2f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * d);
                p.setColor(accent);
                canvas.drawRoundRect(clearRect, ch / 2f, ch / 2f, p);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(12 * d);
                tp.setColor(fg);
                tp.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm = tp.getFontMetrics();
                canvas.drawText("清除全部", clearRect.centerX(), clearRect.centerY() - (fm.ascent + fm.descent) / 2f, tp);
            }

            float top = 106 * d, bottom = h - NavBar.HEIGHT_DP * d - 8 * d;
            if (loading && !loadedOnce) {
                tp.setColor(sub); tp.setTextAlign(Paint.Align.CENTER); tp.setTextSize(15 * d);
                canvas.drawText("正在加载最近任务…", w / 2f, h / 2f, tp);
                NavBar.draw(canvas, w, h, d, RecentsActivity.this);
                return;
            }
            if (items.isEmpty()) {
                float cy = h * 0.40f;
                tp.setColor(fg);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(20 * d);
                tp.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("暂无最近应用", w / 2f, cy, tp);
                tp.setColor(sub);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(12.5f * d);
                canvas.drawText("从主屏打开应用后，最近任务会显示在这里", w / 2f, cy + 28 * d, tp);
                // 授权入口
                authRect.set(w / 2f - 120 * d, cy + 58 * d, w / 2f + 120 * d, cy + 98 * d);
                p.setStyle(Paint.Style.FILL); p.setColor(card);
                canvas.drawRoundRect(authRect, 20 * d, 20 * d, p);
                tp.setColor(accent);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(13 * d);
                Paint.FontMetrics fm2 = tp.getFontMetrics();
                canvas.drawText("授予「使用情况访问」权限", authRect.centerX(), authRect.centerY() - (fm2.ascent + fm2.descent) / 2f, tp);
                NavBar.draw(canvas, w, h, d, RecentsActivity.this);
                return;
            }

            float rowH = 82 * d, gap = 10 * d, left = 14 * d, right = w - 14 * d;
            float contentH = items.size() * (rowH + gap) + 10 * d;
            maxScroll = Math.max(0, contentH - (bottom - top));
            if (scrollY > maxScroll) scrollY = maxScroll;
            if (scrollY < 0) scrollY = 0;
            canvas.save();
            canvas.clipRect(0, top, w, bottom);
            float y0 = top - scrollY;
            float iconSz = 50 * d;
            for (int i = 0; i < items.size(); i++) {
                RecItem it = items.get(i);
                float ry = y0 + i * (rowH + gap);
                RectF r = rows.get(i);
                r.set(left, ry, right, ry + rowH);
                if (r.bottom < top || r.top > bottom) continue;
                p.setStyle(Paint.Style.FILL);
                p.setColor(card);
                canvas.drawRoundRect(r, 20 * d, 20 * d, p);
                float ix = r.left + 14 * d, iy = r.centerY() - iconSz / 2f;
                if (it.icon != null) canvas.drawBitmap(it.icon, null, new RectF(ix, iy, ix + iconSz, iy + iconSz), p);
                tp.setTextAlign(Paint.Align.LEFT);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(15.5f * d);
                tp.setColor(fg);
                String label = it.label == null ? it.pkg : it.label;
                if (label.length() > 16) label = label.substring(0, 15) + "…";
                canvas.drawText(label, ix + iconSz + 14 * d, r.top + 33 * d, tp);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(11 * d);
                tp.setColor(sub);
                canvas.drawText(timeAgo(it.lastUsed), ix + iconSz + 14 * d, r.top + 55 * d, tp);
                // 右侧 × 移除按钮
                RectF cr = closeRects.get(i);
                cr.set(r.right - 48 * d, r.centerY() - 18 * d, r.right - 12 * d, r.centerY() + 18 * d);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.8f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(sub);
                float cx = cr.centerX(), cyy = cr.centerY(), q = 5 * d;
                canvas.drawLine(cx - q, cyy - q, cx + q, cyy + q, p);
                canvas.drawLine(cx + q, cyy - q, cx - q, cyy + q, p);
            }
            canvas.restore();
            if (maxScroll > 0) {
                float th = (bottom - top) * Math.min(1f, (bottom - top) / (bottom - top + maxScroll));
                float ty = top + (bottom - top - th) * (scrollY / maxScroll);
                p.setStyle(Paint.Style.FILL);
                p.setColor(sub);
                canvas.drawRoundRect(new RectF(w - 5 * d, ty, w - 2 * d, ty + th), 1.5f * d, 1.5f * d, p);
            }
            NavBar.draw(canvas, w, h, d, RecentsActivity.this);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            int act = e.getActionMasked();
            float top = 106 * d, bottom = getHeight() - NavBar.HEIGHT_DP * d - 8 * d;
            if (act == MotionEvent.ACTION_DOWN) {
                downX = x; downY = y; lastY = y; startScroll = scrollY;
                dragging = false; downRow = -1;
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dy = y - downY, dx = x - downX;
                if (!dragging && Math.abs(dy) > 10 * d && Math.abs(dy) > Math.abs(dx) && y > top && y < bottom) dragging = true;
                if (dragging) {
                    scrollY = Math.max(0, Math.min(maxScroll, scrollY - (y - lastY)));
                    invalidate();
                }
                lastY = y;
                return true;
            } else if (act == MotionEvent.ACTION_UP) {
                if (!dragging) {
                    if (NavBar.handleTap(RecentsActivity.this, getWidth(), getHeight(), d, downX, downY, new NavBar.Callbacks() {
                        @Override public void onBack() { finish(); }
                    })) return true;
                    if (items.isEmpty()) {
                        if (authRect.contains(downX, downY)) {
                            try { startActivity(new Intent("android.settings.USAGE_ACCESS_SETTINGS")); } catch (Throwable ignored) { }
                        }
                        return true;
                    }
                    if (clearRect.contains(downX, downY)) {
                        clearAll();
                        return true;
                    }
                    float cyAbs = downY - top + scrollY;
                    for (int i = 0; i < items.size(); i++) {
                        RectF r = rows.get(i);
                        if (r.contains(downX, cyAbs)) {
                            if (closeRects.get(i).contains(downX, cyAbs)) {
                                items.remove(i); rows.remove(i); closeRects.remove(i);
                                invalidate();
                            } else {
                                RecItem it = items.get(i);
                                try { startActivity(it.intent); finish(); } catch (Throwable t) { }
                            }
                            return true;
                        }
                    }
                }
                dragging = false;
                return true;
            } else if (act == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                return true;
            }
            return super.onTouchEvent(e);
        }

        private void clearAll() {
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                for (RecItem it : items) if (am != null) am.killBackgroundProcesses(it.pkg);
            } catch (Throwable ignored) { }
            items.clear(); rows.clear(); closeRects.clear();
            Toast.makeText(RecentsActivity.this, "已清除全部最近任务", Toast.LENGTH_SHORT).show();
            invalidate();
        }
    }
}
