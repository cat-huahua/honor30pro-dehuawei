package com.meao.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Environment;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Meao 主屏：仿 iPhone 布局 + 干净圆角图标 + 猫脸华为图库按钮 + App 资源库/搜索/隐藏应用 + 主题。 */
public class HomeView extends View {
    private static final int ICON_PX = 192;
    private static final int APPS_PER_PAGE = 24;
    private static final long WALLPAPER_INTERVAL_MS = 18000L;
    private static final long FADE_MS = 650L;
    private static final String SECRET_PREFS = "meao_secret";

    private final Handler handler = new Handler();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("H:mm", Locale.US);

    private float d;
    private int W, H;
    private float gridTop, gridBottom, cellW, cellH, iconSize, dockTop, dockBottom, dockH, dotsY;
    private RectF dockRect = new RectF();
    private RectF searchRect = new RectF();
    private Shader fallbackShader;

    private final ArrayList<AppItem> apps = new ArrayList<>();
    private final ArrayList<AppItem> gridApps = new ArrayList<>();
    private final ArrayList<AppItem> dockApps = new ArrayList<>();
    private final ArrayList<LibGroup> libGroups = new ArrayList<>();
    private final ArrayList<Hit> hits = new ArrayList<>();
    private int page = 0;
    private int homePages = 1;
    private int pageCount = 2;
    private int libraryPage = 1;

    private float downX, downY, lastY;
    private boolean swiping = false;
    private boolean draggingLib = false;
    private boolean searchDown = false;
    private boolean longPressFired = false;
    private Hit pressedHit = null;
    private float libScrollY = 0, libMaxScroll = 0;
    private float libTop, libBottom;

    private final ArrayList<String> wpPaths = new ArrayList<>();
    private Bitmap wpCur, wpPrev;
    private float wpAlpha = 1f;
    private long wpFadeStart = 0;
    private long nextWpAt = 0;
    private boolean wpLoading = false;
    private int wpIndex = 0;

    private int lastMinute = -1;
    private boolean attached = false;

    static class AppItem {
        String label;
        String pkg = "";
        String cls = "";
        Intent intent;
        Bitmap icon;
        boolean hidden;
        String group = "";
    }

    static class Hit {
        RectF rect;
        AppItem item;
    }

    static class LibGroup {
        String title;
        ArrayList<AppItem> items = new ArrayList<>();
    }

    private final Runnable longPressRunnable = new Runnable() {
        @Override public void run() {
            if (pressedHit != null && pressedHit.item != null) {
                longPressFired = true;
                toggleHidden(pressedHit.item);
            }
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            long now = System.currentTimeMillis();
            boolean fading = wpPrev != null && wpAlpha < 1f;
            boolean invalidate = false;
            if (fading) {
                float t = (now - wpFadeStart) / (float) FADE_MS;
                if (t >= 1f) {
                    wpAlpha = 1f; wpPrev = null; nextWpAt = now + WALLPAPER_INTERVAL_MS;
                } else wpAlpha = t;
                invalidate = true;
            } else if (now >= nextWpAt && wpPaths.size() > 1 && !wpLoading) {
                wpIndex = (wpIndex + 1) % wpPaths.size();
                loadWallpaperAsync(wpIndex);
                invalidate = true;
            }
            Date nowDate = new Date();
            int minute = nowDate.getHours() * 60 + nowDate.getMinutes();
            if (minute != lastMinute) { lastMinute = minute; invalidate = true; }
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
        loadApps();
        loadWallpaperList();
    }

    // ---------------- 应用列表 / 分组 / 隐藏 ----------------

    private SharedPreferences secretPrefs() {
        return getContext().getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE);
    }

