package com.meao.launcher;

import android.content.Context;

/** Meao 主题：默认绿色黑客主题（黑+荧光绿），可切白色主题。 */
public class MeaoTheme {
    public static final String PREFS = "meao_settings";
    public static final String KEY_THEME = "theme";
    public static final String HACKER = "hacker";
    public static final String WHITE = "white";

    public static boolean isWhite(Context c) {
        return WHITE.equals(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, HACKER));
    }

    public static void toggle(Context c) {
        boolean w = isWhite(c);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, w ? HACKER : WHITE).apply();
    }

    public static int bg(Context c)        { return isWhite(c) ? 0xFFF4F5F7 : 0xFF040806; }
    public static int card(Context c)      { return isWhite(c) ? 0xFFFFFFFF : 0xFF0B1510; }
    public static int text(Context c)      { return isWhite(c) ? 0xFF111315 : 0xFFD8FFE8; }
    public static int sub(Context c)       { return isWhite(c) ? 0xFF6B7280 : 0xFF6FA083; }
    public static int accent(Context c)    { return isWhite(c) ? 0xFF00A86B : 0xFF00FF88; }
    public static int accentText(Context c){ return isWhite(c) ? 0xFFFFFFFF : 0xFF001A0D; }
    public static int navBg(Context c)     { return isWhite(c) ? 0xFFF7F7FA : 0xFF020403; }
    public static int navIcon(Context c)   { return isWhite(c) ? 0xFF111315 : 0xFFB6FFD6; }
    public static int navLine(Context c)   { return isWhite(c) ? 0x22000000 : 0x3300FF88; }
    public static int dockBg(Context c)    { return isWhite(c) ? 0xD9FFFFFF : 0x9907140D; }
    public static int dockStroke(Context c){ return isWhite(c) ? 0x22000000 : 0x4000FF88; }
    public static int switchOff(Context c) { return isWhite(c) ? 0xFFD1D5DB : 0xFF1E3328; }
    public static int inputBg(Context c)   { return isWhite(c) ? 0xFFE9EBEF : 0xFF0E1A14; }
    public static int headerBg(Context c)  { return isWhite(c) ? 0xF2F4F5F7 : 0xE6060D09; }
    public static int placeholder(Context c){ return isWhite(c) ? 0xFFE5E7EB : 0xFF102019; }
    public static int overlay(Context c)   { return isWhite(c) ? 0xCCF4F5F7 : 0xCC000000; }
    public static int barBg(Context c)     { return isWhite(c) ? 0xF2FFFFFF : 0xF2030805; }
}
