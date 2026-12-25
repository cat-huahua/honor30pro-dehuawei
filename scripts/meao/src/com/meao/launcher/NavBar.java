package com.meao.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Method;

/** Meao 自绘「正常 Android」底部三键导航栏：返回(◁) / 主页(○) / 最近任务(□)。 */
public class NavBar {
    public interface Callbacks { void onBack(); }

    public static final float HEIGHT_DP = 46f;

    public static void draw(Canvas c, int w, int h, float d, Context ctx) {
        float nh = HEIGHT_DP * d;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(MeaoTheme.navBg(ctx));
        c.drawRect(0, h - nh, w, h, p);
        p.setColor(MeaoTheme.navLine(ctx));
        c.drawRect(0, h - nh, w, h - nh + 1.1f * d, p);

        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(2.1f * d);
        st.setColor(MeaoTheme.navIcon(ctx));
        st.setStrokeJoin(Paint.Join.ROUND);
        st.setStrokeCap(Paint.Cap.ROUND);
        float cy = h - nh / 2f;
        float size = 9.5f * d;
        // 返回：左向三角形
        float bx = w * 0.25f;
        Path tri = new Path();
        tri.moveTo(bx - size, cy);
        tri.lineTo(bx + size * 0.85f, cy - size);
        tri.lineTo(bx + size * 0.85f, cy + size);
        tri.close();
        c.drawPath(tri, st);
        // 主页：圆
        float hx = w * 0.5f;
        c.drawCircle(hx, cy, size, st);
        // 最近任务：圆角方块
        float rx = w * 0.75f;
        c.drawRoundRect(new android.graphics.RectF(rx - size, cy - size, rx + size, cy + size), 2.2f * d, 2.2f * d, st);
    }

    public static void goHome(Context ctx) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(i);
        } catch (Throwable ignored) { }
    }

    public static void openRecents(Context ctx) {
        try {
            Object sb = ctx.getSystemService("statusbar");
            if (sb != null) {
                Method m = sb.getClass().getMethod("showRecentApps");
                m.invoke(sb);
                return;
            }
        } catch (Throwable ignored) { }
        try {
            Intent i = new Intent("com.android.systemui.action.SHOW_RECENTS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) { }
    }

    public static boolean handleTap(Context ctx, int w, int h, float d, float x, float y, Callbacks cb) {
        float nh = HEIGHT_DP * d;
        if (y < h - nh) return false;
        if (x < w / 3f) {
            if (cb != null) cb.onBack();
        } else if (x < w * 2f / 3f) {
            goHome(ctx);
        } else {
            openRecents(ctx);
        }
        return true;
    }

    /** 可嵌入线性布局的底部 Android 三键栏（VideoActivity 用）。 */
    public static class NavBarView extends View {
        private final float d;
        private final Callbacks cb;
        public NavBarView(Context ctx, Callbacks cb) {
            super(ctx);
            this.d = getResources().getDisplayMetrics().density;
            this.cb = cb;
            setBackgroundColor(Color.TRANSPARENT);
        }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            int h = Math.round(HEIGHT_DP * d);
            setMeasuredDimension(w, h);
        }
        @Override protected void onDraw(Canvas canvas) {
            NavBar.draw(canvas, getWidth(), getHeight(), d, getContext());
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                NavBar.handleTap(getContext(), getWidth(), getHeight(), d, e.getX(), e.getY(), cb);
            }
            return true;
        }
    }
}
