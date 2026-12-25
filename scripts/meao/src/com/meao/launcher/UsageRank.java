package com.meao.launcher;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 应用使用频率排行（UsageStats：前台启动次数为主，前台时长为辅）。 */
public class UsageRank {
    public static class Rank {
        public String pkg;
        public int launches;
        public long fgMs;
    }

    public static ArrayList<Rank> rank(Context ctx, int days) {
        HashMap<String, Integer> counts = new HashMap<>();
        HashMap<String, Long> times = new HashMap<>();
        try {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm != null) {
                long now = System.currentTimeMillis();
                long start = now - days * 24L * 3600L * 1000L;
                try {
                    UsageEvents ev = usm.queryEvents(start, now);
                    if (ev != null) {
                        UsageEvents.Event e = new UsageEvents.Event();
                        while (ev.hasNextEvent()) {
                            if (!ev.getNextEvent(e)) break;
                            if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                                String p = e.getPackageName();
                                if (p == null) continue;
                                Integer c = counts.get(p);
                                counts.put(p, c == null ? 1 : c + 1);
                            }
                        }
                    }
                } catch (Throwable ignored) { }
                try {
                    List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now);
                    if (stats != null) {
                        for (UsageStats s : stats) {
                            if (s == null || s.getPackageName() == null) continue;
                            long t = s.getTotalTimeInForeground();
                            if (t <= 0) continue;
                            Long cur = times.get(s.getPackageName());
                            times.put(s.getPackageName(), cur == null ? t : cur + t);
                        }
                    }
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        HashMap<String, Rank> all = new HashMap<>();
        for (Map.Entry<String, Integer> en : counts.entrySet()) {
            Rank r = new Rank(); r.pkg = en.getKey(); r.launches = en.getValue(); all.put(r.pkg, r);
        }
        for (Map.Entry<String, Long> en : times.entrySet()) {
            Rank r = all.get(en.getKey());
            if (r == null) { r = new Rank(); r.pkg = en.getKey(); all.put(r.pkg, r); }
            r.fgMs = en.getValue();
        }
        ArrayList<Rank> out = new ArrayList<>(all.values());
        Collections.sort(out, new Comparator<Rank>() {
            @Override public int compare(Rank a, Rank b) {
                if (a.launches != b.launches) return Integer.compare(b.launches, a.launches);
                return Long.compare(b.fgMs, a.fgMs);
            }
        });
        return out;
    }
}
