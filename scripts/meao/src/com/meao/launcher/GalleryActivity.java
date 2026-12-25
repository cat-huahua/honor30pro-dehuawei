package com.meao.launcher;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Meao Photos：仿 Apple 照片网格 + 一键自动成片（MediaCodec 在本机生成 MP4）。 */
public class GalleryActivity extends Activity {
    private GalleryView view;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<ImageItem> images = new ArrayList<>();
    private volatile boolean alive = true;
    private boolean generating = false;
    private int progress = 0;
    private String latestVideo = null;

    static class ImageItem {
        String path;
        Bitmap thumb;
        boolean selected;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        view = new GalleryView(this);
        setContentView(view);
        loadImagesAsync();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }

    private void loadImagesAsync() {
        new Thread(new Runnable() {
            @Override public void run() {
                ArrayList<ImageItem> list = new ArrayList<>();
                // 1) Meao 猫猫壁纸优先（本地生成，保证猫猫主题可用）
                File wp = new File(Environment.getExternalStorageDirectory(), "Meao/wallpapers");
                File[] fs = wp.listFiles();
                if (fs != null) {
                    ArrayList<File> files = new ArrayList<>();
                    for (File f : fs) {
                        String n = f.getName().toLowerCase(Locale.US);
                        if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) files.add(f);
                    }
                    Collections.sort(files, new java.util.Comparator<File>() {
                        @Override public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
                    });
                    for (File f : files) {
                        ImageItem it = new ImageItem();
                        it.path = f.getAbsolutePath();
                        list.add(it);
                    }
                }
                // 2) 系统相册最近照片（最多共 150 张，避免一次加载太多）
                Cursor c = null;
                try {
                    ContentResolver cr = getContentResolver();
                    c = cr.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            new String[]{MediaStore.Images.Media.DATA}, null, null,
                            MediaStore.Images.Media.DATE_MODIFIED + " DESC");
                    if (c != null) {
                        int idx = c.getColumnIndex(MediaStore.Images.Media.DATA);
                        while (c.moveToNext() && list.size() < 150) {
                            String p = idx >= 0 ? c.getString(idx) : null;
                            if (p == null || !new File(p).isFile()) continue;
                            boolean dup = false;
                            for (ImageItem e : list) if (e.path.equals(p)) { dup = true; break; }
                            if (dup) continue;
                            ImageItem it = new ImageItem();
                            it.path = p;
                            list.add(it);
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (c != null) try { c.close(); } catch (Throwable ignored) { }
                }
                final ArrayList<ImageItem> loaded = list;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        images.clear();
                        images.addAll(loaded);
                        view.invalidate();
                    }
                });
                // 缩略图顺序加载
                for (int i = 0; i < loaded.size() && alive; i++) {
                    final ImageItem it = loaded.get(i);
                    final Bitmap b = decodeThumb(it.path, 256);
                    if (b == null) continue;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) { b.recycle(); return; }
                            it.thumb = b;
                            view.invalidate();
                        }
                    });
                }
            }
        }).start();
    }

    private static Bitmap decodeThumb(String path, int size) {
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
        } catch (Throwable t) {
            return null;
        }
    }

    private void startAutoVideo() {
        if (generating) return;
        final ArrayList<String> paths = new ArrayList<>();
        for (ImageItem it : images) if (it.selected && paths.size() < 12) paths.add(it.path);
        if (paths.isEmpty()) {
            for (ImageItem it : images) {
                if (paths.size() >= 9) break;
                paths.add(it.path);
            }
        }
        if (paths.isEmpty()) {
            Toast.makeText(this, "没有照片", Toast.LENGTH_SHORT).show();
            return;
        }
        generating = true;
        progress = 0;
        view.invalidate();
        final File dir = new File(Environment.getExternalStorageDirectory(), "Meao/videos");
        if (!dir.exists()) dir.mkdirs();
        final String name = "meao_auto_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        final String outPath = new File(dir, name).getAbsolutePath();
        Toast.makeText(this, "正在自动生成视频…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = SlideshowEncoder.generate(paths, outPath, new SlideshowEncoder.Listener() {
                    @Override public void onProgress(final int percent) {
                        ui.post(new Runnable() {
                            @Override public void run() { progress = percent; view.invalidate(); }
                        });
                    }
                });
                final boolean success = ok;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        generating = false;
                        view.invalidate();
                        if (success) {
                            latestVideo = outPath;
                            try {
                                MediaScannerConnection.scanFile(GalleryActivity.this, new String[]{outPath}, new String[]{"video/mp4"}, null);
                            } catch (Throwable ignored) { }
                            Toast.makeText(GalleryActivity.this, "已生成视频: " + name, Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(GalleryActivity.this, "视频生成失败", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void playLatest() {
        String p = latestVideo;
        if (p == null) {
            File dir = new File(Environment.getExternalStorageDirectory(), "Meao/videos");
            File[] fs = dir.listFiles();
            if (fs != null) {
                ArrayList<File> vids = new ArrayList<>();
                for (File f : fs) if (f.isFile() && f.getName().endsWith(".mp4")) vids.add(f);
                Collections.sort(vids, new java.util.Comparator<File>() {
                    @Override public int compare(File a, File b) { return b.getName().compareTo(a.getName()); }
                });
                if (!vids.isEmpty()) p = vids.get(0).getAbsolutePath();
            }
        }
        if (p == null) {
            Toast.makeText(this, "还没有生成视频", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(this, VideoActivity.class);
        i.putExtra("path", p);
        startActivity(i);
    }

    class GalleryView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF r = new RectF();
        private float d;
        private float headerH = 98;
        private float barH = 68;
        private float gridTop, gridBottom;
        private float cell, gap;
        private float scrollY = 0, maxScroll = 0;
        private float downX, downY, lastY;
        private boolean dragging = false;
        private boolean downOnButton = false;
        private String downButton = null;
        private final ArrayList<ThumbHit> thumbHits = new ArrayList<>();

        static final int BTN_SELECT = 1, BTN_GENERATE = 2, BTN_PLAY = 3;

        class ThumbHit {
            RectF rect;
            ImageItem item;
        }

        GalleryView(Context ctx) {
            super(ctx);
            d = getResources().getDisplayMetrics().density;
            headerH = 92 * d;
            barH = 66 * d;
            tp.setColor(MeaoTheme.text(GalleryActivity.this));
            tp.setTextAlign(Paint.Align.LEFT);
            setBackgroundColor(MeaoTheme.bg(GalleryActivity.this));
            setSystemUiFlags();
        }

        void setSystemUiFlags() {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            gap = 3 * d;
            cell = (w - gap * 2) / 3f;
            gridTop = headerH;
            gridBottom = h - barH - NavBar.HEIGHT_DP * d;
            updateMaxScroll();
        }

        private void updateMaxScroll() {
            int rows = (images.size() + 2) / 3;
            float content = rows * (cell + gap) + 8 * d;
            float viewH = Math.max(1, gridBottom - gridTop);
            maxScroll = Math.max(0, content - viewH);
            if (scrollY > maxScroll) scrollY = maxScroll;
            if (scrollY < 0) scrollY = 0;
        }

        private RectF headerButtonRect() {
            return new RectF(getWidth() - 122 * d, 34 * d, getWidth() - 16 * d, 72 * d);
        }

        private RectF bottomButtonRect(int idx) {
            float w = getWidth() / 3f;
            float base = getHeight() - NavBar.HEIGHT_DP * d;
            return new RectF(idx * w + 10 * d, base - barH + 9 * d, (idx + 1) * w - 10 * d, base - 9 * d);
        }

        private void drawRoundButton(Canvas c, RectF r, String label, int bg, int fg, float textSize) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(bg);
            c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
            tp.setColor(fg);
            tp.setTextSize(textSize);
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tp.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = tp.getFontMetrics();
            float ty = r.centerY() - (fm.ascent + fm.descent) / 2f;
            c.drawText(label, r.centerX(), ty, tp);
            tp.setTextAlign(Paint.Align.LEFT);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            // 背景
            canvas.drawColor(MeaoTheme.bg(GalleryActivity.this));

            // 照片网格（裁剪在网格区域内滚动）
            canvas.save();
            canvas.clipRect(0, gridTop, w, gridBottom);
            thumbHits.clear();
            float startY = gridTop - scrollY + 4 * d;
            for (int i = 0; i < images.size(); i++) {
                int col = i % 3, row = i / 3;
                float left = gap + col * (cell + gap);
                float top = startY + row * (cell + gap);
                if (top + cell < gridTop - cell || top > gridBottom + cell) continue;
                ImageItem it = images.get(i);
                r.set(left, top, left + cell, top + cell);
                if (it.thumb != null) {
                    float rad = 9 * d;
                    clip.reset();
                    clip.addRoundRect(r, rad, rad, Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(clip);
                    canvas.drawBitmap(it.thumb, null, r, p);
                    canvas.restore();
                } else {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(MeaoTheme.placeholder(GalleryActivity.this));
                    canvas.drawRoundRect(r, 9 * d, 9 * d, p);
                }
                // 选择圈（Apple 风格）
                float cx = r.right - 18 * d, cy = r.top + 18 * d;
                p.setStyle(Paint.Style.FILL);
                p.setColor(it.selected ? 0xFF0A84FF : 0x66000000);
                canvas.drawCircle(cx, cy, 11 * d, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * d);
                p.setColor(0xCCFFFFFF);
                canvas.drawCircle(cx, cy, 11 * d, p);
                if (it.selected) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.4f * d);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setColor(Color.WHITE);
                    Path ck = new Path();
                    ck.moveTo(cx - 4.5f * d, cy + 0.3f * d);
                    ck.lineTo(cx - 1.2f * d, cy + 3.6f * d);
                    ck.lineTo(cx + 5f * d, cy - 3.4f * d);
                    canvas.drawPath(ck, p);
                }
                ThumbHit hit = new ThumbHit();
                hit.rect = new RectF(r);
                hit.item = it;
                thumbHits.add(hit);
            }
            canvas.restore();

            // 顶部标题栏（半透明毛玻璃感）
            p.setStyle(Paint.Style.FILL);
            p.setColor(MeaoTheme.headerBg(GalleryActivity.this));
            canvas.drawRect(0, 0, w, headerH, p);
            tp.setColor(MeaoTheme.text(GalleryActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(34 * d);
            canvas.drawText("Photos", 18 * d, 60 * d, tp);
            int sel = 0;
            for (ImageItem it : images) if (it.selected) sel++;
            String genLabel = sel > 0 ? ("自动成片(" + sel + ")") : "自动成片";
            RectF hb = headerButtonRect();
            drawRoundButton(canvas, hb, genLabel, MeaoTheme.accent(GalleryActivity.this), MeaoTheme.accentText(GalleryActivity.this), 12.5f * d);
            tp.setColor(MeaoTheme.sub(GalleryActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(11.5f * d);
            canvas.drawText("Meao Photos · " + images.size() + " 张", 19 * d, 80 * d, tp);

            // 底部工具栏（上方是宿主 Android 导航栏）
            p.setStyle(Paint.Style.FILL);
            p.setColor(MeaoTheme.barBg(GalleryActivity.this));
            canvas.drawRect(0, gridBottom, w, gridBottom + barH, p);
            p.setColor(0x22FFFFFF);
            canvas.drawRect(0, gridBottom, w, gridBottom + 1.2f * d, p);
            NavBar.draw(canvas, w, h, d, GalleryActivity.this);
            boolean allSelected = !images.isEmpty() && sel == images.size();
            drawRoundButton(canvas, bottomButtonRect(0), allSelected ? "取消全选" : "全选", MeaoTheme.card(GalleryActivity.this), MeaoTheme.text(GalleryActivity.this), 13 * d);
            drawRoundButton(canvas, bottomButtonRect(1), "一键成片", MeaoTheme.accent(GalleryActivity.this), MeaoTheme.accentText(GalleryActivity.this), 13 * d);
            drawRoundButton(canvas, bottomButtonRect(2), "播放视频", MeaoTheme.card(GalleryActivity.this), MeaoTheme.text(GalleryActivity.this), 13 * d);

            // 生成中遮罩
            if (generating) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(MeaoTheme.overlay(GalleryActivity.this));
                canvas.drawRect(0, 0, w, h, p);
                tp.setColor(MeaoTheme.text(GalleryActivity.this));
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tp.setTextSize(20 * d);
                canvas.drawText("正在自动生成视频…", w / 2f, h * 0.44f, tp);
                // 进度条
                float bw = w * 0.62f, bh = 8 * d;
                float bx = (w - bw) / 2f, by = h * 0.48f;
                p.setColor(0x33FFFFFF);
                canvas.drawRoundRect(new RectF(bx, by, bx + bw, by + bh), bh / 2f, bh / 2f, p);
                p.setColor(MeaoTheme.accent(GalleryActivity.this));
                canvas.drawRoundRect(new RectF(bx, by, bx + bw * Math.max(0.02f, progress / 100f), by + bh), bh / 2f, bh / 2f, p);
                tp.setTextSize(13 * d);
                tp.setColor(MeaoTheme.sub(GalleryActivity.this));
                canvas.drawText(progress + "%", w / 2f, by + 34 * d, tp);
                tp.setTextAlign(Paint.Align.LEFT);
            }
        }

        private boolean hitButton(float x, float y) {
            if (headerButtonRect().contains(x, y)) { startAutoVideo(); return true; }
            if (y >= getHeight() - NavBar.HEIGHT_DP * d - barH) {
                if (bottomButtonRect(0).contains(x, y)) {
                    boolean all = !images.isEmpty();
                    for (ImageItem it : images) if (!it.selected) { all = false; break; }
                    for (ImageItem it : images) it.selected = !all;
                    invalidate();
                    return true;
                }
                if (bottomButtonRect(1).contains(x, y)) { startAutoVideo(); return true; }
                if (bottomButtonRect(2).contains(x, y)) { playLatest(); return true; }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = x; downY = y; lastY = y; dragging = false;
                    if (y >= getHeight() - NavBar.HEIGHT_DP * d) { downOnButton = true; return true; }
                    downOnButton = generating || hitButton(x, y);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (downOnButton || generating) return true;
                    if (!dragging && Math.abs(y - downY) > 12 * d) dragging = true;
                    if (dragging && y > headerH && y < gridBottom) {
                        scrollY -= (y - lastY);
                        updateMaxScroll();
                        invalidate();
                    }
                    lastY = y;
                    return true;
                case MotionEvent.ACTION_UP:
                    if (y >= getHeight() - NavBar.HEIGHT_DP * d) {
                        NavBar.handleTap(GalleryActivity.this, getWidth(), getHeight(), d, x, y, new NavBar.Callbacks() {
                            @Override public void onBack() { GalleryActivity.this.finish(); }
                        });
                        return true;
                    }
                    if (downOnButton || dragging || generating) return true;
                    if (y > gridTop && y < gridBottom) {
                        for (ThumbHit hit : thumbHits) {
                            if (hit.rect.contains(x, y)) {
                                hit.item.selected = !hit.item.selected;
                                invalidate();
                                break;
                            }
                        }
                    }
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
