package com.meao.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Dock 应用选择：默认按使用频率自动选 4 个；点槽位 + 点应用可手动替换，或切回自动。 */
public class DockPickerActivity extends Activity {
    private PickerView view;
    private volatile boolean alive = true;

    static class DApp {
        String label, pkg, cls;
        Intent intent;
        Bitmap icon;
        int launches;
        long fgMs;
    }

    static class Slot {
        String pkg = "", cls = "", label = "";
        Bitmap icon;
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
        view = new PickerView(this);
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

    @Override protected void onResume() { super.onResume(); alive = true; if (view != null && view.apps.isEmpty()) view.loadAsync(); }
    @Override protected void onPause() { alive = false; super.onPause(); }
    @Override protected void onDestroy() { alive = false; super.onDestroy(); }

    private static boolean isUsefulHuawei(String pkg) { return HomeView.isUsefulHuaweiApp(pkg); }

    void loadAppsAsync(final PickerView v) {
        new Thread(new Runnable() {
            @Override public void run() {
                final ArrayList<DApp> loaded = new ArrayList<>();
                final HashMap<String, DApp> byPkg = new HashMap<>();
                try {
                    PackageManager pm = getPackageManager();
                    Intent main = new Intent(Intent.ACTION_MAIN, null);
                    main.addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> ris;
                    try { ris = pm.queryIntentActivities(main, 0); } catch (Throwable t) { ris = Collections.emptyList(); }
                    HashMap<String, Boolean> seen = new HashMap<>();
                    String own = getPackageName();
                    HashMap<String, UsageRank.Rank> ranks = new HashMap<>();
                    for (UsageRank.Rank rk : UsageRank.rank(DockPickerActivity.this, 7)) ranks.put(rk.pkg, rk);
                    for (ResolveInfo ri : ris) {
                        if (ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        String cls = ri.activityInfo.name;
                        if (pkg == null || cls == null) continue;
                        if (pkg.equals(own)) {
                            if (!cls.endsWith("SettingsActivity")) continue;
                        } else {
                            if (pkg.startsWith("com.huawei.") || pkg.startsWith("com.honor.") || pkg.startsWith("com.hihonor.")) {
                                if (!isUsefulHuawei(pkg)) continue;
                            } else if (pkg.equals("com.android.settings") || pkg.equals("com.android.stk")
                                    || pkg.equals("org.fossify.home") || pkg.equals("peterfajdiga.fastdraw")
                                    || pkg.equals("app.lawnchair") || pkg.equals("app.olauncher")
                                    || pkg.equals("com.gaurav.avnc")) continue;
                        }
                        if (seen.containsKey(pkg)) continue;
                        seen.put(pkg, true);
                        DApp a = new DApp();
                        a.pkg = pkg; a.cls = cls;
                        try { a.label = String.valueOf(ri.loadLabel(pm)); } catch (Throwable t) { a.label = pkg; }
                        Intent li = new Intent(Intent.ACTION_MAIN);
                        li.addCategory(Intent.CATEGORY_LAUNCHER);
                        li.setComponent(new ComponentName(pkg, cls));
                        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                        a.intent = li;
                        try { a.icon = RecentsActivity.makeIcon(ri.loadIcon(pm), 144); } catch (Throwable ignored) { }
                        UsageRank.Rank rk = ranks.get(pkg);
                        if (rk != null) { a.launches = rk.launches; a.fgMs = rk.fgMs; }
                        loaded.add(a);
                        byPkg.put(pkg, a);
                    }
                } catch (Throwable ignored) { }
                Collections.sort(loaded, new Comparator<DApp>() {
                    @Override public int compare(DApp a, DApp b) {
                        if (a.launches != b.launches) return Integer.compare(b.launches, a.launches);
                        if (a.fgMs != b.fgMs) return Long.compare(b.fgMs, a.fgMs);
                        return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label);
                    }
                });
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        v.setApps(loaded, byPkg);
                    }
                });
            }
        }).start();
    }

    class PickerView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final ArrayList<DApp> apps = new ArrayList<>();
        private final HashMap<String, DApp> byPkg = new HashMap<>();
        private final ArrayList<Slot> slots = new ArrayList<>();
        private final ArrayList<RectF> slotRects = new ArrayList<>();
        private final RectF autoRect = new RectF();
        private RectF gridClip = new RectF();
        private boolean custom = false;
        private int selectedSlot = 0;
        private float scrollY = 0, maxScroll = 0, downX, downY, lastY;
        private boolean dragging = false;
        private boolean loading = true;
        private static final float HEADER_H = 270f; // dp: 标题+自动开关+4槽位

        PickerView(Context ctx) {
            super(ctx);
            d = getResources().getDisplayMetrics().density;
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            SharedPreferences sp = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE);
            custom = sp.contains("dock_0") || sp.contains("dock_1") || sp.contains("dock_2") || sp.contains("dock_3");
            for (int i = 0; i < 4; i++) slots.add(new Slot());
        }

        void loadAsync() {
            loading = true;
            invalidate();
            loadAppsAsync(this);
        }

        void setApps(ArrayList<DApp> list, HashMap<String, DApp> map) {
            apps.clear(); apps.addAll(list);
            byPkg.clear(); byPkg.putAll(map);
            SharedPreferences sp = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE);
            custom = sp.contains("dock_0") || sp.contains("dock_1") || sp.contains("dock_2") || sp.contains("dock_3");
            if (custom) {
                for (int i = 0; i < 4; i++) {
                    Slot s = slots.get(i);
                    String val = sp.getString("dock_" + i, "");
                    fillSlotFromValue(s, val);
                }
            }
            if (!custom) fillAutoSlots();
            // 补齐空槽位（默认或列表前几项）
            fillEmptySlots();
            loading = false;
            invalidate();
        }

        private void fillSlotFromValue(Slot s, String val) {
            s.pkg = ""; s.cls = ""; s.label = ""; s.icon = null;
            if (val == null || val.isEmpty()) return;
            String[] parts = val.split("\\|");
            String pkg = parts[0];
            String cls = parts.length > 1 ? parts[1] : "";
            DApp a = byPkg.get(pkg);
            if (a != null) {
                s.pkg = a.pkg; s.cls = a.cls; s.label = a.label; s.icon = a.icon;
            } else {
                // 包已卸载：显示占位，后面补默认
                s.pkg = ""; s.cls = "";
            }
        }

        private void fillAutoSlots() {
            for (int i = 0; i < 4; i++) { Slot s = slots.get(i); s.pkg = ""; s.cls = ""; s.label = ""; s.icon = null; }
            int n = 0;
            for (DApp a : apps) {
                if (n >= 4) break;
                if (a.pkg.equals(getPackageName())) continue; // 不在自动 Dock 里放 Meao Settings
                if (a.launches <= 0 && a.fgMs <= 0) continue;
                if (hasPkg(a.pkg)) continue;
                setSlot(slots.get(n++), a);
            }
            String[] defs = {"org.fossify.phone", "org.fossify.messages", "org.mozilla.fennec_fdroid", "com.huawei.photos"};
            for (String pkg : defs) {
                if (n >= 4) break;
                DApp a = byPkg.get(pkg);
                if (a != null && !hasPkg(pkg)) setSlot(slots.get(n++), a);
            }
        }

        private void fillEmptySlots() {
            String[] defs = {"org.fossify.phone", "org.fossify.messages", "org.mozilla.fennec_fdroid", "com.huawei.photos"};
            for (int i = 0; i < 4; i++) {
                Slot s = slots.get(i);
                if (!s.pkg.isEmpty() && s.icon != null) continue;
                for (String pkg : defs) {
                    DApp a = byPkg.get(pkg);
                    if (a != null && !hasPkg(pkg)) { setSlot(s, a); break; }
                }
            }
            for (DApp a : apps) {
                boolean empty = false;
                for (Slot s : slots) if (s.pkg.isEmpty()) { empty = true; break; }
                if (!empty) break;
                if (hasPkg(a.pkg)) continue;
                for (Slot s : slots) if (s.pkg.isEmpty()) { setSlot(s, a); break; }
            }
            for (Slot s : slots) {
                if (s.pkg.isEmpty() && !apps.isEmpty()) setSlot(s, apps.get(0));
            }
        }

        private boolean hasPkg(String pkg) {
            for (Slot s : slots) if (pkg.equals(s.pkg)) return true;
            return false;
        }

        private void setSlot(Slot s, DApp a) {
            s.pkg = a.pkg; s.cls = a.cls; s.label = a.label; s.icon = a.icon;
        }

        private void saveCustom() {
            SharedPreferences.Editor ed = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit();
            for (int i = 0; i < 4; i++) {
                Slot s = slots.get(i);
                ed.putString("dock_" + i, s.pkg + "|" + s.cls);
            }
            ed.apply();
            custom = true;
        }

        private void switchToAuto() {
            getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit()
                    .remove("dock_0").remove("dock_1").remove("dock_2").remove("dock_3").apply();
            custom = false;
            fillAutoSlots();
            fillEmptySlots();
            selectedSlot = 0;
            Toast.makeText(DockPickerActivity.this, "已切换：按使用频率自动选择 Dock", Toast.LENGTH_SHORT).show();
            invalidate();
        }

        private void switchToCustom() {
            saveCustom();
            Toast.makeText(DockPickerActivity.this, "已切换手动：点槽位再点应用替换", Toast.LENGTH_SHORT).show();
            invalidate();
        }

        private String ellipsize(Paint paint, String text, float maxW) {
            if (text == null) return "";
            if (paint.measureText(text) <= maxW) return text;
            int n = text.length();
            while (n > 1 && paint.measureText(text.substring(0, n) + "…") > maxW) n--;
            return text.substring(0, n) + "…";
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            GestureExclusion.apply(this);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            canvas.drawColor(MeaoTheme.bg(DockPickerActivity.this));
            int fg = MeaoTheme.text(DockPickerActivity.this);
            int sub = MeaoTheme.sub(DockPickerActivity.this);
            int accent = MeaoTheme.accent(DockPickerActivity.this);
            int card = MeaoTheme.card(DockPickerActivity.this);

            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(32 * d);
            tp.setColor(fg);
            tp.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Dock 应用", 20 * d, 62 * d, tp);
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(11.8f * d);
            tp.setColor(sub);
            canvas.drawText("默认按使用频率自动选 4 个；点上方槽位再点应用替换", 21 * d, 86 * d, tp);

            // 自动按使用频率开关卡片
            autoRect.set(14 * d, 102 * d, w - 14 * d, 154 * d);
            p.setStyle(Paint.Style.FILL);
            p.setColor(card);
            canvas.drawRoundRect(autoRect, 22 * d, 22 * d, p);
            tp.setColor(fg);
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tp.setTextSize(15 * d);
            canvas.drawText("按使用频率自动选择", autoRect.left + 18 * d, autoRect.top + 32 * d, tp);
            tp.setColor(sub);
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(10.8f * d);
            canvas.drawText(!custom ? "已开启 · 常用应用自动排进 Dock" : "已关闭 · 手动自定义 4 个应用", autoRect.left + 18 * d, autoRect.top + 47 * d, tp);
            RectF sw = new RectF(autoRect.right - 62 * d, autoRect.top + 11 * d, autoRect.right - 14 * d, autoRect.top + 41 * d);
            drawSwitch(canvas, sw, !custom);

            // 4 个槽位
            float gap = 8 * d, left = 14 * d;
            float slotW = (w - left * 2 - gap * 3) / 4f;
            float slotTop = 166 * d, slotH = 92 * d;
            slotRects.clear();
            for (int i = 0; i < 4; i++) {
                RectF r = new RectF(left + i * (slotW + gap), slotTop, left + i * (slotW + gap) + slotW, slotTop + slotH);
                slotRects.add(r);
                p.setStyle(Paint.Style.FILL);
                p.setColor(card);
                canvas.drawRoundRect(r, 20 * d, 20 * d, p);
                if (i == selectedSlot && custom) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.4f * d);
                    p.setColor(accent);
                    canvas.drawRoundRect(r, 20 * d, 20 * d, p);
                }
                Slot s = slots.get(i);
                float isz = 44 * d;
                float ix = r.centerX() - isz / 2f, iy = r.top + 10 * d;
                if (s.icon != null) canvas.drawBitmap(s.icon, null, new RectF(ix, iy, ix + isz, iy + isz), p);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(10 * d);
                tp.setColor(fg);
                tp.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(ellipsize(tp, s.label, slotW - 8 * d), r.centerX(), r.bottom - 12 * d, tp);
                // 角标 1-4
                p.setStyle(Paint.Style.FILL);
                p.setColor(i == selectedSlot && custom ? accent : sub);
                canvas.drawCircle(r.left + 15 * d, r.top + 15 * d, 8 * d, p);
                tp.setColor(Color.WHITE);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                tp.setTextSize(9.5f * d);
                canvas.drawText(String.valueOf(i + 1), r.left + 15 * d, r.top + 18.5f * d, tp);
            }

            // 应用网格（按使用频率排序）
            float gridTop = 268 * d, gridBottom = h - NavBar.HEIGHT_DP * d - 6 * d;
            gridClip.set(0, gridTop, w, gridBottom);
            if (loading) {
                tp.setColor(sub); tp.setTextAlign(Paint.Align.CENTER); tp.setTextSize(15 * d);
                canvas.drawText("正在加载应用与使用频率…", w / 2f, h / 2f, tp);
                NavBar.draw(canvas, w, h, d, DockPickerActivity.this);
                return;
            }
            float cx0 = w / 4f;
            float cellH = 86 * d;
            float iconSz = Math.min(cx0 * 0.58f, 48 * d);
            int rows = (apps.size() + 3) / 4;
            float contentH = rows * cellH + 10 * d;
            maxScroll = Math.max(0, contentH - (gridBottom - gridTop));
            if (scrollY > maxScroll) scrollY = maxScroll;
            if (scrollY < 0) scrollY = 0;
            canvas.save();
            canvas.clipRect(gridClip);
            float y0 = gridTop - scrollY;
            for (int i = 0; i < apps.size(); i++) {
                DApp a = apps.get(i);
                int col = i % 4, row = i / 4;
                float cx = col * cx0 + cx0 / 2f;
                float top = y0 + row * cellH;
                if (top + cellH < gridTop || top > gridBottom) continue;
                float il = cx - iconSz / 2f, itp = top + 2 * d;
                RectF ir = new RectF(il, itp, il + iconSz, itp + iconSz);
                if (a.icon != null) canvas.drawBitmap(a.icon, null, ir, p);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tp.setTextSize(10 * d);
                tp.setColor(fg);
                tp.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(ellipsize(tp, a.label, cx0 - 8 * d), cx, ir.bottom + 14 * d, tp);
                if (a.launches > 0) {
                    tp.setTextSize(8.5f * d);
                    tp.setColor(accent);
                    canvas.drawText("使用 " + a.launches + " 次", cx, ir.bottom + 26 * d, tp);
                }
            }
            canvas.restore();
            if (maxScroll > 0) {
                float th = (gridBottom - gridTop) * Math.min(1f, (gridBottom - gridTop) / (gridBottom - gridTop + maxScroll));
                float ty = gridTop + (gridBottom - gridTop - th) * (scrollY / maxScroll);
                p.setStyle(Paint.Style.FILL); p.setColor(sub); p.setAlpha(90);
                canvas.drawRoundRect(new RectF(w - 5 * d, ty, w - 2 * d, ty + th), 1.5f * d, 1.5f * d, p);
                p.setAlpha(255);
            }
            NavBar.draw(canvas, w, h, d, DockPickerActivity.this);
        }

        private void drawSwitch(Canvas c, RectF r, boolean on) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? MeaoTheme.accent(DockPickerActivity.this) : MeaoTheme.switchOff(DockPickerActivity.this));
            c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
            if (!on && MeaoTheme.isWhite(DockPickerActivity.this)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.3f * d); p.setColor(0xFF8E918F);
                c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
                p.setStyle(Paint.Style.FILL);
            }
            float rad = r.height() / 2f - 3.5f * d;
            float cx = on ? r.right - r.height() / 2f : r.left + r.height() / 2f;
            p.setColor(Color.WHITE);
            c.drawCircle(cx, r.centerY(), rad, p);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            int act = e.getActionMasked();
            float gridBottom = getHeight() - NavBar.HEIGHT_DP * d - 6 * d;
            if (act == MotionEvent.ACTION_DOWN) {
                downX = x; downY = y; lastY = y;
                dragging = false;
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dy = y - downY, dx = x - downX;
                if (!dragging && Math.abs(dy) > 10 * d && Math.abs(dy) > Math.abs(dx) && downY > HEADER_H * d && y > HEADER_H * d && y < gridBottom) dragging = true;
                if (dragging) {
                    scrollY = Math.max(0, Math.min(maxScroll, scrollY - (y - lastY)));
                    invalidate();
                }
                lastY = y;
                return true;
            } else if (act == MotionEvent.ACTION_UP) {
                if (!dragging) {
                    if (NavBar.handleTap(DockPickerActivity.this, getWidth(), getHeight(), d, downX, downY, new NavBar.Callbacks() {
                        @Override public void onBack() { finish(); }
                    })) return true;
                    if (loading) return true;
                    if (autoRect.contains(downX, downY)) {
                        if (custom) switchToAuto(); else switchToCustom();
                        return true;
                    }
                    for (int i = 0; i < slotRects.size(); i++) {
                        if (slotRects.get(i).contains(downX, downY)) {
                            if (!custom) switchToCustom();
                            selectedSlot = i;
                            invalidate();
                            return true;
                        }
                    }
                    float gridTop = 268 * d;
                    if (downY > gridTop && downY < gridBottom) {
                        float cx0 = getWidth() / 4f;
                        float cellH = 86 * d;
                        float cy = downY - gridTop + scrollY;
                        int col = (int) (downX / cx0);
                        int row = (int) (cy / cellH);
                        int idx = row * 4 + col;
                        if (col >= 0 && col < 4 && idx >= 0 && idx < apps.size()) {
                            DApp a = apps.get(idx);
                            if (!custom) switchToCustom();
                            Slot old = slots.get(selectedSlot);
                            int swap = -1;
                            for (int j = 0; j < 4; j++) {
                                if (j != selectedSlot && slots.get(j).pkg.equals(a.pkg) && slots.get(j).cls.equals(a.cls)) { swap = j; break; }
                            }
                            if (swap >= 0) {
                                String op = old.pkg, oc = old.cls, ol = old.label; Bitmap oi = old.icon;
                                setSlot(slots.get(swap), a);
                                slots.get(selectedSlot).pkg = op; slots.get(selectedSlot).cls = oc; slots.get(selectedSlot).label = ol; slots.get(selectedSlot).icon = oi;
                            } else {
                                setSlot(slots.get(selectedSlot), a);
                            }
                            saveCustom();
                            Toast.makeText(DockPickerActivity.this, "第 " + (selectedSlot + 1) + " 个：" + a.label, Toast.LENGTH_SHORT).show();
                            selectedSlot = (selectedSlot + 1) % 4;
                            invalidate();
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
    }
}
