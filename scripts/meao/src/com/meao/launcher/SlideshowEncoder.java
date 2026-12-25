package com.meao.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/** 纯 Java + MediaCodec/EGL 把照片合成 MP4（Ken Burns 轻缩放 + 交叉淡入淡出）。 */
public class SlideshowEncoder {
    public interface Listener { void onProgress(int percent); }

    private static final int W = 720, H = 1280, FPS = 24;
    private static final float SEC_PER_PHOTO = 1.8f;
    private static final float FADE_SEC = 0.45f;
    private static final int MAX_PHOTOS = 12;

    private static final String VS =
            "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex;" +
            "void main(){ gl_Position = aPos; vTex = aTex; }";
    private static final String FS =
            "precision mediump float; varying vec2 vTex; uniform sampler2D uTex; uniform float uAlpha;" +
            "void main(){ vec4 c = texture2D(uTex, vTex); gl_FragColor = vec4(c.rgb * uAlpha, uAlpha); }";

    private static Bitmap coverBitmap(String path) {
        BitmapFactory.Options b = new BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, b);
        if (b.outWidth <= 0 || b.outHeight <= 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        int sample = 1;
        while ((b.outWidth / (sample * 2)) >= W && (b.outHeight / (sample * 2)) >= H) sample *= 2;
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src;
        try { src = BitmapFactory.decodeFile(path, o); } catch (Throwable t) { return null; }
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF000000);
        float scale = Math.max(W / (float) src.getWidth(), H / (float) src.getHeight());
        float dw = src.getWidth() * scale, dh = src.getHeight() * scale;
        float left = (W - dw) / 2f, top = (H - dh) / 2f;
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        c.drawBitmap(src, null, new Rect((int) left, (int) top, (int) (left + dw), (int) (top + dh)), p);
        if (src != out) src.recycle();
        return out;
    }

    private static int loadShader(int type, String src) {
        int sh = GLES20.glCreateShader(type);
        GLES20.glShaderSource(sh, src);
        GLES20.glCompileShader(sh);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(sh);
            GLES20.glDeleteShader(sh);
            throw new RuntimeException("shader: " + log);
        }
        return sh;
    }

    private static int makeProgram() {
        int vs = loadShader(GLES20.GL_VERTEX_SHADER, VS);
        int fs = loadShader(GLES20.GL_FRAGMENT_SHADER, FS);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("link: " + GLES20.glGetProgramInfoLog(p));
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        return p;
    }

    public static boolean generate(List<String> paths, String outPath, Listener listener) {
        if (paths == null || paths.isEmpty()) return false;
        if (paths.size() > MAX_PHOTOS) paths = new ArrayList<>(paths.subList(0, MAX_PHOTOS));
        List<Bitmap> bmps = new ArrayList<>();
        for (String p : paths) {
            Bitmap b = coverBitmap(p);
            if (b != null) bmps.add(b);
        }
        if (bmps.isEmpty()) return false;

        MediaCodec codec = null;
        MediaMuxer muxer = null;
        EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
        EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
        EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
        int[] textures = new int[2];
        int program = 0;
        boolean muxerStarted = false;
        int trackIndex = -1;
        try {
            File outFile = new File(outPath);
            File parent = outFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (outFile.exists()) outFile.delete();

            MediaFormat fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H);
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE, 3500000);
            fmt.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            android.view.Surface inputSurface = codec.createInputSurface();
            codec.start();

            muxer = new MediaMuxer(outPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            // EGL
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] ver = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, ver, 0, ver, 1)) throw new RuntimeException("eglInitialize");
            int[] cfgAttr = {
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    0x3142 /* EGL_RECORDABLE_ANDROID */, 1,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfig = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, cfgAttr, 0, configs, 0, 1, numConfig, 0) || numConfig[0] <= 0)
                throw new RuntimeException("eglChooseConfig");
            int[] ctxAttr = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0);
            if (eglContext == null || eglContext == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("eglCreateContext");
            int[] surfAttr = {EGL14.EGL_NONE};
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], inputSurface, surfAttr, 0);
            if (eglSurface == null || eglSurface == EGL14.EGL_NO_SURFACE) throw new RuntimeException("eglCreateWindowSurface");
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) throw new RuntimeException("eglMakeCurrent");

            program = makeProgram();
            int aPos = GLES20.glGetAttribLocation(program, "aPos");
            int aTex = GLES20.glGetAttribLocation(program, "aTex");
            int uTex = GLES20.glGetUniformLocation(program, "uTex");
            int uAlpha = GLES20.glGetUniformLocation(program, "uAlpha");
            GLES20.glUseProgram(program);
            GLES20.glViewport(0, 0, W, H);
            GLES20.glGenTextures(2, textures, 0);
            for (int i = 0; i < 2; i++) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i]);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            }
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            GLES20.glDisable(GLES20.GL_CULL_FACE);

            final FloatBuffer posBuf = ByteBuffer.allocateDirect(4 * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            final FloatBuffer texBuf = ByteBuffer.allocateDirect(4 * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            texBuf.put(new float[]{0, 0, 1, 0, 0, 1, 1, 1}).position(0);
            GLES20.glEnableVertexAttribArray(aTex);
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, texBuf);
            GLES20.glEnableVertexAttribArray(aPos);

            int totalFrames = (int) Math.ceil(bmps.size() * SEC_PER_PHOTO * FPS);
            int loadedA = -1, loadedB = -1;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (int frame = 0; frame < totalFrames; frame++) {
                float t = frame / (float) FPS;
                int idx = Math.min(bmps.size() - 1, (int) (t / SEC_PER_PHOTO));
                float local = t - idx * SEC_PER_PHOTO;
                float zoomA = 1.0f + 0.07f * (local / SEC_PER_PHOTO);
                boolean fading = idx + 1 < bmps.size() && local > (SEC_PER_PHOTO - FADE_SEC);
                float alpha = fading ? Math.min(1f, (local - (SEC_PER_PHOTO - FADE_SEC)) / FADE_SEC) : 0f;

                if (loadedA != idx) {
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmps.get(idx), 0);
                    loadedA = idx;
                }
                if (fading && loadedB != idx + 1) {
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1]);
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmps.get(idx + 1), 0);
                    loadedB = idx + 1;
                }

                GLES20.glClearColor(0f, 0f, 0f, 1f);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glUniform1i(uTex, 0);

                // base photo
                float s = 1f / zoomA;
                posBuf.put(new float[]{-s, -s, s, -s, -s, s, s, s}).position(0);
                GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
                GLES20.glDisable(GLES20.GL_BLEND);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
                GLES20.glUniform1f(uAlpha, 1f);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

                // fade in next
                if (fading && alpha > 0f) {
                    GLES20.glEnable(GLES20.GL_BLEND);
                    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1]);
                    GLES20.glUniform1f(uAlpha, alpha);
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                    GLES20.glDisable(GLES20.GL_BLEND);
                }

                EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, (long) frame * 1000000000L / FPS);
                if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) throw new RuntimeException("eglSwapBuffers");

                // drain encoder
                while (true) {
                    int outIdx = codec.dequeueOutputBuffer(info, 0);
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) break;
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        trackIndex = muxer.addTrack(codec.getOutputFormat());
                        muxer.start();
                        muxerStarted = true;
                    } else if (outIdx >= 0) {
                        ByteBuffer buf = codec.getOutputBuffer(outIdx);
                        if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                        if (info.size != 0 && muxerStarted) {
                            buf.position(info.offset);
                            buf.limit(info.offset + info.size);
                            muxer.writeSampleData(trackIndex, buf, info);
                        }
                        codec.releaseOutputBuffer(outIdx, false);
                    }
                }
                if (listener != null && (frame % 6) == 0) listener.onProgress(frame * 100 / totalFrames);
            }

            codec.signalEndOfInputStream();
            while (true) {
                int outIdx = codec.dequeueOutputBuffer(info, 10000);
                if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    // try once more
                    outIdx = codec.dequeueOutputBuffer(info, 10000);
                }
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.getOutputFormat());
                        muxer.start();
                        muxerStarted = true;
                    }
                } else if (outIdx >= 0) {
                    ByteBuffer buf = codec.getOutputBuffer(outIdx);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size != 0 && muxerStarted) {
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        muxer.writeSampleData(trackIndex, buf, info);
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    break;
                }
            }
            if (listener != null) listener.onProgress(100);
            return outFile.exists() && outFile.length() > 1000;
        } catch (Throwable t) {
            android.util.Log.e("MeaoEncoder", "generate failed", t);
            return false;
        } finally {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Throwable ignored) { }
            try { if (muxer != null) { if (muxerStarted) muxer.stop(); muxer.release(); } } catch (Throwable ignored) { }
            try { if (eglDisplay != EGL14.EGL_NO_DISPLAY) { EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(eglDisplay, eglSurface); EGL14.eglDestroyContext(eglDisplay, eglContext); EGL14.eglTerminate(eglDisplay); } } catch (Throwable ignored) { }
            for (Bitmap b : bmps) { try { b.recycle(); } catch (Throwable ignored) { } }
        }
    }
}
