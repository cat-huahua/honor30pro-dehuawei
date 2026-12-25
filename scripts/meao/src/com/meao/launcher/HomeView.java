package com.meao.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Meao 主屏：仿 iPhone 布局 + 猫猫图标 + 猫猫自动轮播壁纸 + 上下全屏区域利用。 */
public class HomeView extends View {
    private static final int ICON_PX = 192;
    private static final int APPS_PER_PAGE = 20;
    private static final long WALLPAPER_INTERVAL_MS = 18000L;
    private static final long FADE_MS = 650L;

    private final Handler handler = new Handler();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("H:mm", Locale.US);

    private float d;
    private int W, H;
    private float gridTop, gridBottom, cellW, cellH, iconSize, dockTop, dockBottom, dockH, dotsY;
    private RectF dockRect = new RectF();
    private Shader fallbackShader;

    private final ArrayList<AppItem> apps = new ArrayList<>();
    private final ArrayList<AppItem> gridApps = new ArrayList<>();
    private final ArrayList<AppItem> dockApps = new ArrayList<>();
    private final ArrayList<Hit> hits = new ArrayList<>();
    private int page = 0;
    private int pageCount = 1;
    private float downX, downY;
    private boolean swiping = false;

    private final ArrayList<String> wpPaths = new ArrayList<>();
    private Bitmap wpCur, wpPrev;
    private float wpAlpha = 1f;
    private long wpFadeStart = 0;
    private long nextWpAt = 0;
    private boolean wpLoading = false;
    private int wpIndex = 0;
    private int wpTargetW = 0, wpTargetH = 0;

    private int lastMinute = -1;
    private boolean attached = false;

    static class AppItem {
        String label;
        String pkg;
        String cls;
        Intent intent;
        Bitmap icon;
        boolean isGallery;
    }

