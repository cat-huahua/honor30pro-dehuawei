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
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

/** Meao 设置：自动车机模式（蓝牙自动免打扰）+ 免打扰开关 + 系统设置入口。 */
public class SettingsActivity extends Activity {
    private SettingsView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int dots = 1;
    private boolean alive = true;

    private final Runnable dotAnim = new Runnable() {
        @Override public void run() {
            if (!alive) return;
            dots = (dots % 3) + 1;
            if (view != null) view.invalidate();
            handler.postDelayed(this, 380L);
        }
    };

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
            if (view != null) view.invalidate();
        }
    }

    @Override public void onResume() {
        super.onResume();
        alive = true;
        handler.removeCallbacks(dotAnim);
        handler.post(dotAnim);
        if (view != null) view.invalidate();
    }

    @Override public void onPause() {
        alive = false;
        handler.removeCallbacks(dotAnim);
        super.onPause();
    }

    private void toggleDnd() {
        boolean want = !CarMode.isDndOn(this);
        boolean ok = CarMode.setDnd(this, want);
        if (!ok) {
            Toast.makeText(this, "请允许 Meao 使用免打扰权限", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            } catch (Throwable t) {
                try { startActivity(new Intent("android.settings.ZEN_MODE_SETTINGS")); } catch (Throwable ignored) { }
            }
        }
        if (view != null) view.invalidate();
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

    class SettingsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final RectF card1 = new RectF(), card2 = new RectF(), card3 = new RectF(), card4 = new RectF(), cardTheme = new RectF();
        private final RectF sw1 = new RectF(), sw2 = new RectF();
        private float downX, downY;

        SettingsView(Activity a) {
            super(a);
            d = getResources().getDisplayMetrics().density;
            setBackgroundColor(MeaoTheme.bg(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        private float baseY() { return getHeight() - NavBar.HEIGHT_DP * d; }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            // 顶部大标题（iOS 风格）
            setBackgroundColor(MeaoTheme.bg(SettingsActivity.this));
            tp.setColor(MeaoTheme.text(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tp.setTextSize(35 * d);
            canvas.drawText("Settings", 20 * d, 68 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this));
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tp.setTextSize(12 * d);
            canvas.drawText("Meao · 车机模式 / 免打扰 / 系统设置", 21 * d, 92 * d, tp);

            float left = 14 * d, right = w - 14 * d;
            float y = 116 * d;
            float rowH = 76 * d;
            float groupGap = 16 * d;

            // 卡片 1：自动车机模式（两行）
            card1.set(left, y, right, y + rowH + 34 * d);
            p.setStyle(Paint.Style.FILL); p.setColor(MeaoTheme.card(SettingsActivity.this));
            canvas.drawRoundRect(card1, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this)); tp.setTextSize(17 * d);
            canvas.drawText("自动车机模式", left + 16 * d, y + 31 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this)); tp.setTextSize(11.5f * d);
            boolean auto = CarMode.isAuto(getContext());
            String status = auto ? ("车机蓝牙监听中，自动开启免打扰" + (dots == 1 ? "·" : dots == 2 ? "··" : "···"))
                    : "关闭（连接车机蓝牙时自动进入免打扰）";
            canvas.drawText(status, left + 16 * d, y + 52 * d, tp);
            sw1.set(right - 64 * d, y + 18 * d, right - 16 * d, y + 48 * d);
            drawSwitch(canvas, sw1, auto);

            y = card1.bottom + groupGap;
            // 卡片 2：免打扰
            card2.set(left, y, right, y + rowH);
            p.setColor(MeaoTheme.card(SettingsActivity.this));
            canvas.drawRoundRect(card2, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this)); tp.setTextSize(17 * d);
            canvas.drawText("免打扰", left + 16 * d, y + 31 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this)); tp.setTextSize(11.5f * d);
            boolean dnd = CarMode.isDndOn(getContext());
            String dndSub = dnd ? "已开启（Do Not Disturb）" : "已关闭（Do Not Disturb）";
            if (!CarMode.hasDndAccess(getContext())) dndSub += " · 点击授权";
            canvas.drawText(dndSub, left + 16 * d, y + 53 * d, tp);
            sw2.set(right - 64 * d, y + 18 * d, right - 16 * d, y + 48 * d);
            drawSwitch(canvas, sw2, dnd);

            y = card2.bottom + groupGap;
            // 卡片 3：华为图库
            card3.set(left, y, right, y + rowH);
            p.setColor(MeaoTheme.card(SettingsActivity.this));
            canvas.drawRoundRect(card3, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this)); tp.setTextSize(17 * d);
            canvas.drawText("华为图库", left + 16 * d, y + 31 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this)); tp.setTextSize(11.5f * d);
            canvas.drawText("照片 / 自动成片（华为原版图库）", left + 16 * d, y + 53 * d, tp);
            drawChevron(canvas, right - 28 * d, y + rowH / 2f);

            y = card3.bottom + 10 * d;
            // 卡片 4：Android 系统设置
            card4.set(left, y, right, y + rowH);
            p.setColor(MeaoTheme.card(SettingsActivity.this));
            canvas.drawRoundRect(card4, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this)); tp.setTextSize(17 * d);
            canvas.drawText("Android 系统设置", left + 16 * d, y + 31 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this)); tp.setTextSize(11.5f * d);
            canvas.drawText("打开原厂系统设置", left + 16 * d, y + 53 * d, tp);
            drawChevron(canvas, right - 28 * d, y + rowH / 2f);

            y = card4.bottom + 10 * d;
            cardTheme.set(left, y, right, y + rowH);
            p.setColor(MeaoTheme.card(SettingsActivity.this));
            canvas.drawRoundRect(cardTheme, 18 * d, 18 * d, p);
            tp.setColor(MeaoTheme.text(SettingsActivity.this)); tp.setTextSize(17 * d);
            canvas.drawText("主题 Theme", left + 16 * d, y + 31 * d, tp);
            tp.setColor(MeaoTheme.sub(SettingsActivity.this)); tp.setTextSize(11.5f * d);
            boolean white = MeaoTheme.isWhite(SettingsActivity.this);
            canvas.drawText(white ? "白色主题 White（点击切换绿色黑客主题）" : "绿色黑客主题 Green Hacker（点击切换白色主题）",
                    left + 16 * d, y + 53 * d, tp);
            drawChevron(canvas, right - 28 * d, y + rowH / 2f);

            NavBar.draw(canvas, w, h, d, SettingsActivity.this);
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

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = x; downY = y;
                return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                if (Math.abs(x - downX) > 18 * d || Math.abs(y - downY) > 18 * d) return true;
                if (NavBar.handleTap(SettingsActivity.this, getWidth(), getHeight(), d, x, y, new NavBar.Callbacks() {
                    @Override public void onBack() { finish(); }
                })) return true;
                if (card1.contains(x, y)) {
                    boolean nv = !CarMode.isAuto(SettingsActivity.this);
                    CarMode.setAuto(SettingsActivity.this, nv);
                    Toast.makeText(SettingsActivity.this, nv ? "自动车机模式已开启" : "自动车机模式已关闭", Toast.LENGTH_SHORT).show();
                    invalidate();
                } else if (card2.contains(x, y)) {
                    toggleDnd();
                } else if (card3.contains(x, y)) {
                    openHuaweiGallery();
                } else if (card4.contains(x, y)) {
                    openSystemSettings();
                } else if (cardTheme.contains(x, y)) {
                    MeaoTheme.toggle(SettingsActivity.this);
                    Toast.makeText(SettingsActivity.this, MeaoTheme.isWhite(SettingsActivity.this) ? "白色主题" : "绿色黑客主题", Toast.LENGTH_SHORT).show();
                    invalidate();
                }
                return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