    public static String categoryOf(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        if (l.matches(".*(电话|拨号|联系人|信息|短信|邮件|qq|微信|telegram|whatsapp|signal|mail|messages|contacts|phone|sms).*")
                || p.matches(".*(fossify\\.phone|fossify\\.messages|fossify\\.contacts|mms|messaging|dialer|contacts|tencent\\.mm|wechat|telegram|whatsapp|signal|mail).*"))
            return "通讯 Communication";
        if (l.matches(".*(相机|相册|图库|照片|扫描|camera|photo|gallery|scanner).*") || p.matches(".*(camera|gallery|photos|scanner).*"))
            return "相机与照片 Camera & Photos";
        if (l.matches(".*(音乐|视频|阅读|听书|播放|music|video|read|book|audio|podcast|player|fm).*") || p.matches(".*(music|player|video|youku|iqiyi|bili|kugou|netease\\.music|podcast|audio).*"))
            return "媒体与阅读 Media & Reading";
        if (l.matches(".*(学习|学校|课程|笔记|日历|时钟|文件|计算器|词典|arduino|office|wps|pdf|notes?|calendar|clock|file|manager|dictionary|school|class|quiz|kahoot|foxit|calculator).*")
                || p.matches(".*(arduino|office|wps|pdf|notes?|calendar|clock|file|manager|dictionary|quiz|kahoot|foxit|calculator).*"))
            return "学习与办公 Study & Work";
        if (l.matches(".*(浏览器|设置|网络|连接|工具|搜索|浏览器|browser|settings|vpn|termux|fdroid|nethunter|connect|split|share|deepseek|ai).*")
                || p.matches(".*(browser|fennec|firefox|edge|chrome|quark|vpn|termux|fdroid|nethunter|settings|connect|split|share|deepseek).*"))
            return "网络与工具 Network & Tools";
        return "其他 / 不常用 Others";
    }

    private static boolean isUsefulHomeApp(AppItem a) {
        String p = a.pkg == null ? "" : a.pkg.toLowerCase(Locale.US);
        String l = a.label == null ? "" : a.label.toLowerCase(Locale.US);
        return (p.startsWith("org.fossify.") && !p.equals("org.fossify.gallery"))
                || p.equals("org.fdroid.fdroid")
                || p.equals("com.termux")
                || p.equals("org.mozilla.fennec_fdroid")
                || p.equals("com.offsec.nethunter")
                || p.endsWith(".settingsactivity")
                || p.contains("settingsactivity")
                || p.contains("deepseek") || l.contains("deepseek");
    }

    private boolean isOwnSettings(String pkg, String cls) {
        return pkg.equals(getContext().getPackageName()) && cls != null && cls.endsWith("SettingsActivity");
    }

