package com.ungurenko.elkarunner;

import android.opengl.Matrix;

import java.util.Random;

/** Builds all static geometry: ground, track, Christmas tree, forest, sky panorama, garland lights. */
final class WorldBuilder {
    static final float[] LANE_R = {15.0f, 18.0f, 21.0f};
    static final float TRACK_MID = 18.0f;
    static final float TRACK_IN = 13.6f;
    static final float TRACK_OUT = 22.4f;
    static final float STAR_Y = 13.7f;

    private WorldBuilder() {}

    interface HeightFn { float h(float r, float a); }
    interface ColorFn { void color(float r, float a, float h, float[] out); }

    static float groundH(float r, float a) {
        float t = Math.max(0f, r - 23.6f);
        float ramp = Math.min(1f, t / 70f);
        float base = ramp * ramp * 8.5f;
        float waves = (float) (Math.sin(r * 0.16 + a * 2.0) * 1.5 + Math.sin(a * 5.0 + r * 0.07) * 1.2) * Math.min(1f, t / 18f);
        float details = (float) (Math.sin(a * 11.0 + r * 0.3) * 0.35) * Math.min(1f, t / 10f);
        return base + waves + details;
    }

    private static void polarGrid(MeshBuilder b, float[] radii, int segs, HeightFn hf, ColorFn cf) {
        int rows = radii.length;
        int base = b.vertexCount();
        float[] c = new float[3];
        for (int k = 0; k < rows; k++) {
            float r = radii[k];
            for (int i = 0; i <= segs; i++) {
                float a = (float) (Math.PI * 2 * i / segs);
                float sa = (float) Math.sin(a), ca = (float) Math.cos(a);
                float h = hf.h(r, a);
                float nx = 0, ny = 1, nz = 0;
                if (r > 0.05f) {
                    float dr = Math.max(0.06f, r * 0.015f + 0.06f);
                    float da = 0.02f;
                    float hrP = hf.h(r + dr, a), hrM = hf.h(Math.max(0.0001f, r - dr), a);
                    float haP = hf.h(r, a + da), haM = hf.h(r, a - da);
                    float drx = sa, dry = (hrP - hrM) / (2f * dr), drz = ca;
                    float dax = r * ca, day = (haP - haM) / (2f * da), daz = -r * sa;
                    nx = dry * daz - drz * day;
                    ny = drz * dax - drx * daz;
                    nz = drx * day - dry * dax;
                    float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (nl < 1e-6f) { nx = 0; ny = 1; nz = 0; } else { nx /= nl; ny /= nl; nz /= nl; }
                    if (ny < 0) { nx = -nx; ny = -ny; nz = -nz; }
                }
                cf.color(r, a, h, c);
                b.vertex(r * sa, h, r * ca, nx, ny, nz, c[0], c[1], c[2], 1f);
            }
        }
        for (int k = 0; k < rows - 1; k++) {
            for (int i = 0; i < segs; i++) {
                int p0 = base + k * (segs + 1) + i;
                int p1 = p0 + 1;
                int p2 = p0 + segs + 1;
                int p3 = p2 + 1;
                b.quad(p0, p1, p3, p2);
            }
        }
    }

