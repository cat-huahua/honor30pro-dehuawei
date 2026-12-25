package com.meao.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Meao 搜索页（仿 Apple 搜索）：搜索所有应用（包含隐藏/Secret 应用），按分类分组标注。 */
public class SearchActivity extends Activity {
    private EditText edit;
    private ListView list;
    private AppAdapter adapter;
    private final ArrayList<Entry> all = new ArrayList<>();
    private final ArrayList<Entry> filtered = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean alive = true;

    static class Entry {
        String label, pkg, cls, group;
        Intent intent;
        Bitmap icon;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            java.lang.reflect.Field f = lp.getClass().getField("layoutInDisplayCutoutMode");
            f.setInt(lp, 1);
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }

        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MeaoTheme.bg(this));

        // 顶部留出状态栏高度
        View spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(40 * d)));

        edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setHint("搜索应用 / Search apps");
        edit.setHintTextColor(MeaoTheme.sub(this));
        edit.setTextColor(MeaoTheme.text(this));
        edit.setTextSize(16);
        edit.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        edit.setPadding(Math.round(18 * d), 0, Math.round(18 * d), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(MeaoTheme.inputBg(this));
        bg.setCornerRadius(24 * d);
        bg.setStroke(Math.round(1.2f * d), MeaoTheme.accent(this) & 0x55FFFFFF);
        edit.setBackground(bg);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * d));
        elp.setMargins(Math.round(16 * d), Math.round(4 * d), Math.round(16 * d), Math.round(10 * d));
        root.addView(edit, elp);

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(0);
        list.setSelector(android.R.color.transparent);
        list.setBackgroundColor(MeaoTheme.bg(this));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(new NavBar.NavBarView(this, new NavBar.Callbacks() {
            @Override public void onBack() { finish(); }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        applyImmersive();

        adapter = new AppAdapter();
        list.setAdapter(adapter);
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter(s == null ? "" : s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });
        loadAppsAsync();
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

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override protected void onDestroy() { alive = false; super.onDestroy(); }

    private static String categoryOf(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        if (l.matches(".*(电话|拨号|联系人|信息|短信|邮件|qq|微信|telegram|whatsapp|signal|mail|messages|contacts|phone|sms).*")
                || p.matches(".*(fossify\\.phone|fossify\\.messages|fossify\\.contacts|mms|messaging|dialer|contacts|tencent\\.mm|wechat|telegram|whatsapp|signal|mail).*")) return "通讯";
        if (l.matches(".*(相机|相册|图库|照片|扫描|camera|photo|gallery|scanner).*") || p.matches(".*(camera|gallery|photos|scanner).*")) return "相机与照片";
        if (l.matches(".*(音乐|视频|阅读|听书|播放|music|video|read|book|audio|podcast|player|fm).*") || p.matches(".*(music|player|video|youku|iqiyi|bili|kugou|netease\\.music|podcast|audio).*")) return "媒体与阅读";
        if (l.matches(".*(学习|学校|课程|笔记|日历|时钟|文件|计算器|词典|arduino|office|wps|pdf|notes?|calendar|clock|file|manager|dictionary|school|class|quiz|kahoot|foxit|calculator).*")
                || p.matches(".*(arduino|office|wps|pdf|notes?|calendar|clock|file|manager|dictionary|quiz|kahoot|foxit|calculator).*")) return "学习与办公";
        if (l.matches(".*(浏览器|设置|网络|连接|工具|搜索|browser|settings|vpn|termux|fdroid|nethunter|connect|split|share|deepseek|ai).*")
                || p.matches(".*(browser|fennec|firefox|edge|chrome|quark|vpn|termux|fdroid|nethunter|settings|connect|split|share|deepseek).*")) return "网络与工具";
        return "其他 / 不常用";
    }

    private Bitmap loadIcon(Drawable src) {
        int size = 144;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Path p = new Path();
        p.addRoundRect(new RectF(6, 6, size - 6, size - 6), 32, 32, Path.Direction.CW);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFFF3EDE6);
        c.drawPath(p, fill);
        c.save(); c.clipPath(p);
        if (src != null) { try { src.setBounds(0, 0, size, size); src.draw(c); } catch (Throwable ignored) { } }
        c.restore();
        return bmp;
    }

    private void loadAppsAsync() {
        new Thread(new Runnable() {
            @Override public void run() {
                final ArrayList<Entry> loaded = new ArrayList<>();
                PackageManager pm = getPackageManager();
                Intent main = new Intent(Intent.ACTION_MAIN, null);
                main.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris;
                try { ris = pm.queryIntentActivities(main, 0); } catch (Throwable t) { ris = Collections.emptyList(); }
                HashMap<String, Boolean> seen = new HashMap<>();
                String own = getPackageName();
                for (ResolveInfo ri : ris) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    String cls = ri.activityInfo.name;
                    if (pkg == null || cls == null) continue;
                    if (pkg.equals(own)) {
                        if (!cls.endsWith("SettingsActivity")) continue;
                    } else {
                        if (pkg.startsWith("com.huawei.") || pkg.startsWith("com.honor.")
                                || pkg.equals("com.android.settings")
                                || pkg.equals("org.fossify.home")
                                || pkg.equals("app.lawnchair") || pkg.equals("com.gaurav.avnc")) continue;
                    }
                    if (seen.containsKey(pkg)) continue;
                    seen.put(pkg, true);
                    Entry e = new Entry();
                    e.pkg = pkg; e.cls = cls;
                    try { e.label = ri.loadLabel(pm).toString(); } catch (Throwable t) { e.label = pkg; }
                    e.group = categoryOf(pkg, e.label);
                    Intent li = new Intent(Intent.ACTION_MAIN);
                    li.addCategory(Intent.CATEGORY_LAUNCHER);
                    li.setComponent(new ComponentName(pkg, cls));
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    e.intent = li;
                    Drawable dr = null;
                    try { dr = ri.loadIcon(pm); } catch (Throwable ignored) { }
                    e.icon = loadIcon(dr);
                    loaded.add(e);
                }
                Collections.sort(loaded, new Comparator<Entry>() {
                    @Override public int compare(Entry a, Entry b) { return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label); }
                });
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        all.clear(); all.addAll(loaded);
                        filter(edit.getText() == null ? "" : edit.getText().toString());
                    }
                });
            }
        }).start();
    }

    private void filter(String q) {
        filtered.clear();
        String s = q == null ? "" : q.trim().toLowerCase(Locale.US);
        for (Entry e : all) {
            if (s.isEmpty() || e.label.toLowerCase(Locale.US).contains(s) || e.pkg.toLowerCase(Locale.US).contains(s)) filtered.add(e);
        }
        adapter.notifyDataSetChanged();
    }

    class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return filtered.size(); }
        @Override public Object getItem(int pos) { return filtered.get(pos); }
        @Override public long getItemId(int pos) { return pos; }
        @Override public View getView(int pos, View convertView, ViewGroup parent) {
            Holder h;
            if (convertView == null) {
                float d = getResources().getDisplayMetrics().density;
                LinearLayout row = new LinearLayout(SearchActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(16 * d), Math.round(6 * d), Math.round(16 * d), Math.round(6 * d));
                ImageView iv = new ImageView(SearchActivity.this);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d));
                ilp.setMarginEnd(Math.round(12 * d));
                row.addView(iv, ilp);
                LinearLayout col = new LinearLayout(SearchActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView tv = new TextView(SearchActivity.this);
                tv.setTextSize(16);
                tv.setTextColor(MeaoTheme.text(SearchActivity.this));
                tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                TextView sub = new TextView(SearchActivity.this);
                sub.setTextSize(11);
                sub.setTextColor(MeaoTheme.sub(SearchActivity.this));
                col.addView(tv);
                col.addView(sub);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                h = new Holder(); h.row = row; h.icon = iv; h.label = tv; h.sub = sub;
                row.setTag(h);
                convertView = row;
            } else {
                h = (Holder) convertView.getTag();
            }
            final Entry e = filtered.get(pos);
            h.icon.setImageBitmap(e.icon);
            h.label.setText(e.label);
            h.sub.setText(e.group);
            h.row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { startActivity(e.intent); } catch (Throwable ignored) { }
                }
            });
            return convertView;
        }
        class Holder { LinearLayout row; ImageView icon; TextView label; TextView sub; }
    }
}