    static class Hit {
        RectF rect;
        AppItem item;
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!attached) return;
            long now = System.currentTimeMillis();
            boolean fading = wpPrev != null && wpAlpha < 1f;
            boolean invalidate = false;
            if (fading) {
                float t = (now - wpFadeStart) / (float) FADE_MS;
                if (t >= 1f) {
                    wpAlpha = 1f;
                    wpPrev = null;
                    nextWpAt = now + WALLPAPER_INTERVAL_MS;
                } else {
                    wpAlpha = t;
                }
                invalidate = true;
            } else if (now >= nextWpAt && wpPaths.size() > 1 && !wpLoading) {
                wpIndex = (wpIndex + 1) % wpPaths.size();
                loadWallpaperAsync(wpIndex);
                invalidate = true;
            }
            Date nowDate = new Date();
            int minute = nowDate.getHours() * 60 + nowDate.getMinutes();
            if (minute != lastMinute) {
                lastMinute = minute;
                invalidate = true;
            }
            if (invalidate) postInvalidate();
            handler.postDelayed(this, fading ? 33L : 1000L);
        }
    };

    public HomeView(Context context) {
        super(context);
        d = getResources().getDisplayMetrics().density;
        setKeepScreenOn(true);
        paint.setFilterBitmap(true);
        paint.setDither(true);
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        strokePaint.setStyle(Paint.Style.STROKE);
        loadApps();
        loadWallpaperList();
    }

    // ---------------- 应用列表 & 猫猫图标 ----------------

    private boolean isGalleryName(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        return p.contains("photos") || p.contains("gallery") || p.contains("album")
                || l.contains("gallery") || l.contains("photo") || l.contains("图库")
                || l.contains("相册") || l.contains("照片");
    }

    private void loadApps() {
        PackageManager pm = getContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris;
        try {
            ris = pm.queryIntentActivities(main, 0);
        } catch (Throwable t) {
            ris = Collections.emptyList();
        }
        HashMap<String, Boolean> seen = new HashMap<>();
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            if (pkg == null || cls == null) continue;
            if (pkg.equals(getContext().getPackageName())) continue;
            // 不显示华为自带应用/Lawnchair/AVNC：用 Meao Photos + Fossify 等开源应用替代
            if (pkg.startsWith("com.huawei.") || pkg.startsWith("com.honor.")
                    || pkg.equals("app.lawnchair") || pkg.equals("com.gaurav.avnc")) continue;
            String key = pkg + "/" + cls;
            if (seen.containsKey(key)) continue;
            seen.put(key, true);
            AppItem it = new AppItem();
            it.pkg = pkg;
            it.cls = cls;
            try { it.label = ri.loadLabel(pm).toString(); } catch (Throwable t) { it.label = pkg; }
            Intent li = new Intent(Intent.ACTION_MAIN);
            li.addCategory(Intent.CATEGORY_LAUNCHER);
            li.setComponent(new ComponentName(pkg, cls));
            li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            it.intent = li;
            it.isGallery = isGalleryName(pkg, it.label);
            Drawable icon = null;
            try { icon = ri.loadIcon(pm); } catch (Throwable ignored) { }
            it.icon = it.isGallery ? makeCatFaceIcon(ICON_PX) : makeCatHeadIcon(icon);
            apps.add(it);
        }
        Collections.sort(apps, new Comparator<AppItem>() {
            @Override public int compare(AppItem a, AppItem b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label);
            }
        });
        pickDock(pm);
        HashMap<String, Boolean> dockKeys = new HashMap<>();
        for (AppItem a : dockApps) if (a.pkg != null && a.cls != null) dockKeys.put(a.pkg + "/" + a.cls, true);
        for (AppItem a : apps) {
            if (a.pkg != null && a.cls != null && dockKeys.containsKey(a.pkg + "/" + a.cls)) continue;
            gridApps.add(a);
        }
        pageCount = Math.max(1, (gridApps.size() + APPS_PER_PAGE - 1) / APPS_PER_PAGE);
        page = Math.min(page, pageCount - 1);
    }

    private AppItem findByPackage(String pkg, ArrayList<AppItem> used) {
        for (AppItem a : apps) {
            if (used.contains(a)) continue;
            if (pkg.equals(a.pkg)) return a;
        }
        return null;
    }

    private AppItem findApp(String[] pkgKeys, String[] labelKeys, boolean wantGallery, ArrayList<AppItem> used) {
        for (AppItem a : apps) {
            if (used.contains(a)) continue;
            if (wantGallery && a.isGallery) return a;
            String p = a.pkg == null ? "" : a.pkg.toLowerCase(Locale.US);
            String l = a.label == null ? "" : a.label.toLowerCase(Locale.US);
            if (!wantGallery) {
                for (String k : pkgKeys) if (p.contains(k)) return a;
                for (String k : labelKeys) if (l.contains(k.toLowerCase(Locale.US))) return a;
            }
        }
        return null;
    }

    private AppItem syntheticGallery() {
        AppItem it = new AppItem();
        it.label = "Photos";
        it.pkg = "com.meao.launcher";
        it.cls = "com.meao.launcher.GalleryActivity";
        it.isGallery = true;
        it.icon = makeCatFaceIcon(ICON_PX);
        Intent i = new Intent();
        i.setComponent(new ComponentName(getContext().getPackageName(), "com.meao.launcher.GalleryActivity"));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        it.intent = i;
        return it;
    }

    private void pickDock(PackageManager pm) {
        ArrayList<AppItem> used = new ArrayList<>();
        String[] empty = new String[0];
        AppItem phone = findByPackage("org.fossify.phone", used);
        if (phone == null) phone = findApp(new String[]{"dialer", "contacts", "phone", "telecom"}, new String[]{"电话", "拨号", "联系人", "phone", "dialer"}, false, used);
        if (phone != null) { dockApps.add(phone); used.add(phone); }
        AppItem msg = findByPackage("org.fossify.messages", used);
        if (msg == null) msg = findApp(new String[]{"mms", "messaging", "sms"}, new String[]{"信息", "短信", "messages", "messaging"}, false, used);
        if (msg != null) { dockApps.add(msg); used.add(msg); }
        AppItem browser = findByPackage("org.mozilla.fennec_fdroid", used);
        if (browser == null) browser = findApp(new String[]{"fennec", "firefox", "browser", "chrome", "quark"}, new String[]{"浏览器", "browser", "fennec"}, false, used);
        if (browser != null) { dockApps.add(browser); used.add(browser); }
        // 图库按钮固定是 Meao Photos（粉色猫脸，内置自动成片）
        dockApps.add(syntheticGallery());
        for (AppItem a : apps) {
            if (dockApps.size() >= 4) break;
            if (!used.contains(a)) { dockApps.add(a); used.add(a); }
        }
        while (dockApps.size() > 4) dockApps.remove(dockApps.size() - 1);
    }

    private static Path catHeadPath(int size) {
        float s = size / 192f;
        Path p = new Path();
        p.addRoundRect(new RectF(22 * s, 44 * s, 170 * s, 178 * s), 36 * s, 36 * s, Path.Direction.CW);
        p.moveTo(24 * s, 66 * s); p.lineTo(40 * s, 10 * s); p.lineTo(88 * s, 44 * s); p.close();
        p.moveTo(168 * s, 66 * s); p.lineTo(152 * s, 10 * s); p.lineTo(104 * s, 44 * s); p.close();
        return p;
    }

    private Bitmap makeCatHeadIcon(Drawable src) {
        Bitmap bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Path p = catHeadPath(ICON_PX);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFFF6E7D8);
        c.drawPath(p, fill);
        c.save();
        c.clipPath(p);
        if (src != null) {
            try { src.setBounds(0, 0, ICON_PX, ICON_PX); src.draw(c); }
            catch (Throwable t) { fill.setColor(0xFF8FC7F5); c.drawRect(0, 0, ICON_PX, ICON_PX, fill); }
        } else {
            fill.setColor(0xFF8FC7F5);
            c.drawRect(0, 0, ICON_PX, ICON_PX, fill);
        }
        c.restore();
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(5.5f);
        st.setColor(0xD9FFFFFF);
        c.drawPath(p, st);
        // 小胡须，强调猫猫按钮
        Paint wh = new Paint(Paint.ANTI_ALIAS_FLAG);
        wh.setStyle(Paint.Style.STROKE);
        wh.setStrokeWidth(4.5f);
        wh.setColor(0xE6FFFFFF);
        c.drawLine(16, 136, 38, 142, wh);
        c.drawLine(16, 156, 38, 156, wh);
        c.drawLine(176, 136, 154, 142, wh);
        c.drawLine(176, 156, 154, 156, wh);
        return bmp;
    }

    private Bitmap makeCatFaceIcon(int size) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float s = size / 192f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // 背景圆角
        p.setColor(0xFFFFE2C6);
        c.drawRoundRect(new RectF(6 * s, 6 * s, 186 * s, 186 * s), 42 * s, 42 * s, p);
        // 耳朵
        p.setColor(0xFFFFF8EF);
        Path ears = new Path();
        ears.moveTo(44 * s, 78 * s); ears.lineTo(60 * s, 30 * s); ears.lineTo(92 * s, 62 * s); ears.close();
        ears.moveTo(148 * s, 78 * s); ears.lineTo(132 * s, 30 * s); ears.lineTo(100 * s, 62 * s); ears.close();
        c.drawPath(ears, p);
        p.setColor(0xFFFFA8B0);
        Path inner = new Path();
        inner.moveTo(54 * s, 68 * s); inner.lineTo(63 * s, 43 * s); inner.lineTo(80 * s, 60 * s); inner.close();
        inner.moveTo(138 * s, 68 * s); inner.lineTo(129 * s, 43 * s); inner.lineTo(112 * s, 60 * s); inner.close();
        c.drawPath(inner, p);
        // 脸
        p.setColor(0xFFFFF8EF);
        c.drawOval(new RectF(38 * s, 58 * s, 154 * s, 158 * s), p);
        // 眼睛
        Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
        eye.setStyle(Paint.Style.STROKE);
        eye.setStrokeWidth(7 * s);
        eye.setStrokeCap(Paint.Cap.ROUND);
        eye.setColor(0xFF4A3832);
        c.drawArc(new RectF(64 * s, 88 * s, 90 * s, 118 * s), 20, 140, false, eye);
        c.drawArc(new RectF(102 * s, 88 * s, 128 * s, 118 * s), 20, 140, false, eye);
        // 鼻子 + 嘴
        p.setColor(0xFFFFA8B0);
        Path nose = new Path();
        nose.moveTo(89 * s, 120 * s); nose.lineTo(103 * s, 120 * s); nose.lineTo(96 * s, 128 * s); nose.close();
        c.drawPath(nose, p);
        eye.setStrokeWidth(4 * s);
        c.drawArc(new RectF(82 * s, 124 * s, 96 * s, 138 * s), 10, 150, false, eye);
        c.drawArc(new RectF(96 * s, 124 * s, 110 * s, 138 * s), 20, 150, false, eye);
        // 胡须
        c.drawLine(26 * s, 120 * s, 56 * s, 127 * s, eye);
        c.drawLine(26 * s, 136 * s, 56 * s, 133 * s, eye);
        c.drawLine(166 * s, 120 * s, 136 * s, 127 * s, eye);
        c.drawLine(166 * s, 136 * s, 136 * s, 133 * s, eye);
        return bmp;
    }

    // ---------------- 壁纸 ----------------

    private void loadWallpaperList() {
        wpPaths.clear();
        File dir = new File(Environment.getExternalStorageDirectory(), "Meao/wallpapers");
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) {
                String n = f.getName().toLowerCase(Locale.US);
                if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) {
                    wpPaths.add(f.getAbsolutePath());
                }
            }
        }
        Collections.sort(wpPaths);
        if (!wpPaths.isEmpty()) {
            wpIndex = 0;
            loadWallpaperAsync(0);
        }
    }

    private static int computeSampleSize(int bw, int bh, int reqW, int reqH) {
        int sample = 1;
        while ((bw / (sample * 2)) >= reqW && (bh / (sample * 2)) >= reqH) sample *= 2;
        return sample;
    }

    private Bitmap decodeCover(String path, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, Math.max(1, reqW / 2), Math.max(1, reqH / 2));
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap src = BitmapFactory.decodeFile(path, opts);
            if (src == null) return null;
            float scale = Math.max(reqW / (float) src.getWidth(), reqH / (float) src.getHeight());
            int nw = Math.max(1, Math.round(src.getWidth() * scale));
            int nh = Math.max(1, Math.round(src.getHeight() * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(src, nw, nh, true);
            if (scaled != src) src.recycle();
            int x = Math.max(0, (nw - reqW) / 2);
            int y = Math.max(0, (nh - reqH) / 2);
            Bitmap out = Bitmap.createBitmap(scaled, x, y, Math.min(reqW, nw), Math.min(reqH, nh));
            if (out != scaled) scaled.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private void loadWallpaperAsync(final int idx) {
        if (wpLoading || W <= 0 || H <= 0 || wpPaths.isEmpty()) return;
        wpLoading = true;
        final String path = wpPaths.get(idx % wpPaths.size());
        final int tw = W, th = H;
        wpTargetW = tw; wpTargetH = th;
        new Thread(new Runnable() {
            @Override public void run() {
                final Bitmap bmp = decodeCover(path, tw, th);
                post(new Runnable() {
                    @Override public void run() {
                        wpLoading = false;
                        if (bmp == null || tw != W || th != H) {
                            if (bmp != null) bmp.recycle();
                            return;
                        }
                        if (wpCur != null) {
                            if (wpPrev != null && wpCur != wpPrev) wpPrev.recycle();
                            wpPrev = wpCur;
                            wpAlpha = 0f;
                            wpFadeStart = System.currentTimeMillis();
                        } else {
                            wpCur = bmp;
                            wpAlpha = 1f;
                            nextWpAt = System.currentTimeMillis() + WALLPAPER_INTERVAL_MS;
                            invalidate();
                            return;
                        }
                        wpCur = bmp;
                        invalidate();
                    }
                });
            }
        }).start();
    }

    // ---------------- 布局 & 绘制 ----------------

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        W = w; H = h;
        float navH = NavBar.HEIGHT_DP * d;
        gridTop = 56 * d;
        dockH = 86 * d;
        dockBottom = H - navH - 14 * d;
        dockTop = dockBottom - dockH;
        dockRect.set(18 * d, dockTop, W - 18 * d, dockBottom);
        dotsY = dockTop - 17 * d;
        gridBottom = dotsY - 14 * d;
        cellW = W / 4f;
        cellH = Math.max(1f, (gridBottom - gridTop) / 5f);
        iconSize = Math.min(cellW * 0.64f, cellH * 0.60f);
        iconSize = Math.min(iconSize, 64 * d);
        fallbackShader = new LinearGradient(0, 0, W * 0.35f, H, new int[]{0xFF24204A, 0xFF12101F, 0xFF3A1C3F}, null, Shader.TileMode.CLAMP);
        if (wpCur != null) {
            wpCur.recycle(); wpCur = null;
            if (wpPrev != null) { wpPrev.recycle(); wpPrev = null; }
            wpAlpha = 1f;
            loadWallpaperAsync(wpIndex);
        } else if (!wpPaths.isEmpty() && !wpLoading) {
            loadWallpaperAsync(wpIndex);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        handler.removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (W <= 0 || H <= 0) return;
        // 壁纸（铺满整个屏幕，包括顶部和底部）
        if (wpCur != null) {
            paint.setAlpha(255);
            if (wpPrev != null && wpAlpha < 1f) {
                canvas.drawBitmap(wpPrev, 0, 0, paint);
                paint.setAlpha(Math.max(0, Math.min(255, (int) (255 * wpAlpha))));
                canvas.drawBitmap(wpCur, 0, 0, paint);
                paint.setAlpha(255);
            } else {
                canvas.drawBitmap(wpCur, 0, 0, paint);
            }
        } else {
            paint.setShader(fallbackShader);
            canvas.drawRect(0, 0, W, H, paint);
            paint.setShader(null);
        }
        // 顶部/底部暗角渐变，保证白色文字可读
        paint.setShader(new LinearGradient(0, 0, 0, 110 * d,
                new int[]{0x88000000, 0x22000000, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, 110 * d, paint);
        paint.setShader(new LinearGradient(0, H - 240 * d, 0, H,
                new int[]{0x00000000, 0x44000000, 0x99000000}, new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, H - 240 * d, W, H, paint);
        paint.setShader(null);

        drawStatusBar(canvas);
        drawGrid(canvas);
        drawPageDots(canvas);
        drawDock(canvas);
        NavBar.draw(canvas, W, H, d);
    }

    private void drawTextShadowed(Canvas c, String s, float x, float y, Paint p, int align) {
        p.setTextAlign(align == 0 ? Paint.Align.LEFT : (align == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT));
        p.setColor(0x80000000);
        c.drawText(s, x + 1.5f, y + 1.5f, p);
        p.setColor(Color.WHITE);
        c.drawText(s, x, y, p);
    }

    private void drawStatusBar(Canvas canvas) {
        textPaint.setTextSize(15.5f * d);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        String time = timeFmt.format(new Date());
        // 左上角可能被挖孔挡住，时钟放 44dp 处
        drawTextShadowed(canvas, time, 44 * d, 31 * d, textPaint, 0);

        // 右侧图标：信号、WiFi、电池
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xE6FFFFFF);
        float right = W - 30 * d;
        // 电池
        float bw = 25 * d, bh = 12 * d, by = 20 * d;
        RectF br = new RectF(right - bw, by, right, by + bh);
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(1.8f * d);
        st.setColor(0xCCFFFFFF);
        canvas.drawRoundRect(br, 3.5f * d, 3.5f * d, st);
        p.setColor(0xF2FFFFFF);
        canvas.drawRoundRect(new RectF(br.left + 2.5f * d, br.top + 2.5f * d, br.left + 2.5f * d + (bw - 5 * d) * 0.78f, br.bottom - 2.5f * d), 1.6f * d, 1.6f * d, p);
        canvas.drawRect(right + 1.5f * d, by + 3.5f * d, right + 3.6f * d, by + bh - 3.5f * d, p);
        // WiFi
        float wx = right - bw - 18 * d, wy = by + bh * 0.55f;
        Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
        wp.setStyle(Paint.Style.STROKE);
        wp.setStrokeWidth(2.2f * d);
        wp.setStrokeCap(Paint.Cap.ROUND);
        wp.setColor(0xE6FFFFFF);
        canvas.drawArc(new RectF(wx - 13 * d, wy - 10 * d, wx + 13 * d, wy + 16 * d), 225, 90, false, wp);
        canvas.drawArc(new RectF(wx - 8 * d, wy - 5 * d, wx + 8 * d, wy + 11 * d), 225, 90, false, wp);
        canvas.drawCircle(wx, wy + 4 * d, 1.9f * d, p);
        // 信号条
        float sx = wx - 14 * d - 22 * d;
        for (int i = 0; i < 4; i++) {
            float bh2 = (4 + i * 2.6f) * d;
            canvas.drawRoundRect(new RectF(sx + i * 4.6f * d, by + bh - bh2, sx + i * 4.6f * d + 3.0f * d, by + bh), 1f * d, 1f * d, p);
        }
    }

    private void drawGrid(Canvas canvas) {
        hits.clear();
        int start = page * APPS_PER_PAGE;
        int end = Math.min(gridApps.size(), start + APPS_PER_PAGE);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(11.5f * d);
        for (int idx = start; idx < end; idx++) {
            AppItem it = gridApps.get(idx);
            int n = idx - start;
            int col = n % 4;
            int row = n / 4;
            float cx = col * cellW + cellW / 2f;
            float top = gridTop + row * cellH;
            float iconLeft = cx - iconSize / 2f;
            float iconTop = top + (cellH - iconSize) / 2f - 8 * d;
            RectF ir = new RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize);
            if (it.icon != null) {
                canvas.drawBitmap(it.icon, null, ir, paint);
            }
            float ty = ir.bottom + 17 * d;
            drawTextShadowed(canvas, ellipsize(it.label, 8), cx, ty, textPaint, 1);
            Hit h = new Hit();
            h.item = it;
            h.rect = new RectF(cx - cellW * 0.46f, iconTop - 6 * d, cx + cellW * 0.46f, ty + 6 * d);
            hits.add(h);
        }
    }

    private static String ellipsize(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(1, max - 1)) + "…";
    }

    private void drawPageDots(Canvas canvas) {
        if (pageCount <= 1) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float gap = 14 * d;
        float total = (pageCount - 1) * gap;
        float x0 = W / 2f - total / 2f;
        for (int i = 0; i < pageCount; i++) {
            p.setColor(i == page ? 0xEEFFFFFF : 0x66FFFFFF);
            canvas.drawCircle(x0 + i * gap, dotsY, 3.6f * d, p);
        }
    }

    private void drawDock(Canvas canvas) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(0x66101118);
        canvas.drawRoundRect(dockRect, 38 * d, 38 * d, bg);
        Paint bd = new Paint(Paint.ANTI_ALIAS_FLAG);
        bd.setStyle(Paint.Style.STROKE);
        bd.setStrokeWidth(1.2f * d);
        bd.setColor(0x33FFFFFF);
        canvas.drawRoundRect(dockRect, 38 * d, 38 * d, bd);
        int n = dockApps.size();
        if (n == 0) return;
        float innerLeft = dockRect.left + 10 * d;
        float innerW = dockRect.width() - 20 * d;
        float slot = innerW / 4f;
        float size = Math.min(slot * 0.76f, dockRect.height() * 0.68f);
        float cy = dockRect.centerY();
        for (int i = 0; i < 4; i++) {
            if (i >= n) break;
            AppItem it = dockApps.get(i);
            float cx = innerLeft + slot * i + slot / 2f;
            RectF ir = new RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            if (it.icon != null) canvas.drawBitmap(it.icon, null, ir, paint);
            Hit h = new Hit();
            h.item = it;
            h.rect = new RectF(cx - slot / 2f + 4 * d, dockRect.top + 8 * d, cx + slot / 2f - 4 * d, dockRect.bottom - 8 * d);
            hits.add(h);
        }
    }

    private void drawHomeIndicator(Canvas canvas) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xCCFFFFFF);
        float w = 134 * d, h = 5.2f * d;
        float y = H - 12 * d - h / 2f;
        canvas.drawRoundRect(new RectF(W / 2f - w / 2f, y - h / 2f, W / 2f + w / 2f, y + h / 2f), h / 2f, h / 2f, p);
    }

    // ---------------- 触摸 ----------------

    private void launch(AppItem it) {
        if (it == null || it.intent == null) return;
        try {
            getContext().startActivity(it.intent);
        } catch (Throwable ignored) { }
    }

    private void changePage(int delta) {
        int np = page + delta;
        if (np < 0 || np >= pageCount) return;
        page = np;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swiping = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > 22 * d && Math.abs(dx) > Math.abs(dy) * 1.2f) swiping = true;
                return true;
            case MotionEvent.ACTION_UP:
                float ux = e.getX() - downX;
                float uy = e.getY() - downY;
                if (swiping) {
                    if (ux < -W * 0.12f) changePage(1);
                    else if (ux > W * 0.12f) changePage(-1);
                } else if (Math.abs(ux) < 18 * d && Math.abs(uy) < 18 * d) {
                    if (NavBar.handleTap(getContext(), W, H, d, downX, downY, new NavBar.Callbacks() {
                        @Override public void onBack() { /* 主屏返回键：无事发生 */ }
                    })) return true;
                    for (Hit h : hits) {
                        if (h.rect.contains(downX, downY)) {
                            launch(h.item);
                            break;
                        }
                    }
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }
}
