package com.ungurenko.elkarunner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.util.Log;

import java.io.InputStream;

final class Texture {
    private static final String TAG = "Elka";
    static final float[] skyColor = {0.20f, 0.25f, 0.55f};

    private Texture() {}

    static int load(Context ctx, String assetPath, boolean repeatX, boolean panorama) {
        Bitmap bmp = null;
        try (InputStream is = ctx.getAssets().open(assetPath)) {
            bmp = BitmapFactory.decodeStream(is);
        } catch (Exception e) {
            Log.w(TAG, "texture asset missing: " + assetPath);
        }
        if (bmp == null) {
            bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0xFF2B3A7A);
        }
        if (panorama) {
            // Average a strip near the top of the panorama and use it as the clear colour.
            try {
                int w = bmp.getWidth(), h = bmp.getHeight();
                long r = 0, g = 0, b = 0;
                int n = 0;
                for (int y = 0; y < Math.max(2, h / 48); y += Math.max(1, h / 96)) {
                    for (int x = 0; x < w; x += Math.max(1, w / 32)) {
                        int c = bmp.getPixel(x, y);
                        r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++;
                    }
                }
                if (n > 0) {
                    skyColor[0] = r / (255f * n);
                    skyColor[1] = g / (255f * n);
                    skyColor[2] = b / (255f * n);
                }
            } catch (Exception ignored) { }
        }
        // Fit within GL max texture size if needed.
        try {
            int[] max = new int[1];
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, max, 0);
            int limit = max[0] > 0 ? max[0] : 2048;
            int w = bmp.getWidth(), h = bmp.getHeight();
            if (w > limit || h > limit) {
                float k = Math.min(limit / (float) w, limit / (float) h);
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
                if (scaled != bmp) { bmp.recycle(); bmp = scaled; }
            }
        } catch (Exception ignored) { }
        int id = upload(bmp, repeatX ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE);
        bmp.recycle();
        return id;
    }

    private static int upload(Bitmap bmp, int wrap) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        return t[0];
    }

    static int makePointTexture() {
        int s = 32;
        int[] px = new int[s * s];
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float dx = (x + 0.5f) / s * 2f - 1f, dy = (y + 0.5f) / s * 2f - 1f;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, 1f - d);
                a = (float) Math.pow(a, 1.3);
                px[y * s + x] = (Math.round(a * 255f) << 24) | 0xFFFFFF;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888);
        int id = upload(bmp, GLES20.GL_CLAMP_TO_EDGE);
        bmp.recycle();
        return id;
    }

    static int makeGlowTexture() {
        int s = 64;
        int[] px = new int[s * s];
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float dx = (x + 0.5f) / s * 2f - 1f, dy = (y + 0.5f) / s * 2f - 1f;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, 1f - d);
                a = a * a;
                px[y * s + x] = (Math.round(a * 255f) << 24) | 0xFFFFFF;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888);
        int id = upload(bmp, GLES20.GL_CLAMP_TO_EDGE);
        bmp.recycle();
        return id;
    }
}
