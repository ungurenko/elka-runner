package com.ungurenko.elkarunner;

import android.opengl.Matrix;

import java.util.Random;

/** Builds static geometry: endless slope sections, big tree, side forest, panorama, garland lights. */
final class WorldBuilder {
    static final float SLOPE = 0.16f;
    static final float HALF_WIDTH = 15f;
    static final float SECTION_LEN = 160f;
    static final int SECTIONS = 5;
    static final float START_S = 12f;
    static final float TREE_X = 0f, TREE_S = 0f;
    static final float STAR_Y = 13.7f;

    private static final float SIDE_WIDTH = 30f;
    private static final float SIDE_RISE = 12f;
    private static final float BERM_H = 0.58f;

    // Non-uniform columns: 2 m in the play area, finer on the loose-snow edges, coarser to +/-60.
    private static final float[] X_COLS = {
            -60f, -48f, -38f, -30f, -24f, -20f, -17f, -16f,
            -15f, -14f, -13f, -12f, -11f, -10f, -8f, -6f, -4f, -2f, 0f,
            2f, 4f, 6f, 8f, 10f, 11f, 12f, 13f, 14f, 15f, 16f,
            17f, 20f, 24f, 30f, 38f, 48f, 60f
    };

    // Edge snowdrifts: {x, s, halfWidthX, halfWidthS, height}. Periodic in s with SECTION_LEN.
    private static final float[][] DRIFTS = makeDrifts();

    private WorldBuilder() {}

    private static float smoothstep(float e0, float e1, float x) {
        float t = (x - e0) / (e1 - e0);
        if (t < 0f) return 0f;
        if (t > 1f) return 1f;
        return t * t * (3f - 2f * t);
    }

