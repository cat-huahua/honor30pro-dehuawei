package com.meao.launcher;

import android.app.NotificationManager;
import android.content.Context;

/** 车机模式/免打扰（Do Not Disturb）控制。 */
public class CarMode {
    public static final String PREFS = "meao_settings";
    public static final String KEY_AUTO = "auto_car_mode";
    public static final String KEY_ACTIVE = "car_mode_active";
    public static final String KEY_DND = "dnd_on";

    public static boolean isAuto(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO, false);
    }

    public static void setAuto(Context ctx, boolean on) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO, on).apply();
    }

    public static boolean hasDndAccess(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.isNotificationPolicyAccessGranted();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isDndOn(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (Throwable t) {
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DND, false);
        }
    }

    public static boolean setDnd(Context ctx, boolean on) {
        boolean ok = false;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_NONE
                        : NotificationManager.INTERRUPTION_FILTER_ALL);
                ok = true;
            }
        } catch (Throwable ignored) { }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DND, on).apply();
        return ok;
    }
}
