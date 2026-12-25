package com.meao.launcher;

import android.content.Context;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** 可配置飞行模式（root: cmd connectivity / svc）+ 系统级广告拦截（Private DNS / AdGuard DNS）。 */
public class RadioControl {
    public static final String PREFS = "meao_settings";
    public static final String KEY_ALLOW_GSM = "airplane_allow_gsm";
    public static final String KEY_ALLOW_WIFI = "airplane_allow_wifi";
    public static final String KEY_ALLOW_BT = "airplane_allow_bt";
    public static final String ADGUARD_DNS = "dns.adguard-dns.com";
    public static final String KEY_SOFT_AIRPLANE = "airplane_soft";

    public static String execSu(String cmd) {
        String[] suPaths = {"/debug_ramdisk/su", "/system/bin/su", "/system/xbin/su", "su"};
        for (String su : suPaths) {
            try {
                ProcessBuilder pb = new ProcessBuilder(su, "-c", cmd);
                pb.redirectErrorStream(true);
                Process pr = pb.start();
                BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
                int rc = pr.waitFor();
                if (rc == 0) return sb.toString();
            } catch (Throwable ignored) { }
        }
        return null;
    }

    public static boolean isOfficialAirplane(Context ctx) {
        try { return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0; }
        catch (Throwable t) { return false; }
    }

    public static boolean isSoftAirplane(Context ctx) {
        return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_SOFT_AIRPLANE, false);
    }

    public static void setSoftAirplane(Context ctx, boolean v) {
        ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY_SOFT_AIRPLANE, v).apply();
    }

    /** 「Meao 飞行模式」：官方飞行模式 或 保留蜂窝射频的软件飞行模式。 */
    public static boolean isAirplane(Context ctx) {
        return isOfficialAirplane(ctx) || isSoftAirplane(ctx);
    }

    public static boolean allowGsm(Context ctx) { return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_ALLOW_GSM, false); }
    public static boolean allowWifi(Context ctx) { return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_ALLOW_WIFI, false); }
    public static boolean allowBt(Context ctx) { return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_ALLOW_BT, false); }

    public static void setAllow(Context ctx, String key, boolean v) {
        ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(key, v).apply();
    }

    private static void applyRadios(Context ctx) {
        execSu((allowWifi(ctx) ? "svc wifi enable" : "svc wifi disable"));
        execSu((allowBt(ctx) ? "svc bluetooth enable" : "svc bluetooth disable"));
        // 蜂窝：svc data 仅控制数据；部分 ROM 在飞行模式下仍可重新开启蜂窝数据
        execSu((allowGsm(ctx) ? "svc data enable" : "svc data disable"));
    }

    /**
     * 开飞行模式：
     * - 不允许蜂窝：走官方 cmd connectivity airplane-mode enable（蜂窝/Wi-Fi/蓝牙全关），再按分项拉回 Wi-Fi/蓝牙
     * - 允许蜂窝：软件飞行模式——保持系统飞行模式关闭（蜂窝射频/通话/数据在线），只关 Wi-Fi/蓝牙（按分项）
     * 关飞行模式：官方关闭 + 若之前是软件飞行则恢复 Wi-Fi/蓝牙/数据。
     */
    public static boolean setAirplane(final Context ctx, final boolean on) {
        if (on) {
            if (allowGsm(ctx)) {
                execSu("cmd connectivity airplane-mode disable");
                try { Thread.sleep(600); } catch (InterruptedException ignored) { }
                setSoftAirplane(ctx, true);
                applyRadios(ctx);
                return true;
            }
            setSoftAirplane(ctx, false);
            String out = execSu("cmd connectivity airplane-mode enable");
            try { Thread.sleep(900); } catch (InterruptedException ignored) { }
            applyRadios(ctx);
            return out != null;
        }
        setSoftAirplane(ctx, false);
        String out = execSu("cmd connectivity airplane-mode disable");
        try { Thread.sleep(800); } catch (InterruptedException ignored) { }
        // 关闭「Meao 飞行模式」后恢复正常无线连接
        execSu("svc wifi enable; svc bluetooth enable; svc data enable");
        return out != null;
    }

    /** 飞行模式开启期间切换「允许蜂窝/GSM」：在官方飞行模式与软件飞行模式之间切换。 */
    public static boolean setAllowGsmDuringAirplane(final Context ctx, final boolean allow) {
        setAllow(ctx, KEY_ALLOW_GSM, allow);
        if (!isAirplane(ctx)) return true;
        if (allow) {
            // 切到软件飞行：关掉官方飞行模式让蜂窝射频恢复，再按分项设置 Wi-Fi/蓝牙
            setSoftAirplane(ctx, true);
            execSu("cmd connectivity airplane-mode disable");
            try { Thread.sleep(900); } catch (InterruptedException ignored) { }
            applyRadios(ctx);
            return true;
        } else {
            // 切回官方飞行：蜂窝射频关闭
            setSoftAirplane(ctx, false);
            String out = execSu("cmd connectivity airplane-mode enable");
            try { Thread.sleep(900); } catch (InterruptedException ignored) { }
            applyRadios(ctx);
            return out != null;
        }
    }

    public static void setWifi(boolean on) { execSu(on ? "svc wifi enable" : "svc wifi disable"); }
    public static void setBt(boolean on) { execSu(on ? "svc bluetooth enable" : "svc bluetooth disable"); }
    public static void setGsm(boolean on) { execSu(on ? "svc data enable" : "svc data disable"); }

    // ---------------- 系统级广告拦截（Private DNS） ----------------

    public static boolean isAdBlockOn(Context ctx) {
        try {
            String mode = Settings.Global.getString(ctx.getContentResolver(), "private_dns_mode");
            String spec = Settings.Global.getString(ctx.getContentResolver(), "private_dns_specifier");
            return "hostname".equals(mode) && ADGUARD_DNS.equals(spec);
        } catch (Throwable t) { return false; }
    }

    public static boolean setAdBlock(boolean on) {
        String cmd;
        if (on) {
            cmd = "settings put global private_dns_mode hostname; settings put global private_dns_specifier " + ADGUARD_DNS;
        } else {
            cmd = "settings put global private_dns_mode opportunistic; settings delete global private_dns_specifier";
        }
        return execSu(cmd) != null;
    }
}
