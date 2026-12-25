package com.meao.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Meao 壁纸选择：自动轮播 or 固定某一张静态壁纸。 */
public class WallpaperPickerActivity extends Activity {
    private PickerView view;
    private final ArrayList<String> files = new ArrayList<>();
    private final ArrayList<Bitmap> thumbs = new ArrayList<>();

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
        File dir = new File(Environment.getExternalStorageDirectory(), "Meao/wallpapers");
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) {
                String n = f.getName().toLowerCase();
                if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) files.add(f.getAbsolutePath());
            }
        }
        Collections.sort(files);
        for (int i = 0; i < files.size(); i++) thumbs.add(null);
        view = new PickerView(this);
        setContentView(view);
        new Thread(new Runnable() {
            @Override public void run() {
                for (int i = 0; i < files.size(); i++) {
                    Bitmap b = decodeSquare(files.get(i), 240);
                    final int idx = i;
                    final Bitmap bmp = b;
                    runOnUiThread(new Runnable() {
                        @Override public void run() { if (idx < thumbs.size()) { thumbs.set(idx, bmp); view.invalidate(); } }
                    });
                }
            }
        }).start();
    }

    private static Bitmap decodeSquare(String path, int size) {
        try {
            BitmapFactory.Options bo = new BitmapFactory.Options();
            bo.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bo);
            if (bo.outWidth <= 0 || bo.outHeight <= 0) return null;
            int sample = 1;
            while ((bo.outWidth / (sample * 2)) >= size && (bo.outHeight / (sample * 2)) >= size) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap src = BitmapFactory.decodeFile(path, o);
            if (src == null) return null;
            int m = Math.min(src.getWidth(), src.getHeight());
            int x = (src.getWidth() - m) / 2, y = (src.getHeight() - m) / 2;
            Bitmap sq = Bitmap.createBitmap(src, x, y, m, m);
            if (sq != src) src.recycle();
            Bitmap out = Bitmap.createScaledBitmap(sq, size, size, true);
            if (out != sq) sq.recycle();
            return out;
        } catch (Throwable t) { return null; }
    }

    private void pick(int index) { // 0 = 自动轮播，>0 = 固定 files[index-1]
        SharedPreferences sp = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE);
        if (index == 0) {
            sp.edit().putBoolean("wallpaper_auto", true).remove("wallpaper_selected").apply();
            Toast.makeText(this, "壁纸：自动轮播", Toast.LENGTH_SHORT).show();
        } else {
            String path = files.get(index - 1);
            String name = new File(path).getName();
            sp.edit().putBoolean("wallpaper_auto", false).putString("wallpaper_selected", name).apply();
            Toast.makeText(this, "壁纸已固定：" + name, Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    void applyImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    class PickerView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final RectF hitAuto = new RectF();
        private final ArrayList<RectF> hits = new ArrayList<>();
        private float cell, gap;

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            GestureExclusion.apply(this);
        }

        PickerView(Context ctx) {
            super(ctx);
            d = getResources().getDisplayMetrics().density;
            setBackgroundColor(MeaoTheme.bg(WallpaperPickerActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        private float gridTop() { return 98 * d; }
        private float gridLeft() { return 14 * d; }

        @Override protected void onDraw(Canvas cnv) {
            super.onDraw(cnv);
            int w = getWidth(), h = getHeight();
            cnv.drawColor(MeaoTheme.bg(WallpaperPickerActivity.this));
            tp.setColor(MeaoTheme.text(WallpaperPickerActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(32 * d);
            tp.setTextAlign(Paint.Align.LEFT);
            cnv.drawText("Wallpaper", 18 * d, 62 * d, tp);
            tp.setColor(MeaoTheme.sub(WallpaperPickerActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(12 * d);
            cnv.drawText("选择固定壁纸，或自动轮播猫猫壁纸", 19 * d, 83 * d, tp);

            gap = 8 * d;
            cell = (w - gridLeft() * 2 - gap * 2) / 3f;
            float y0 = gridTop();
            SharedPreferences sp = getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE);
            boolean auto = sp.getBoolean("wallpaper_auto", true);
            String sel = sp.getString("wallpaper_selected", "");

            // 自动轮播 tile
            hitAuto.set(gridLeft(), y0, gridLeft() + cell, y0 + cell);
            p.setStyle(Paint.Style.FILL);
            p.setColor(MeaoTheme.accent(WallpaperPickerActivity.this));
            cnv.drawRoundRect(hitAuto, 18 * d, 18 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setColor(auto ? MeaoTheme.text(WallpaperPickerActivity.this) : 0x55FFFFFF);
            cnv.drawRoundRect(hitAuto, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.accentText(WallpaperPickerActivity.this));
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tp.setTextSize(15 * d);
            tp.setTextAlign(Paint.Align.CENTER);
            cnv.drawText("自动轮播", hitAuto.centerX(), hitAuto.centerY() - 2 * d, tp);
            tp.setTextSize(10.5f * d);
            cnv.drawText(auto ? "✓ 当前" : "Auto", hitAuto.centerX(), hitAuto.centerY() + 17 * d, tp);

            // 固定壁纸 tiles
            hits.clear();
            for (int i = 0; i < files.size(); i++) {
                int idx = i + 1;
                int col = idx % 3, row = idx / 3;
                float left = gridLeft() + col * (cell + gap);
                float top = y0 + row * (cell + gap);
                RectF r = new RectF(left, top, left + cell, top + cell);
                hits.add(r);
                Path clip = new Path();
                clip.addRoundRect(r, 18 * d, 18 * d, Path.Direction.CW);
                cnv.save();
                cnv.clipPath(clip);
                Bitmap b = i < thumbs.size() ? thumbs.get(i) : null;
                if (b != null) cnv.drawBitmap(b, null, r, p);
                else { p.setStyle(Paint.Style.FILL); p.setColor(MeaoTheme.placeholder(WallpaperPickerActivity.this)); cnv.drawRect(r, p); }
                cnv.restore();
                boolean isSel = !auto && new File(files.get(i)).getName().equals(sel);
                if (isSel) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(3.2f * d);
                    p.setColor(MeaoTheme.accent(WallpaperPickerActivity.this));
                    cnv.drawRoundRect(r, 18 * d, 18 * d, p);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.2f * d);
                    p.setColor(0x33FFFFFF);
                    cnv.drawRoundRect(r, 18 * d, 18 * d, p);
                }
            }
            NavBar.draw(cnv, w, h, d, WallpaperPickerActivity.this);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = e.getX(), y = e.getY();
                if (NavBar.handleTap(WallpaperPickerActivity.this, getWidth(), getHeight(), d, x, y, new NavBar.Callbacks() {
                    @Override public void onBack() { finish(); }
                })) return true;
                if (hitAuto.contains(x, y)) { pick(0); return true; }
                for (int i = 0; i < hits.size(); i++) {
                    if (hits.get(i).contains(x, y)) { pick(i + 1); return true; }
                }
            }
            return true;
        }
    }
}