    static MeshBuilder buildGround() {
        MeshBuilder b = new MeshBuilder();

        // Outer snow field.
        float[] outerR = {23.6f, 25f, 27f, 30f, 34f, 39f, 45f, 53f, 63f, 76f, 92f, 112f, 136f, 168f};
        polarGrid(b, outerR, 88,
                (r, a) -> groundH(r, a),
                (r, a, h, c) -> {
                    float m = 0.95f + 0.05f * (float) Math.sin(a * 7f + r * 0.4f);
                    c[0] = 0.93f * m; c[1] = 0.95f * m; c[2] = 1.0f * m;
                });

        // Inner snow field around the tree.
        float[] innerR = {0f, 1.2f, 2.8f, 4.6f, 6.4f, 8.2f, 9.8f, 11.2f, 12.55f};
        polarGrid(b, innerR, 44,
                (r, a) -> 0.10f + 0.10f * (float) Math.sin(a * 3f + r * 0.9f) * Math.max(0f, 1f - r / 12.6f),
                (r, a, h, c) -> {
                    float m = 0.96f + 0.04f * (float) Math.sin(a * 5f + r * 0.7f);
                    c[0] = 0.94f * m; c[1] = 0.96f * m; c[2] = 1.0f * m;
                });

        // Track ring: packed snow with ice lane stripes.
        float[] trackR = {13.6f, 14.2f, 15.0f, 15.8f, 16.1f, 16.40f, 16.50f, 16.60f, 16.9f, 17.2f,
                18.0f, 18.8f, 19.1f, 19.40f, 19.50f, 19.60f, 19.9f, 20.2f, 21.0f, 21.8f, 22.4f};
        polarGrid(b, trackR, 144,
                (r, a) -> 0.02f,
                (r, a, h, c) -> {
                    float cr, cg, cb;
                    boolean stripe = Math.abs(r - 16.5f) < 0.061f || Math.abs(r - 19.5f) < 0.061f;
                    boolean nearStripe = Math.abs(r - 16.5f) < 0.27f || Math.abs(r - 19.5f) < 0.27f;
                    if (stripe) { cr = 0.56f; cg = 0.72f; cb = 0.97f; }
                    else if (nearStripe) { cr = 0.80f; cg = 0.87f; cb = 0.99f; }
                    else { cr = 0.89f; cg = 0.94f; cb = 1.0f; }
                    if (r < 13.95f || r > 22.05f) { cr = 0.84f; cg = 0.89f; cb = 0.99f; }
                    float streak = 0.975f + 0.025f * (float) Math.sin(a * 26f + r * 1.9f);
                    c[0] = cr * streak; c[1] = cg * streak; c[2] = cb * streak;
                });

        // Snow berms on both track edges.
        float[] inBermR = {12.55f, 12.72f, 12.92f, 13.14f, 13.38f, 13.6f};
        float[] inBermH = {0.02f, 0.34f, 0.58f, 0.40f, 0.16f, 0.02f};
        polarGrid(b, inBermR, 110,
                (r, a) -> lerpTable(inBermR, inBermH, r),
                (r, a, h, c) -> {
                    float t = Math.min(1f, h / 0.58f);
                    c[0] = 0.86f + 0.14f * t; c[1] = 0.91f + 0.09f * t; c[2] = 0.99f + 0.01f * t;
                });
        float[] outBermR = {22.4f, 22.62f, 22.84f, 23.08f, 23.34f, 23.6f};
        float[] outBermH = {0.02f, 0.30f, 0.54f, 0.40f, 0.16f, 0.0f};
        polarGrid(b, outBermR, 110,
                (r, a) -> lerpTable(outBermR, outBermH, r),
                (r, a, h, c) -> {
                    float t = Math.min(1f, h / 0.54f);
                    c[0] = 0.86f + 0.14f * t; c[1] = 0.91f + 0.09f * t; c[2] = 0.99f + 0.01f * t;
                });

        return b;
    }

    private static float lerpTable(float[] xs, float[] ys, float x) {
        for (int i = 0; i < xs.length - 1; i++) {
            if (x <= xs[i + 1]) {
                float t = (x - xs[i]) / (xs[i + 1] - xs[i]);
                t = Math.max(0f, Math.min(1f, t));
                return ys[i] + (ys[i + 1] - ys[i]) * t;
            }
        }
        return ys[ys.length - 1];
    }

    static float treeRadiusAt(float y) {
        float best = 0.55f;
        for (int i = 0; i < 5; i++) {
            float by = 2.0f + i * 1.85f, r = 6.1f - i * 1.12f, h = 3.45f;
            float t = (y - by) / h;
            if (t >= 0f && t <= 1f) best = Math.max(best, r * (1f - t));
        }
        return best;
    }

