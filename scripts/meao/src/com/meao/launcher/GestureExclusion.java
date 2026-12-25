package com.meao.launcher;

import android.graphics.Rect;
import android.os.Build;
import android.view.View;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** 通过 setSystemGestureExclusionRects 让 Meao 自绘三键栏区域不被华为系统手势（上滑回桌面/最近任务、边缘返回）抢走。 */
public class GestureExclusion {
    public static void apply(View v) {
        if (v == null || Build.VERSION.SDK_INT < 29) return;
        int w = v.getWidth(), h = v.getHeight();
        if (w <= 0 || h <= 0) return;
        try {
            float d = v.getResources().getDisplayMetrics().density;
            List<Rect> rects = new ArrayList<>();
            // 底部 72dp 全宽（自绘三键导航 + 上滑手势起点）
            rects.add(new Rect(0, (int) (h - 72 * d), w, h));
            // 左右各 32dp 边缘（避免边缘返回手势误触）
            rects.add(new Rect(0, 0, (int) (32 * d), h));
            rects.add(new Rect(w - (int) (32 * d), 0, w, h));
            Method m = View.class.getMethod("setSystemGestureExclusionRects", List.class);
            m.invoke(v, rects);
        } catch (Throwable ignored) { }
    }
}