    private static float[][] makeDrifts() {
        Random rnd = new Random(41);
        int perSide = 8;
        float[][] d = new float[perSide * 2][];
        int k = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < perSide; i++) {
                float s = (i + 0.5f) * (SECTION_LEN / perSide) + (rnd.nextFloat() - 0.5f) * 6f;
                float ax = 13.0f + rnd.nextFloat() * 1.9f;
                float sx = 1.0f + rnd.nextFloat() * 0.6f;
                float ss = 1.9f + rnd.nextFloat() * 1.0f;
                float h = 0.30f + rnd.nextFloat() * 0.28f;
                d[k++] = new float[]{side * ax, s, sx, ss, h};
            }
        }
        return d;
    }

    /** Absolute surface height at cross position x and path position s. */
    static float terrainH(float x, float s) {
        return -SLOPE * s + hills(x, s) + drifts(x, s) + sideRise(x) + edgeBerm(x);
    }

    // Small loose-snow drifts along the piste edges; the groomed centre stays perfectly flat.
    private static float drifts(float x, float s) {
        float sum = 0f;
        float half = SECTION_LEN * 0.5f;
        for (int i = 0; i < DRIFTS.length; i++) {
            float[] d = DRIFTS[i];
            float dx = (x - d[0]) / d[2];
            if (dx * dx >= 1f) continue;
            float ds = s - d[1];
            if (ds > half) ds -= SECTION_LEN;
            else if (ds < -half) ds += SECTION_LEN;
            ds /= d[3];
            float r2 = dx * dx + ds * ds;
            if (r2 < 1f) {
                float f = 1f - r2;
                sum += d[4] * f * f;
            }
        }
        return sum;
    }

    // Periodic in s with period SECTION_LEN, bounded by 0.55 m; faded out on the groomed piste.
    private static float hills(float x, float s) {
        float k = smoothstep(11.5f, 26.0f, Math.abs(x));
        if (k <= 0f) return 0f;
        double ph = 2.0 * Math.PI * s / SECTION_LEN;
        double tilt = 0.18 * Math.sin(x * 0.16) + 0.07 * Math.sin(x * 0.33);
        return k * (0.34f * (float) Math.sin(3.0 * ph + tilt)
                + 0.21f * (float) Math.sin(5.0 * ph - 0.8 * tilt));
    }

    // Side walls of the valley: rise up to 12 m at |x| = 45 and stay flat beyond.
    private static float sideRise(float x) {
        float t = Math.abs(x) - HALF_WIDTH;
        if (t <= 0f) return 0f;
        float u = Math.min(1f, t / SIDE_WIDTH);
        return u * u * SIDE_RISE;
    }

    // Snow berm along the play edge, zero inside gameplay bounds (|x| <= 14.4).
    private static float edgeBerm(float x) {
        float t = Math.abs(x);
        if (t <= 14.4f || t >= 17.0f) return 0f;
        if (t <= 15.8f) {
            float v = (t - 14.4f) / 1.4f;
            return BERM_H * (0.5f - 0.5f * (float) Math.cos(Math.PI * v));
        }
        float v = (t - 15.8f) / 1.2f;
        return BERM_H * (0.5f + 0.5f * (float) Math.cos(Math.PI * v));
    }

    private static void slopeColor(float x, float s, float[] c) {
        double ph = 2.0 * Math.PI * s / SECTION_LEN;
        float ax = Math.abs(x);
        float r, g, b;
        if (ax <= HALF_WIDTH) {
            // Groomed velvet piste: base #E5E8F2; loose snow is a touch whiter at the edges.
            float edge = smoothstep(10.5f, 14.4f, ax);
            float v = 0.985f + 0.015f * (float) Math.sin(x * 0.21f + 2.0 * ph);
            r = (0.898f + 0.030f * edge) * v;
            g = (0.910f + 0.026f * edge) * v;
            b = (0.949f + 0.036f * edge) * v;
        } else {
            // Natural snow and side slopes.
            float m = 0.95f + 0.05f * (float) Math.sin(ax * 0.33f - 5.0 * ph);
            r = 0.91f * m;
            g = 0.94f * m;
            b = 0.99f * m;
        }
        float berm = edgeBerm(x);
        if (berm > 0.05f && ax < 18f) {
            float t = Math.min(1f, berm / BERM_H) * 0.6f;
            r += (0.96f - r) * t;
            g += (0.98f - g) * t;
            b += (1.0f - b) * t;
        }
        c[0] = Math.min(1f, r);
        c[1] = Math.min(1f, g);
        c[2] = Math.min(1f, b);
    }

    /** One repeating slope section, s in [0, SECTION_LEN], forward = -Z. */
    static MeshBuilder buildSlope() {
        MeshBuilder b = new MeshBuilder();
        int rows = 81;
        float ds = SECTION_LEN / (rows - 1);
        int cols = X_COLS.length;
        float[] col = new float[3];
        float e = 0.25f;

        // Matte velvet snow: roughness ~0.82.
        b.gloss(0.18f);
        for (int i = 0; i < rows; i++) {
            float s = i * ds;
            for (int j = 0; j < cols; j++) {
                float x = X_COLS[j];
                float y = terrainH(x, s);
                float hx = (terrainH(x + e, s) - terrainH(x - e, s)) / (2f * e);
                float hs = (terrainH(x, s + e) - terrainH(x, s - e)) / (2f * e);
                float nx = -hx, ny = 1f, nz = hs;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= nl; ny /= nl; nz /= nl;
                slopeColor(x, s, col);
                b.vertex(x, y, -s, nx, ny, nz, col[0], col[1], col[2], 1f);
            }
        }
        for (int i = 0; i < rows - 1; i++) {
            for (int j = 0; j < cols - 1; j++) {
                int p00 = i * cols + j;
                int p01 = p00 + 1;
                int p10 = p00 + cols;
                int p11 = p10 + 1;
                b.quad(p00, p01, p11, p10);
            }
        }

        // Low winter forest on the side slopes (kept clear of section seams).
        b.gloss(0.06f);
        SideTree[] trees = sideTrees();
        for (int i = 0; i < trees.length; i++) {
            SideTree t = trees[i];
            fir(b, t.x, t.baseY, -t.s, t.h, t.widthK);
        }
        // Snow mounds near the valley sides.
        b.gloss(0.18f);
        Random rnd = new Random(37);
        for (int i = 0; i < 3; i++) {
            boolean left = (i % 2) == 0;
            float ax = 18f + rnd.nextFloat() * 10f;
            float x = left ? -ax : ax;
            float s = 14f + rnd.nextFloat() * (SECTION_LEN - 28f);
            float sx = 1.6f + rnd.nextFloat() * 1.8f;
            float y = terrainH(x, s) - 0.25f;
            b.sphere(x, y, -s, sx, 0.6f + rnd.nextFloat() * 0.45f, sx * 0.8f,
                    8, 5, 0.95f, 0.97f, 1.0f);
        }
        return b;
    }

    private static final class SideTree {
        float x, s, h, widthK, baseY;
    }

    private static SideTree[] sideTrees() {
        Random rnd = new Random(23);
        SideTree[] trees = new SideTree[16];
        for (int i = 0; i < trees.length; i++) {
            SideTree t = new SideTree();
            boolean left = (i % 2) == 0;
            float ax = 20f + rnd.nextFloat() * 32f;
            t.x = left ? -ax : ax;
            t.s = 8f + rnd.nextFloat() * (SECTION_LEN - 16f);
            t.h = 4.0f + rnd.nextFloat() * 3.0f;
            t.widthK = 0.32f + rnd.nextFloat() * 0.10f;
            t.baseY = terrainH(t.x, t.s) - 0.25f;
            trees[i] = t;
        }
        return trees;
    }

    private static final float[][] LIGHT_PALETTE = {
            {1.0f, 0.30f, 0.34f}, {1.0f, 0.80f, 0.24f}, {0.30f, 0.86f, 1.0f},
            {1.0f, 0.44f, 0.84f}, {0.48f, 0.95f, 0.46f}, {1.0f, 0.62f, 0.26f}
    };

    /** Garland beads wrapping the side-slope firs; positions in one section's world coordinates. */
    static float[][] buildSideLights() {
        SideTree[] trees = sideTrees();
        int perTree = 18;
        int n = trees.length * perTree;
        float[] pos = new float[n * 3];
        float[] col = new float[n * 4];
        int k = 0;
        for (int i = 0; i < trees.length; i++) {
            SideTree t = trees[i];
            for (int j = 0; j < perTree; j++) {
                float u = j / (float) (perTree - 1);
                float y = t.baseY + t.h * (0.26f + 0.62f * u);
                float rr = t.h * t.widthK * (0.96f - 0.72f * u);
                float a = u * 4.0f * (float) (Math.PI * 2) + i * 1.3f;
                pos[k * 3] = t.x + rr * (float) Math.cos(a);
                pos[k * 3 + 1] = y;
                pos[k * 3 + 2] = -t.s + rr * (float) Math.sin(a);
                float[] c = LIGHT_PALETTE[(k + i) % LIGHT_PALETTE.length];
                col[k * 4] = c[0]; col[k * 4 + 1] = c[1]; col[k * 4 + 2] = c[2];
                col[k * 4 + 3] = (k * 0.37f + i * 0.21f) % 1f;
                k++;
            }
        }
        return new float[][]{pos, col};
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
        b.gloss(0.05f);
        b.cylinder(0, 0.05f, 0, 1.35f, 1.0f, 2.6f, 10, 0.40f, 0.25f, 0.16f);

        // Five tiers, each with a snowy rim and a snowy tip.
        float[] snow = {0.93f, 0.96f, 1.0f};
        float[] dark = {0.045f, 0.28f, 0.18f};
        float[] mid = {0.07f, 0.42f, 0.26f};
        float[] tip = {0.88f, 0.94f, 1.0f};
        b.gloss(0.06f);
        for (int i = 0; i < 5; i++) {
            float baseY = 2.0f + i * 1.85f;
            float radius = 6.1f - i * 1.12f;
            float height = 3.45f;
            float[][] rings = {
                    {1.0f, 0f, snow[0], snow[1], snow[2], 0.18f},
                    {0.90f, 0.13f, dark[0], dark[1], dark[2], 0.06f},
                    {0.55f, 0.52f, mid[0], mid[1], mid[2], 0.06f},
                    {0.0f, 0.90f, tip[0], tip[1], tip[2], 0.18f}
            };
            b.coneRings(0, baseY, 0, radius, height, 22, rings);
        }

        // Golden star on top.
        b.gloss(0.88f);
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
        float baseY = terrainH(TREE_X + x, TREE_S - z) - terrainH(TREE_X, TREE_S);
        Matrix.translateM(m, 0, x, baseY + 0.10f, z);
        Matrix.rotateM(m, 0, yaw, 0, 1, 0);
        float br = Math.min(1f, body[0] * 1.12f + 0.04f);
        float bg = Math.min(1f, body[1] * 1.12f + 0.04f);
        float bb = Math.min(1f, body[2] * 1.12f + 0.04f);
        b.gloss(0.25f);
        b.box(m, 0, s * 0.5f, 0, s, s, s, body[0], body[1], body[2]);
        b.gloss(0.38f);
        b.box(m, 0, s * 1.02f, 0, s * 1.12f, s * 0.2f, s * 1.12f, br, bg, bb);
        b.gloss(0.62f);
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
        float[][] palette = LIGHT_PALETTE;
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