    static MeshBuilder buildTree() {
        MeshBuilder b = new MeshBuilder();
        // Trunk
        b.cylinder(0, 0.05f, 0, 1.35f, 1.0f, 2.6f, 10, 0.40f, 0.25f, 0.16f);

        // Five tiers, each with a snowy rim and a snowy tip.
        float[] snow = {0.93f, 0.96f, 1.0f};
        float[] dark = {0.045f, 0.28f, 0.18f};
        float[] mid = {0.07f, 0.42f, 0.26f};
        float[] tip = {0.88f, 0.94f, 1.0f};
        for (int i = 0; i < 5; i++) {
            float baseY = 2.0f + i * 1.85f;
            float radius = 6.1f - i * 1.12f;
            float height = 3.45f;
            float[][] rings = {
                    {1.0f, 0f, snow[0], snow[1], snow[2]},
                    {0.90f, 0.13f, dark[0], dark[1], dark[2]},
                    {0.55f, 0.52f, mid[0], mid[1], mid[2]},
                    {0.0f, 0.90f, tip[0], tip[1], tip[2]}
            };
            b.coneRings(0, baseY, 0, radius, height, 22, rings);
        }

        // Golden star on top.
        b.star(0, STAR_Y, 0, 1.25f, 0.52f, 0.36f, 1.0f, 0.83f, 0.24f);

        // Gift boxes around the base.
        Random rnd = new Random(5);
        float[][] bodies = {
                {0.89f, 0.22f, 0.31f}, {0.10f, 0.60f, 0.66f}, {0.48f, 0.30f, 0.78f},
                {0.94f, 0.40f, 0.60f}, {0.96f, 0.55f, 0.16f}, {0.16f, 0.68f, 0.45f}
        };
        float[][] ribbons = {
                {1.0f, 0.82f, 0.30f}, {0.97f, 0.97f, 1.0f}, {1.0f, 0.84f, 0.36f},
                {0.98f, 0.96f, 1.0f}, {1.0f, 0.88f, 0.45f}, {1.0f, 0.82f, 0.30f}
        };
        for (int i = 0; i < 10; i++) {
            float a = (float) (i * Math.PI * 2 / 10 + rnd.nextFloat() * 0.35f);
            float r = 8.2f + rnd.nextFloat() * 2.2f;
            float s = 1.15f + rnd.nextFloat() * 0.8f;
            int ci = i % bodies.length;
            gift(b, r * (float) Math.sin(a), r * (float) Math.cos(a), s, rnd.nextFloat() * 360f,
                    bodies[ci], ribbons[ci]);
        }
        return b;
    }

