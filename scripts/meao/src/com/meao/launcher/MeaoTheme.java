package com.meao.launcher;

import android.content.Context;

/** Meao 主题：默认浅色 Android 15 (Pixel Material You) 风；可切绿色黑客暗色主题。 */
public class MeaoTheme {
    public static final String PREFS = "meao_settings";
    public static final String KEY_THEME = "theme";
    public static final String HACKER = "hacker";
    public static final String WHITE = "white"; // 浅色 / Android 15 Material You

    public static boolean isWhite(Context c) {
        // 默认浅色；只有显式设为 hacker 才是黑客主题
        return !HACKER.equals(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, WHITE));
    }

    public static void toggle(Context c) {
        boolean w = isWhite(c);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, w ? HACKER : WHITE).apply();
    }

    public static void setLight(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, WHITE).apply();
    }

    // Android 15 / Material You 浅色（柔和薄荷白底 + 白卡片 + Pixel 绿）
    public static int bg(Context c)        { return isWhite(c) ? 0xFFF6F9F7 : 0xFF040806; }
    public static int card(Context c)      { return isWhite(c) ? 0xFFFFFFFF : 0xFF0B1510; }
    public static int text(Context c)      { return isWhite(c) ? 0xFF1B1B1F : 0xFFD8FFE8; }
    public static int sub(Context c)       { return isWhite(c) ? 0xFF5F6368 : 0xFF6FA083; }
    public static int accent(Context c)    { return isWhite(c) ? 0xFF006C4C : 0xFF00FF88; }
    public static int accentText(Context c){ return isWhite(c) ? 0xFFFFFFFF : 0xFF001A0D; }
    public static int navBg(Context c)     { return isWhite(c) ? 0xFFFFFFFF : 0xFF020403; }
    public static int navIcon(Context c)   { return isWhite(c) ? 0xFF1F1F1F : 0xFFB6FFD6; }
    public static int navLine(Context c)   { return isWhite(c) ? 0x14000000 : 0x3300FF88; }
    public static int dockBg(Context c)    { return isWhite(c) ? 0xE6FFFFFF : 0x9907140D; }
    public static int dockStroke(Context c){ return isWhite(c) ? 0x1F000000 : 0x4000FF88; }
    public static int switchOff(Context c) { return isWhite(c) ? 0xFFDADCE0 : 0xFF1E3328; }
    public static int inputBg(Context c)   { return isWhite(c) ? 0xFFEDF1EE : 0xFF0E1A14; }
    public static int headerBg(Context c)  { return isWhite(c) ? 0xFFF6F9F7 : 0xE6060D09; }
    public static int placeholder(Context c){ return isWhite(c) ? 0xFFE6EAE7 : 0xFF102019; }
    public static int overlay(Context c)   { return isWhite(c) ? 0xD9F6F9F7 : 0xCC000000; }
    public static int barBg(Context c)     { return isWhite(c) ? 0xFFFFFFFF : 0xF2030805; }
    public static int divider(Context c)   { return isWhite(c) ? 0x14000000 : 0x2200FF88; }
    public static int ripple(Context c)    { return isWhite(c) ? 0x1F006C4C : 0x3300FF88; }
}
