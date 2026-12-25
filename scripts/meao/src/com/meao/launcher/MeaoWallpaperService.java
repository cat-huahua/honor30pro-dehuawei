package com.meao.launcher;

import android.media.MediaPlayer;
import android.os.Environment;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Meao 猫猫动态壁纸：循环播放 /sdcard/Meao/videos/*.mp4（由 meao-wallpapers.py 自动生成）。 */
public class MeaoWallpaperService extends WallpaperService {
    @Override
    public Engine onCreateEngine() {
        return new MeaoEngine();
    }

    private class MeaoEngine extends Engine {
        private MediaPlayer player;
        private String current;

        private String findVideo() {
            File dir = new File(Environment.getExternalStorageDirectory(), "Meao/videos");
            File def = new File(dir, "meao_cat_loop.mp4");
            if (def.isFile()) return def.getAbsolutePath();
            File[] fs = dir.listFiles();
            if (fs == null) return null;
            List<String> names = new ArrayList<>();
            for (File f : fs) {
                String n = f.getName().toLowerCase();
                if (f.isFile() && (n.endsWith(".mp4") || n.endsWith(".webm"))) names.add(f.getAbsolutePath());
            }
            if (names.isEmpty()) return null;
            Collections.sort(names);
            return names.get(0);
        }

        private void startPlayback(SurfaceHolder holder) {
            String path = findVideo();
            if (path == null) return;
            if (player != null && path.equals(current)) {
                try {
                    if (!player.isPlaying()) player.start();
                } catch (Throwable ignored) { }
                return;
            }
            releasePlayer();
            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setDataSource(path);
                mp.setSurface(holder.getSurface());
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                try { mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING); } catch (Throwable ignored) { }
                mp.prepare();
                mp.start();
                player = mp;
                current = path;
            } catch (Throwable t) {
                try { mp.release(); } catch (Throwable ignored) { }
            }
        }

        private void releasePlayer() {
            if (player != null) {
                try { player.stop(); } catch (Throwable ignored) { }
                try { player.release(); } catch (Throwable ignored) { }
                player = null;
                current = null;
            }
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            startPlayback(holder);
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            if (player != null) {
                try { player.setSurface(holder.getSurface()); } catch (Throwable ignored) { }
            } else {
                startPlayback(holder);
            }
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            super.onVisibilityChanged(visible);
            if (player != null) {
                try {
                    if (visible) player.start(); else player.pause();
                } catch (Throwable ignored) { }
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            releasePlayer();
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            releasePlayer();
        }
    }
}