    private static void gift(MeshBuilder b, float x, float z, float s, float yaw,
                             float[] body, float[] ribbon) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, x, 0.10f, z);
        Matrix.rotateM(m, 0, yaw, 0, 1, 0);
        float br = Math.min(1f, body[0] * 1.12f + 0.04f);
        float bg = Math.min(1f, body[1] * 1.12f + 0.04f);
        float bb = Math.min(1f, body[2] * 1.12f + 0.04f);
        b.box(m, 0, s * 0.5f, 0, s, s, s, body[0], body[1], body[2]);
        b.box(m, 0, s * 1.02f, 0, s * 1.12f, s * 0.2f, s * 1.12f, br, bg, bb);
        b.box(m, 0, s * 0.54f, 0, s * 1.13f, s * 1.06f, s * 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(m, 0, s * 0.54f, 0, s * 0.2f, s * 1.06f, s * 1.13f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(m, s * 0.2f, s * 1.2f, 0, s * 0.34f, s * 0.15f, s * 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(m, -s * 0.2f, s * 1.2f, 0, s * 0.34f, s * 0.15f, s * 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(m, 0, s * 1.19f, 0, s * 0.16f, s * 0.16f, s * 0.3f, ribbon[0], ribbon[1], ribbon[2]);
    }

    /** Garland bead spiral around the tree: returns {positions, colours(phase in alpha)}. */
    static float[][] buildLights() {
        int n = 340;
        float[] pos = new float[n * 3];
        float[] col = new float[n * 4];
        float[][] palette = {
                {1.0f, 0.30f, 0.34f}, {1.0f, 0.80f, 0.24f}, {0.30f, 0.86f, 1.0f},
                {1.0f, 0.44f, 0.84f}, {0.48f, 0.95f, 0.46f}, {1.0f, 0.62f, 0.26f}
        };
        for (int k = 0; k < n; k++) {
            float t = k / (float) (n - 1);
            float y = 2.9f + 9.5f * t;
            float a = t * 7.5f * (float) (Math.PI * 2);
            float r = treeRadiusAt(y) * 1.02f + 0.14f;
            pos[k * 3] = r * (float) Math.sin(a);
            pos[k * 3 + 1] = y;
            pos[k * 3 + 2] = r * (float) Math.cos(a);
            float[] c = palette[k % palette.length];
            col[k * 4] = c[0]; col[k * 4 + 1] = c[1]; col[k * 4 + 2] = c[2];
            col[k * 4 + 3] = (k * 0.37f) % 1f;
        }
        return new float[][]{pos, col};
    }

    static MeshBuilder buildForest() {
        MeshBuilder b = new MeshBuilder();
        Random rnd = new Random(11);
        for (int i = 0; i < 48; i++) {
            float a = (float) (rnd.nextDouble() * Math.PI * 2);
            float r = 33.5f + (float) Math.pow(rnd.nextDouble(), 1.25) * 27f;
            float h = 5.0f + rnd.nextFloat() * 4.6f;
            float y = groundH(r, a) - 0.2f;
            fir(b, r * (float) Math.sin(a), y, r * (float) Math.cos(a), h, 0.36f + rnd.nextFloat() * 0.08f);
        }
        // Soft snow mounds outside the track.
        for (int i = 0; i < 9; i++) {
            float a = (float) (rnd.nextDouble() * Math.PI * 2);
            float r = 25.2f + rnd.nextFloat() * 4.2f;
            float sx = 1.6f + rnd.nextFloat() * 1.8f;
            b.sphere(r * (float) Math.sin(a), groundH(r, a) - 0.2f, r * (float) Math.cos(a),
                    sx, 0.6f + rnd.nextFloat() * 0.45f, sx * 0.8f, 8, 5, 0.95f, 0.97f, 1.0f);
        }
        return b;
    }

    private static void fir(MeshBuilder b, float x, float y, float z, float h, float widthK) {
        float trunkH = h * 0.2f;
        b.cylinder(x, y, z, h * 0.045f, h * 0.035f, trunkH + 0.35f, 6, 0.33f, 0.21f, 0.15f);
        float[][] rings = {
                {1f, 0f, 0.06f, 0.25f, 0.20f},
                {0.55f, 0.5f, 0.09f, 0.35f, 0.25f},
                {0f, 1f, 0.88f, 0.93f, 1.0f}
        };
        for (int t = 0; t < 3; t++) {
            float baseY = y + trunkH * 0.7f + h * 0.17f * t;
            float radius = h * widthK * (1f - t * 0.24f);
            float tierH = h * 0.48f * (1f - t * 0.12f);
            b.coneRings(x, baseY, z, radius, tierH, 7, rings);
        }
    }

    static TexMesh buildPanorama() {
        float R = 175f;
        int segs = 72, rings = 16;
        float elevMin = -12f, elevMax = 88f;
        int vc = (rings + 1) * (segs + 1);
        float[] pos = new float[vc * 3];
        float[] uv = new float[vc * 2];
        for (int j = 0; j <= rings; j++) {
            float elev = elevMin + (elevMax - elevMin) * j / rings;
            double e = Math.toRadians(elev);
            float ce = (float) Math.cos(e), se = (float) Math.sin(e);
            for (int i = 0; i <= segs; i++) {
                double a = Math.PI * 2 * i / segs;
                int k = j * (segs + 1) + i;
                pos[k * 3] = R * ce * (float) Math.sin(a);
                pos[k * 3 + 1] = R * se;
                pos[k * 3 + 2] = R * ce * (float) Math.cos(a);
                uv[k * 2] = i / (float) segs;
                uv[k * 2 + 1] = (90f - elev) / 180f + 0.12f;
            }
        }
        short[] idx = new short[rings * segs * 6];
        int n = 0;
        for (int j = 0; j < rings; j++) {
            for (int i = 0; i < segs; i++) {
                int a = j * (segs + 1) + i;
                int b2 = a + 1;
                int c = a + segs + 1;
                int d = c + 1;
                idx[n++] = (short) a; idx[n++] = (short) c; idx[n++] = (short) b2;
                idx[n++] = (short) b2; idx[n++] = (short) c; idx[n++] = (short) d;
            }
        }
        return new TexMesh(pos, pos.length, uv, uv.length, idx, n);
    }
}
