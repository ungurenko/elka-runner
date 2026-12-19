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

    private static final int GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE;
    private static final int GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF;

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
        int id = upload(bmp, repeatX ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE,
                GLES20.GL_CLAMP_TO_EDGE, true);
        bmp.recycle();
        return id;
    }

    private static int upload(Bitmap bmp, int wrapS, int wrapT, boolean mipmap) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                mipmap ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrapS);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrapT);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        if (mipmap) {
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
            enableAnisotropy();
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        return t[0];
    }

    private static void enableAnisotropy() {
        try {
            String ext = GLES20.glGetString(GLES20.GL_EXTENSIONS);
            if (ext == null || !ext.contains("GL_EXT_texture_filter_anisotropic")) return;
            int[] max = new int[1];
            GLES20.glGetIntegerv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, max, 0);
            if (max[0] > 1) {
                GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                        Math.min(8f, (float) max[0]));
            }
        } catch (Exception ignored) { }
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
        int id = upload(bmp, GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_CLAMP_TO_EDGE, false);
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
        int id = upload(bmp, GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_CLAMP_TO_EDGE, false);
        bmp.recycle();
        return id;
    }

    /**
     * Seamless 128 px snow detail tile: R = soft albedo variation, G/B = micro-normal slopes,
     * A = sparse glints. Sampled in world XZ by the world shader.
     */
    static int makeSnowDetailTexture() {
        int s = 128;
        float[] h = new float[s * s];
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float u = x / (float) s, v = y / (float) s;
                h[y * s + x] = 0.55f * valueNoise(u, v, 8, 11)
                        + 0.30f * valueNoise(u, v, 16, 29)
                        + 0.15f * valueNoise(u, v, 32, 53);
            }
        }
        int[] px = new int[s * s];
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int xm = (x + s - 1) % s, xp = (x + 1) % s;
                int ym = (y + s - 1) % s, yp = (y + 1) % s;
                float hx = (h[y * s + xp] - h[y * s + xm]) * 5.0f;
                float hy = (h[yp * s + x] - h[ym * s + x]) * 5.0f;
                float r = clamp01(0.5f + (h[y * s + x] - 0.5f) * 2.2f);
                float g = clamp01(0.5f + hx);
                float b = clamp01(0.5f + hy);
                px[y * s + x] = 0xFF000000
                        | (Math.round(r * 255f) << 16)
                        | (Math.round(g * 255f) << 8)
                        | Math.round(b * 255f);
            }
        }
        Bitmap bmp = Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888);
        int id = upload(bmp, GLES20.GL_REPEAT, GLES20.GL_REPEAT, true);
        bmp.recycle();
        return id;
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    private static float valueNoise(float u, float v, int n, int seed) {
        float fx = u * n, fy = v * n;
        int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
        float tx = fx - ix, ty = fy - iy;
        tx = tx * tx * (3f - 2f * tx);
        ty = ty * ty * (3f - 2f * ty);
        float a = hash2(ix, iy, n, seed);
        float b = hash2(ix + 1, iy, n, seed);
        float c = hash2(ix, iy + 1, n, seed);
        float d = hash2(ix + 1, iy + 1, n, seed);
        return (a + (b - a) * tx) * (1f - ty) + (c + (d - c) * tx) * ty;
    }

    private static float hash2(int x, int y, int n, int seed) {
        x = ((x % n) + n) % n;
        y = ((y % n) + n) % n;
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h = h ^ (h >>> 16);
        return (h & 0xFFFFFF) / 16777215f;
    }
}