    private boolean isGalleryName(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        return p.contains("photos") || p.contains("gallery") || p.contains("album")
                || l.contains("gallery") || l.contains("photo") || l.contains("图库")
                || l.contains("相册") || l.contains("照片");
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris;
        try { ris = pm.queryIntentActivities(main, 0); } catch (Throwable t) { ris = Collections.emptyList(); }
        HashMap<String, Boolean> seenPkg = new HashMap<>();
        String own = getContext().getPackageName();
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            if (pkg == null || cls == null) continue;
            if (pkg.equals(own)) {
                if (!cls.endsWith("SettingsActivity")) continue;
            } else {
                if (pkg.startsWith("com.huawei.") || pkg.startsWith("com.honor.")
                        || pkg.equals("com.android.settings")
                        || pkg.equals("org.fossify.home")
                        || pkg.equals("app.lawnchair") || pkg.equals("com.gaurav.avnc")) continue;
            }
            if (seenPkg.containsKey(pkg)) continue;
            seenPkg.put(pkg, true);
            AppItem it = new AppItem();
            it.pkg = pkg; it.cls = cls;
            try { it.label = ri.loadLabel(pm).toString(); } catch (Throwable t) { it.label = pkg; }
            Intent li = new Intent(Intent.ACTION_MAIN);
            li.addCategory(Intent.CATEGORY_LAUNCHER);
            li.setComponent(new ComponentName(pkg, cls));
            li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            it.intent = li;
            Drawable icon = null;
            try { icon = ri.loadIcon(pm); } catch (Throwable ignored) { }
            it.icon = makeAppIcon(icon);
            it.group = categoryOf(pkg, it.label);
            apps.add(it);
        }
        Collections.sort(apps, new Comparator<AppItem>() {
            @Override public int compare(AppItem a, AppItem b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label);
            }
        });
        pickDock();
        applyFilters();
    }

    private void applyFilters() {
        SharedPreferences sp = secretPrefs();
        Set<String> hidden = sp.getStringSet("hidden", new HashSet<String>());
        HashSet<String> dockKeys = new HashSet<>();
        for (AppItem a : dockApps) if (!a.pkg.isEmpty() && !a.cls.isEmpty()) dockKeys.add(a.pkg + "/" + a.cls);
        gridApps.clear();
        for (AppItem a : apps) {
            a.hidden = hidden.contains(a.pkg);
            if (a.hidden) continue;
            if (dockKeys.contains(a.pkg + "/" + a.cls)) continue;
            if (!isUsefulHomeApp(a)) continue;
            gridApps.add(a);
        }
        homePages = Math.max(1, (gridApps.size() + APPS_PER_PAGE - 1) / APPS_PER_PAGE);
        libraryPage = homePages;
        pageCount = homePages + 1;
        if (page > pageCount - 1) page = pageCount - 1;
        buildLibraryGroups(hidden);
    }

    private void buildLibraryGroups(Set<String> hidden) {
        libGroups.clear();
        ArrayList<AppItem> sec = new ArrayList<>();
        for (AppItem a : apps) if (hidden.contains(a.pkg)) sec.add(a);
        if (!sec.isEmpty()) {
            LibGroup g = new LibGroup(); g.title = "隐藏应用 · Secret"; g.items.addAll(sec); libGroups.add(g);
        }
        String[] cats = {"通讯 Communication", "相机与照片 Camera & Photos", "媒体与阅读 Media & Reading",
                "学习与办公 Study & Work", "网络与工具 Network & Tools", "其他 / 不常用 Others"};
        for (String c : cats) {
            LibGroup g = new LibGroup(); g.title = c;
            for (AppItem a : apps) if (!hidden.contains(a.pkg) && c.equals(a.group)) g.items.add(a);
            if (!g.items.isEmpty()) libGroups.add(g);
        }
    }

    private void toggleHidden(AppItem item) {
        if (item == null || item.pkg == null || item.pkg.isEmpty()) return;
        SharedPreferences sp = secretPrefs();
        Set<String> hidden = new HashSet<>(sp.getStringSet("hidden", new HashSet<String>()));
        boolean nowHidden;
        if (hidden.contains(item.pkg)) { hidden.remove(item.pkg); nowHidden = false; }
        else { hidden.add(item.pkg); nowHidden = true; }
        sp.edit().putStringSet("hidden", hidden).apply();
        applyFilters();
        Toast.makeText(getContext(), nowHidden ? ("已隐藏: " + item.label) : ("已恢复: " + item.label), Toast.LENGTH_SHORT).show();
        invalidate();
    }

    // ---------------- Dock ----------------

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
            if (wantGallery && isGalleryName(a.pkg, a.label)) return a;
            String p = a.pkg == null ? "" : a.pkg.toLowerCase(Locale.US);
            String l = a.label == null ? "" : a.label.toLowerCase(Locale.US);
            if (!wantGallery) {
                for (String k : pkgKeys) if (p.contains(k)) return a;
                for (String k : labelKeys) if (l.contains(k.toLowerCase(Locale.US))) return a;
            }
        }
        return null;
    }

    private AppItem huaweiGalleryItem() {
        AppItem it = new AppItem();
        it.label = "Photos";
        it.icon = makeCatFaceIcon(ICON_PX);
        PackageManager pm = getContext().getPackageManager();
        Intent hi = null;
        try {
            hi = pm.getLaunchIntentForPackage("com.huawei.photos");
            if (hi == null) hi = pm.getLaunchIntentForPackage("com.huawei.ohos.photos");
        } catch (Throwable ignored) { }
        if (hi == null) {
            it.pkg = getContext().getPackageName();
            it.cls = "com.meao.launcher.GalleryActivity";
            hi = new Intent();
            hi.setComponent(new ComponentName(it.pkg, it.cls));
        } else {
            ComponentName cn = hi.getComponent();
            if (cn != null) { it.pkg = cn.getPackageName(); it.cls = cn.getClassName(); }
        }
        hi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        it.intent = hi;
        return it;
    }

    private void pickDock() {
        dockApps.clear();
        ArrayList<AppItem> used = new ArrayList<>();
        AppItem phone = findByPackage("org.fossify.phone", used);
        if (phone == null) phone = findApp(new String[]{"dialer", "contacts", "phone", "telecom"}, new String[]{"电话", "拨号", "联系人", "phone", "dialer"}, false, used);
        if (phone != null) { dockApps.add(phone); used.add(phone); }
        AppItem msg = findByPackage("org.fossify.messages", used);
        if (msg == null) msg = findApp(new String[]{"mms", "messaging", "sms"}, new String[]{"信息", "短信", "messages"}, false, used);
        if (msg != null) { dockApps.add(msg); used.add(msg); }
        AppItem browser = findByPackage("org.mozilla.fennec_fdroid", used);
        if (browser == null) browser = findApp(new String[]{"fennec", "firefox", "browser", "chrome", "quark"}, new String[]{"浏览器", "browser", "fennec"}, false, used);
        if (browser != null) { dockApps.add(browser); used.add(browser); }
        dockApps.add(huaweiGalleryItem());
        for (AppItem a : apps) {
            if (dockApps.size() >= 4) break;
            if (!used.contains(a)) { dockApps.add(a); used.add(a); }
        }
        while (dockApps.size() > 4) dockApps.remove(dockApps.size() - 1);
    }

    // ---------------- 图标 ----------------

    private Bitmap makeAppIcon(Drawable src) {
        Bitmap bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Path p = new Path();
        p.addRoundRect(new RectF(8, 8, ICON_PX - 8, ICON_PX - 8), 43, 43, Path.Direction.CW);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFFF3EDE6);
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
        st.setStrokeWidth(2.2f);
        st.setColor(0x33FFFFFF);
        c.drawPath(p, st);
        return bmp;
    }

    private Bitmap makeCatFaceIcon(int size) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float s = size / 192f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFE2C6);
        c.drawRoundRect(new RectF(6 * s, 6 * s, 186 * s, 186 * s), 42 * s, 42 * s, p);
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
        p.setColor(0xFFFFF8EF);
        c.drawOval(new RectF(38 * s, 58 * s, 154 * s, 158 * s), p);
        Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
        eye.setStyle(Paint.Style.STROKE);
        eye.setStrokeWidth(7 * s);
        eye.setStrokeCap(Paint.Cap.ROUND);
        eye.setColor(0xFF4A3832);
        c.drawArc(new RectF(64 * s, 88 * s, 90 * s, 118 * s), 20, 140, false, eye);
        c.drawArc(new RectF(102 * s, 88 * s, 128 * s, 118 * s), 20, 140, false, eye);
        p.setColor(0xFFFFA8B0);
        Path nose = new Path();
        nose.moveTo(89 * s, 120 * s); nose.lineTo(103 * s, 120 * s); nose.lineTo(96 * s, 128 * s); nose.close();
        c.drawPath(nose, p);
        eye.setStrokeWidth(4 * s);
        c.drawArc(new RectF(82 * s, 124 * s, 96 * s, 138 * s), 10, 150, false, eye);
        c.drawArc(new RectF(96 * s, 124 * s, 110 * s, 138 * s), 20, 150, false, eye);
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
                if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) wpPaths.add(f.getAbsolutePath());
            }
        }
        Collections.sort(wpPaths);
        if (!wpPaths.isEmpty()) { wpIndex = 0; loadWallpaperAsync(0); }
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
        } catch (Throwable t) { return null; }
    }

    private void loadWallpaperAsync(final int idx) {
        if (wpLoading || W <= 0 || H <= 0 || wpPaths.isEmpty()) return;
        wpLoading = true;
        final String path = wpPaths.get(idx % wpPaths.size());
        final int tw = W, th = H;
        new Thread(new Runnable() {
            @Override public void run() {
                final Bitmap bmp = decodeCover(path, tw, th);
                post(new Runnable() {
                    @Override public void run() {
                        wpLoading = false;
                        if (bmp == null || tw != W || th != H) { if (bmp != null) bmp.recycle(); return; }
                        if (wpCur != null) {
                            if (wpPrev != null && wpCur != wpPrev) wpPrev.recycle();
                            wpPrev = wpCur; wpAlpha = 0f; wpFadeStart = System.currentTimeMillis();
                        } else {
                            wpCur = bmp; wpAlpha = 1f; nextWpAt = System.currentTimeMillis() + WALLPAPER_INTERVAL_MS;
                            invalidate(); return;
                        }
                        wpCur = bmp; invalidate();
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
        cellH = Math.max(1f, (gridBottom - gridTop) / 6f);
        iconSize = Math.min(cellW * 0.64f, cellH * 0.60f);
        iconSize = Math.min(iconSize, 64 * d);
        libTop = 98 * d;
        libBottom = dotsY - 8 * d;
        searchRect.set(18 * d, 44 * d, W - 18 * d, 86 * d);
        fallbackShader = new LinearGradient(0, 0, W * 0.35f, H, new int[]{0xFF10231A, 0xFF040806, 0xFF0A1F14}, null, Shader.TileMode.CLAMP);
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
    protected void onAttachedToWindow() { super.onAttachedToWindow(); attached = true; handler.removeCallbacks(ticker); handler.post(ticker); }

    @Override
    protected void onDetachedFromWindow() { attached = false; handler.removeCallbacks(ticker); handler.removeCallbacks(longPressRunnable); super.onDetachedFromWindow(); }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (W <= 0 || H <= 0) return;
        if (wpCur != null) {
            paint.setAlpha(255);
            if (wpPrev != null && wpAlpha < 1f) {
                canvas.drawBitmap(wpPrev, 0, 0, paint);
                paint.setAlpha(Math.max(0, Math.min(255, (int) (255 * wpAlpha))));
                canvas.drawBitmap(wpCur, 0, 0, paint);
                paint.setAlpha(255);
            } else canvas.drawBitmap(wpCur, 0, 0, paint);
        } else {
            paint.setShader(fallbackShader);
            canvas.drawRect(0, 0, W, H, paint);
            paint.setShader(null);
        }
        boolean library = (page == libraryPage);
        boolean white = MeaoTheme.isWhite(getContext());
        if (library) {
            paint.setColor(withAlpha(MeaoTheme.bg(getContext()), 242));
            canvas.drawRect(0, 0, W, H, paint);
        } else {
            paint.setShader(new LinearGradient(0, 0, 0, 110 * d,
                    new int[]{0x88000000, 0x22000000, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, W, 110 * d, paint);
            paint.setShader(new LinearGradient(0, H - 240 * d, 0, H,
                    new int[]{0x00000000, 0x44000000, 0x99000000}, new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, H - 240 * d, W, H, paint);
            paint.setShader(null);
        }
        drawStatusBar(canvas, library && white);
        hits.clear();
        if (library) drawAppLibrary(canvas);
        else drawGrid(canvas);
        drawPageDots(canvas);
        drawDock(canvas);
        NavBar.draw(canvas, W, H, d, getContext());
    }

    private void drawTextShadowed(Canvas c, String s, float x, float y, Paint p, int align, boolean dark, boolean shadow) {
        p.setTextAlign(align == 0 ? Paint.Align.LEFT : (align == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT));
        if (shadow) {
            p.setColor(dark ? 0x55FFFFFF : 0x80000000);
            c.drawText(s, x + 1.5f, y + 1.5f, p);
        }
        p.setColor(dark ? 0xFF111315 : (MeaoTheme.isWhite(getContext()) ? 0xFFFFFFFF : 0xFFD8FFE8));
        c.drawText(s, x, y, p);
    }

    private void drawStatusBar(Canvas canvas, boolean onLight) {
        int fg = onLight ? 0xFF111315 : 0xE6FFFFFF;
        boolean shadow = !onLight;
        textPaint.setTextSize(15.5f * d);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        String time = timeFmt.format(new Date());
        drawTextShadowed(canvas, time, 44 * d, 31 * d, textPaint, 0, onLight, shadow);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fg);
        float right = W - 30 * d;
        float bw = 25 * d, bh = 12 * d, by = 20 * d;
        RectF br = new RectF(right - bw, by, right, by + bh);
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE); st.setStrokeWidth(1.8f * d); st.setColor(fg);
        canvas.drawRoundRect(br, 3.5f * d, 3.5f * d, st);
        canvas.drawRoundRect(new RectF(br.left + 2.5f * d, br.top + 2.5f * d, br.left + 2.5f * d + (bw - 5 * d) * 0.78f, br.bottom - 2.5f * d), 1.6f * d, 1.6f * d, p);
        canvas.drawRect(right + 1.5f * d, by + 3.5f * d, right + 3.6f * d, by + bh - 3.5f * d, p);
        float wx = right - bw - 18 * d, wy = by + bh * 0.55f;
        Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
        wp.setStyle(Paint.Style.STROKE); wp.setStrokeWidth(2.2f * d); wp.setStrokeCap(Paint.Cap.ROUND); wp.setColor(fg);
        canvas.drawArc(new RectF(wx - 13 * d, wy - 10 * d, wx + 13 * d, wy + 16 * d), 225, 90, false, wp);
        canvas.drawArc(new RectF(wx - 8 * d, wy - 5 * d, wx + 8 * d, wy + 11 * d), 225, 90, false, wp);
        canvas.drawCircle(wx, wy + 4 * d, 1.9f * d, p);
        float sx = wx - 14 * d - 22 * d;
        for (int i = 0; i < 4; i++) {
            float bh2 = (4 + i * 2.6f) * d;
            canvas.drawRoundRect(new RectF(sx + i * 4.6f * d, by + bh - bh2, sx + i * 4.6f * d + 3.0f * d, by + bh), 1f * d, 1f * d, p);
        }
    }

    private void drawGrid(Canvas canvas) {
        int start = page * APPS_PER_PAGE;
        int end = Math.min(gridApps.size(), start + APPS_PER_PAGE);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(11.5f * d);
        for (int idx = start; idx < end; idx++) {
            AppItem it = gridApps.get(idx);
            int n = idx - start;
            int col = n % 4, row = n / 4;
            float cx = col * cellW + cellW / 2f;
            float top = gridTop + row * cellH;
            float iconLeft = cx - iconSize / 2f;
            float iconTop = top + (cellH - iconSize) / 2f - 8 * d;
            RectF ir = new RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize);
            if (it.icon != null) canvas.drawBitmap(it.icon, null, ir, paint);
            float ty = ir.bottom + 17 * d;
            drawTextShadowed(canvas, ellipsize(it.label, 8), cx, ty, textPaint, 1, false, true);
            Hit h = new Hit(); h.item = it;
            h.rect = new RectF(cx - cellW * 0.46f, iconTop - 6 * d, cx + cellW * 0.46f, ty + 6 * d);
            hits.add(h);
        }
    }

    private void drawAppLibrary(Canvas canvas) {
        boolean white = MeaoTheme.isWhite(getContext());
        int fg = white ? 0xFF111315 : 0xFFD8FFE8;
        int sub = white ? 0xFF6B7280 : 0xFF6FA083;
        int accent = white ? 0xFF00A86B : 0xFF00FF88;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // 搜索框
        p.setStyle(Paint.Style.FILL);
        p.setColor(MeaoTheme.inputBg(getContext()));
        canvas.drawRoundRect(searchRect, searchRect.height() / 2f, searchRect.height() / 2f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * d);
        p.setColor(white ? 0x22000000 : 0x3300FF88);
        canvas.drawRoundRect(searchRect, searchRect.height() / 2f, searchRect.height() / 2f, p);
        // 放大镜
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(sub);
        float mx = searchRect.left + 26 * d, my = searchRect.centerY() - 1 * d;
        canvas.drawCircle(mx, my, 7 * d, p);
        canvas.drawLine(mx + 5 * d, my + 5 * d, mx + 11 * d, my + 11 * d, p);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(14.5f * d);
        textPaint.setColor(sub);
        textPaint.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText("搜索应用 / Search apps", searchRect.left + 48 * d,
                searchRect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint);

        // 分组滚动内容
        float cx0 = W / 4f;
        float iconSz = Math.min(cx0 * 0.60f, 44 * d);
        float cellH = 72 * d;
        float headerH = 30 * d;
        float contentTop = libTop - libScrollY;
        float contentH = 0;
        for (LibGroup g : libGroups) {
            int rows = (g.items.size() + 3) / 4;
            contentH += headerH + rows * cellH + 10 * d;
        }
        libScrollY = Math.max(0, Math.min(libScrollY, Math.max(0, contentH - (libBottom - libTop))));
        libMaxScroll = Math.max(0, contentH - (libBottom - libTop));
        contentTop = libTop - libScrollY;
        canvas.save();
        canvas.clipRect(0, libTop, W, libBottom);
        float y = contentTop;
        for (LibGroup g : libGroups) {
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setTextSize(15.5f * d);
            textPaint.setColor(g.title.startsWith("隐藏") ? accent : fg);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(g.title, 18 * d, y + 20 * d, textPaint);
            y += headerH;
            int rows = (g.items.size() + 3) / 4;
            for (int i = 0; i < g.items.size(); i++) {
                AppItem it = g.items.get(i);
                int col = i % 4, row = i / 4;
                float cx = col * cx0 + cx0 / 2f;
                float top = y + row * cellH;
                float il = cx - iconSz / 2f;
                float itop = top + 3 * d;
                RectF ir = new RectF(il, itop, il + iconSz, itop + iconSz);
                if (it.icon != null) canvas.drawBitmap(it.icon, null, ir, paint);
                textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                textPaint.setTextSize(9.5f * d);
                textPaint.setColor(fg);
                textPaint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(ellipsize(it.label, 7), cx, ir.bottom + 12 * d, textPaint);
                Hit h = new Hit(); h.item = it;
                h.rect = new RectF(cx - cx0 * 0.46f, itop - 2 * d, cx + cx0 * 0.46f, ir.bottom + 15 * d);
                hits.add(h);
            }
            y += rows * cellH + 10 * d;
        }
        canvas.restore();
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
        boolean white = MeaoTheme.isWhite(getContext());
        for (int i = 0; i < pageCount; i++) {
            if (page == libraryPage) p.setColor(i == page ? MeaoTheme.accent(getContext()) : (white ? 0x66000000 : 0x6600FF88));
            else p.setColor(i == page ? 0xEEFFFFFF : 0x66FFFFFF);
            canvas.drawCircle(x0 + i * gap, dotsY, 3.6f * d, p);
        }
    }

    private void drawDock(Canvas canvas) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(MeaoTheme.dockBg(getContext()));
        canvas.drawRoundRect(dockRect, 38 * d, 38 * d, bg);
        Paint bd = new Paint(Paint.ANTI_ALIAS_FLAG);
        bd.setStyle(Paint.Style.STROKE); bd.setStrokeWidth(1.2f * d);
        bd.setColor(MeaoTheme.dockStroke(getContext()));
        canvas.drawRoundRect(dockRect, 38 * d, 38 * d, bd);
        int n = dockApps.size();
        if (n == 0) return;
        float innerLeft = dockRect.left + 10 * d;
        float innerW = dockRect.width() - 20 * d;
        float slot = innerW / 4f;
        float size = Math.min(slot * 0.76f, dockRect.height() * 0.68f);
        float cy = dockRect.centerY();
        for (int i = 0; i < 4 && i < n; i++) {
            AppItem it = dockApps.get(i);
            float cx = innerLeft + slot * i + slot / 2f;
            RectF ir = new RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            if (it.icon != null) canvas.drawBitmap(it.icon, null, ir, paint);
            Hit h = new Hit(); h.item = it;
            h.rect = new RectF(cx - slot / 2f + 4 * d, dockRect.top + 8 * d, cx + slot / 2f - 4 * d, dockRect.bottom - 8 * d);
            hits.add(h);
        }
    }

    // ---------------- 触摸 ----------------

    private void launch(AppItem it) {
        if (it == null || it.intent == null) return;
        try { getContext().startActivity(it.intent); } catch (Throwable ignored) { }
    }

    private void openSearch() {
        try {
            Intent i = new Intent(getContext(), SearchActivity.class);
            getContext().startActivity(i);
        } catch (Throwable ignored) { }
    }

    private void changePage(int delta) {
        int np = page + delta;
        if (np < 0 || np >= pageCount) return;
        page = np;
        invalidate();
    }

    private Hit findHit(float x, float y) {
        for (Hit h : hits) if (h.rect.contains(x, y)) return h;
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x; downY = y; lastY = y;
                swiping = false; draggingLib = false; longPressFired = false;
                boolean library = (page == libraryPage);
                searchDown = library && searchRect.contains(x, y);
                pressedHit = (searchDown || y >= H - NavBar.HEIGHT_DP * d) ? null : findHit(x, y);
                handler.removeCallbacks(longPressRunnable);
                if (pressedHit != null && pressedHit.item != null) handler.postDelayed(longPressRunnable, 550L);
                return true;
            case MotionEvent.ACTION_MOVE:
                float mdx = x - downX, mdy = y - downY;
                if (Math.abs(mdx) > 14 * d || Math.abs(mdy) > 14 * d) {
                    handler.removeCallbacks(longPressRunnable);
                }
                if (page == libraryPage && Math.abs(mdy) > 12 * d && Math.abs(mdy) > Math.abs(mdx) * 1.1f) {
                    if (x > 0 && x < W && y > libTop && y < libBottom) {
                        draggingLib = true;
                        libScrollY -= (y - lastY);
                        libScrollY = Math.max(0, Math.min(libScrollY, libMaxScroll));
                        invalidate();
                    }
                } else if (Math.abs(mdx) > 22 * d && Math.abs(mdx) > Math.abs(mdy) * 1.2f) {
                    swiping = true;
                }
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPressRunnable);
                if (longPressFired) return true;
                float ux = x - downX, uy = y - downY;
                if (swiping) {
                    if (ux < -W * 0.12f) changePage(1);
                    else if (ux > W * 0.12f) changePage(-1);
                } else if (Math.abs(ux) < 18 * d && Math.abs(uy) < 18 * d) {
                    if (page == libraryPage && searchDown && searchRect.contains(downX, downY)) { openSearch(); return true; }
                    if (NavBar.handleTap(getContext(), W, H, d, downX, downY, new NavBar.Callbacks() {
                        @Override public void onBack() { /* 主屏返回：无事发生 */ }
                    })) return true;
                    for (Hit h : hits) {
                        if (h.rect.contains(downX, downY)) { launch(h.item); break; }
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPressRunnable);
                return true;
        }
        return super.onTouchEvent(e);
    }
}
