package com.meao.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import java.lang.reflect.Field;

public class MainActivity extends Activity {
    private HomeView homeView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            Field f = lp.getClass().getField("layoutInDisplayCutoutMode");
            f.setInt(lp, 1); // SHORT_EDGES
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
        homeView = new HomeView(this);
        setContentView(homeView);
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (homeView != null) {
            if (intent != null && intent.getBooleanExtra("open_library", false)) {
                homeView.openLibrary();
                intent.removeExtra("open_library");
            } else {
                homeView.closeFolder();
            }
        }
    }

    private void applyImmersive() {
        // 宿主状态栏/导航栏都隐藏；Meao 自绘顶部 iOS 状态栏 + 底部正常 Android 三键导航栏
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
        if (hasFocus) applyImmersive();
    }

    @Override
    public void onBackPressed() {
        // 留在 Meao 主屏，不退出桌面
    }
}
