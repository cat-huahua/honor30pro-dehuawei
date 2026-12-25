package com.meao.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** 晕车模式（仿 Apple Vehicle Motion Cues）：屏幕左右边缘绘制随加速度/晃动漂移的小圆点。 */
public class MotionCuesService extends Service {
    private WindowManager wm;
    private CuesView cues;
    private static final int NOTIF_ID = 2001;
    private static final String CH = "meao_motion";

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundCompat();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        cues = new CuesView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = Build.VERSION.SDK_INT >= 26 ? 2038 /* TYPE_APPLICATION_OVERLAY */
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        lp.format = android.graphics.PixelFormat.TRANSLUCENT;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.width = WindowManager.LayoutParams.MATCH_PARENT;
        lp.height = WindowManager.LayoutParams.MATCH_PARENT;
        try {
            getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("motion_cues_on", true).apply();
            wm.addView(cues, lp);
        } catch (Throwable t) {
            getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("motion_cues_on", false).apply();
            stopSelf();
        }
    }

    private void startForegroundCompat() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b = null;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                Class<?> nc = Class.forName("android.app.NotificationChannel");
                Object ch = nc.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(CH, "Meao Motion Cues", 2 /* IMPORTANCE_LOW */);
                if (nm != null) NotificationManager.class.getMethod("createNotificationChannel", nc).invoke(nm, ch);
                b = (Notification.Builder) Notification.Builder.class
                        .getConstructor(Context.class, String.class).newInstance(this, CH);
            }
        } catch (Throwable ignored) { }
        if (b == null) b = new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("晕车模式已开启")
                .setContentText("屏幕边缘动态圆点缓解晕车 · Meao")
                .setOngoing(true);
        startForeground(NOTIF_ID, b.build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }

    public static boolean isOn(Context ctx) {
        return ctx.getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).getBoolean("motion_cues_on", false);
    }

    @Override
    public void onDestroy() {
        if (wm != null && cues != null) {
            try { wm.removeView(cues); } catch (Throwable ignored) { }
        }
        if (cues != null) cues.stop();
        getSharedPreferences(MeaoTheme.PREFS, MODE_PRIVATE).edit().putBoolean("motion_cues_on", false).apply();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    static class CuesView extends View implements SensorEventListener {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler h = new Handler(Looper.getMainLooper());
        private final float d;
        private final SensorManager sm;
        private float sx = 0, sy = 0;      // 平滑后的线性加速度
        private float tx = 0, ty = 0;
        private float gx = 0, gy = 0;      // 重力低通估计（加速度计回退时使用）
        private boolean hasSensor = false;
        private boolean rawAccel = false;
        private float phase = 0f;

        private final Runnable tick = new Runnable() {
            @Override public void run() {
                sx += (tx - sx) * 0.12f;
                sy += (ty - sy) * 0.12f;
                phase += 0.055f;
                invalidate();
                h.postDelayed(this, 40L);
            }
        };

        CuesView(Context ctx) {
            super(ctx);
            d = getResources().getDisplayMetrics().density;
            sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            if (sm != null) {
                Sensor s = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
                if (s == null) { s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); rawAccel = s != null; }
                else rawAccel = false;
                if (s != null) {
                    try {
                        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
                        hasSensor = true;
                        android.util.Log.d("MotionCues", "sensor=" + s.getName());
                    } catch (Throwable ignored) { }
                }
            }
            h.post(tick);
        }

        void stop() {
            h.removeCallbacksAndMessages(null);
            try { if (sm != null) sm.unregisterListener(this); } catch (Throwable ignored) { }
        }

        @Override public void onSensorChanged(SensorEvent e) {
            if (e.values.length < 2) return;
            float ax = e.values[0], ay = e.values[1];
            if (rawAccel) {
                // 原始加速度计包含重力；用低通估计重力并相减得到线性加速度
                gx += (ax - gx) * 0.06f;
                gy += (ay - gy) * 0.06f;
                ax -= gx; ay -= gy;
            }
            tx = Math.max(-1f, Math.min(1f, ax / 4.5f));
            ty = Math.max(-1f, Math.min(1f, ay / 4.5f));
        }

        @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), hgt = getHeight();
            if (w <= 0 || hgt <= 0) return;
            float ox, oy;
            if (hasSensor) {
                ox = sx * 22 * d;
                oy = sy * 34 * d;
            } else {
                // 没有传感器时用柔和周期运动模拟（依然能减缓视觉冲突）
                ox = (float) Math.sin(phase) * 12 * d;
                oy = (float) Math.sin(phase * 1.7f) * 26 * d;
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xCCFFFFFF);
            p.setShadowLayer(2 * d, 0, 0, 0x88000000);
            float radius = 5.2f * d;
            float marginX = 16 * d;
            int count = 7;
            for (int side = 0; side < 2; side++) {
                float cx = side == 0 ? marginX : w - marginX;
                for (int i = 0; i < count; i++) {
                    float fy = (i + 0.7f) / (count + 0.4f);
                    float cy = fy * hgt + oy + (side == 0 ? ox * 0.25f : -ox * 0.25f);
                    canvas.drawCircle(cx + (side == 0 ? ox * 0.35f : -ox * 0.35f), cy, radius, p);
                }
            }
            p.clearShadowLayer();
        }
    }
}
