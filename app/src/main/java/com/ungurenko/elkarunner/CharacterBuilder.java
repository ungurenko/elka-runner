package com.ungurenko.elkarunner;

import android.opengl.Matrix;

/** Procedural low-poly hero on a snowboard and the obstacle models. */
final class CharacterBuilder {
    private CharacterBuilder() {}

    /**
     * Snowboarder in local space: board nose along +Z, up +Y, chest faces +X (inward on the track).
     * Built from chunky primitives, ~2.5 units tall, board 2.8 long.
     */
    static MeshBuilder buildRunner() {
        MeshBuilder b = new MeshBuilder();
        float[] jacket = {1.0f, 0.47f, 0.17f};
        float[] jacketDark = {0.86f, 0.36f, 0.11f};
        float[] pants = {0.17f, 0.23f, 0.42f};
        float[] boots = {0.16f, 0.17f, 0.22f};
        float[] board = {0.08f, 0.76f, 0.80f};
        float[] boardTip = {1.0f, 0.82f, 0.25f};
        float[] yellow = {1.0f, 0.84f, 0.30f};
        float[] red = {0.90f, 0.22f, 0.28f};
        float[] white = {0.96f, 0.96f, 0.98f};
        float[] skin = {0.95f, 0.74f, 0.58f};
        float[] dark = {0.12f, 0.13f, 0.18f};
        float[] cyan = {0.50f, 0.92f, 1.0f};

        // ---- Snowboard: centre + upturned nose and tail ----
        b.gloss(0.78f);
        b.box(0, 0.055f, 0, 0.46f, 0.09f, 1.7f, board[0], board[1], board[2]);
        b.gloss(0.84f);
        b.box(0, 0.063f, 0, 0.12f, 0.095f, 1.62f, yellow[0], yellow[1], yellow[2]);
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, 0, 0.17f, 1.06f);
        Matrix.rotateM(m, 0, -17f, 1, 0, 0);
        b.box(m, 0, 0, 0, 0.40f, 0.085f, 0.52f, boardTip[0], boardTip[1], boardTip[2]);
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, 0, 0.17f, -1.06f);
        Matrix.rotateM(m, 0, 17f, 1, 0, 0);
        b.box(m, 0, 0, 0, 0.40f, 0.085f, 0.52f, boardTip[0], boardTip[1], boardTip[2]);

        // ---- Boots and bindings ----
        b.gloss(0.18f);
        for (int side = -1; side <= 1; side += 2) {
            float bz = side * 0.44f;
            b.box(0.02f, 0.24f, bz, 0.36f, 0.22f, 0.32f, boots[0], boots[1], boots[2]);
            b.box(-0.15f, 0.37f, bz, 0.08f, 0.30f, 0.30f, dark[0], dark[1], dark[2]);
        }

        // ---- Legs: bent knees toward +X ----
        // rear leg (z = -0.42), front leg (z = +0.42)
        b.gloss(0.10f);
        b.beam(-0.02f, 1.02f, -0.38f, 0.18f, 0.74f, -0.42f, 0.26f, 0.26f, pants[0], pants[1], pants[2]);
        b.beam(0.18f, 0.74f, -0.42f, 0.05f, 0.36f, -0.44f, 0.22f, 0.22f, pants[0], pants[1], pants[2]);
        b.beam(-0.02f, 1.02f, 0.38f, 0.20f, 0.74f, 0.42f, 0.26f, 0.26f, pants[0], pants[1], pants[2]);
        b.beam(0.20f, 0.74f, 0.42f, 0.05f, 0.36f, 0.44f, 0.22f, 0.22f, pants[0], pants[1], pants[2]);
        // pelvis bridging legs
        b.box(-0.03f, 1.02f, 0, 0.42f, 0.26f, 0.76f, pants[0], pants[1], pants[2]);

        // ---- Torso: puffy jacket leaning forward ----
        b.gloss(0.12f);
        b.beam(-0.01f, 1.08f, 0, 0.13f, 1.66f, 0, 0.46f, 0.64f, jacket[0], jacket[1], jacket[2]);
        b.box(0.13f, 1.66f, 0, 0.46f, 0.28f, 0.72f, jacket[0], jacket[1], jacket[2]);
        // zipper stripe on chest (+X)
        b.gloss(0.70f);
        b.box(0.37f, 1.38f, 0, 0.03f, 0.62f, 0.10f, yellow[0], yellow[1], yellow[2]);
        // back panel + hood
        b.gloss(0.10f);
        b.box(-0.12f, 1.60f, 0, 0.18f, 0.30f, 0.44f, jacketDark[0], jacketDark[1], jacketDark[2]);

        // ---- Arms thrown out for balance ----
        // front arm (+Z)
        b.gloss(0.12f);
        b.beam(0.11f, 1.66f, 0.32f, 0.18f, 1.52f, 0.62f, 0.21f, 0.21f, jacket[0], jacket[1], jacket[2]);
        b.beam(0.18f, 1.52f, 0.62f, 0.24f, 1.70f, 0.88f, 0.19f, 0.19f, jacket[0], jacket[1], jacket[2]);
        b.gloss(0.18f);
        b.box(0.25f, 1.74f, 0.93f, 0.22f, 0.20f, 0.22f, dark[0], dark[1], dark[2]);
        // back arm (-Z)
        b.gloss(0.12f);
        b.beam(0.11f, 1.66f, -0.32f, 0.04f, 1.50f, -0.62f, 0.21f, 0.21f, jacket[0], jacket[1], jacket[2]);
        b.beam(0.04f, 1.50f, -0.62f, 0.0f, 1.68f, -0.88f, 0.19f, 0.19f, jacket[0], jacket[1], jacket[2]);
        b.gloss(0.18f);
        b.box(-0.01f, 1.72f, -0.93f, 0.22f, 0.20f, 0.22f, dark[0], dark[1], dark[2]);

        // ---- Scarf streaming behind ----
        b.gloss(0.08f);
        b.box(0.12f, 1.82f, 0, 0.34f, 0.11f, 0.46f, yellow[0], yellow[1], yellow[2]);
        b.beam(0.0f, 1.80f, -0.18f, -0.46f, 1.58f, -0.52f, 0.16f, 0.07f, yellow[0], yellow[1], yellow[2]);
        b.beam(-0.46f, 1.58f, -0.52f, -0.72f, 1.42f, -0.82f, 0.14f, 0.06f, red[0], red[1], red[2]);

        // ---- Head, goggles, beanie ----
        b.gloss(0.06f);
        b.box(0.13f, 1.84f, 0, 0.20f, 0.14f, 0.20f, skin[0], skin[1], skin[2]);
        b.sphere(0.14f, 2.0f, 0, 0.27f, 0.28f, 0.27f, 10, 7, skin[0], skin[1], skin[2]);
        // goggles: strap + frame + lens facing +X
        b.gloss(0.22f);
        b.box(0.17f, 2.02f, 0, 0.36f, 0.07f, 0.56f, dark[0], dark[1], dark[2]);
        b.box(0.385f, 2.02f, 0, 0.10f, 0.19f, 0.42f, dark[0], dark[1], dark[2]);
        b.gloss(0.96f);
        b.box(0.44f, 2.02f, 0, 0.035f, 0.13f, 0.34f, cyan[0], cyan[1], cyan[2]);
        // beanie: red cap, white band, white pom
        b.gloss(0.08f);
        b.sphere(0.13f, 2.24f, 0, 0.29f, 0.19f, 0.29f, 10, 6, red[0], red[1], red[2]);
        b.gloss(0.30f);
        b.sphere(0.13f, 2.14f, 0, 0.30f, 0.075f, 0.30f, 10, 4, white[0], white[1], white[2]);
        b.sphere(0.13f, 2.46f, 0, 0.10f, 0.10f, 0.10f, 8, 5, white[0], white[1], white[2]);
        return b;
    }

    static final float RAMP_W = 3.6f;
    static final float RAMP_LEN = 5.2f;
    static final float RAMP_H = 1.45f;

    /**
     * Snow kicker ramp. Entry at z = -RAMP_LEN/2 (y = 0), exit at z = +RAMP_LEN/2 (y = RAMP_H);
     * the top surface is a straight plane rising toward +Z. Origin at ground centre.
     */
    static MeshBuilder buildRamp() {
        MeshBuilder b = new MeshBuilder();
        float hw = RAMP_W * 0.5f;
        float hl = RAMP_LEN * 0.5f;
        float slope = (float) Math.sqrt(RAMP_LEN * RAMP_LEN + RAMP_H * RAMP_H);
        float ny = RAMP_LEN / slope;
        float nz = -RAMP_H / slope;

        float[] yellow = {1.0f, 0.80f, 0.16f};
        float[] snowBlue = {0.82f, 0.91f, 1.0f};
        float[] snowWhite = {0.97f, 0.99f, 1.0f};
        float[] snowWarm = {1.0f, 0.93f, 0.72f};
        float[] iceTop = {0.86f, 0.94f, 1.0f};
        float[] iceMid = {0.48f, 0.72f, 0.92f};
        float[] iceDeep = {0.40f, 0.66f, 0.90f};
        float[] iceBottom = {0.38f, 0.58f, 0.82f};

        // Top snow plane split into colour bands: yellow edges, blue/white snow, warm centre line.
        float[] xs = {-hw, -hw + 0.18f, -0.45f, -0.08f, 0.08f, 0.45f, hw - 0.18f, hw};
        float[][] bandCol = {yellow, snowBlue, snowWhite, snowWarm, snowWhite, snowBlue, yellow};
        b.gloss(0.35f);
        for (int i = 0; i < bandCol.length; i++) {
            float[] c = bandCol[i];
            b.gloss(i == 0 || i == bandCol.length - 1 ? 0.42f : 0.35f);
            rampQuad(b, 0, ny, nz,
                    xs[i], 0, -hl, xs[i], RAMP_H, hl, xs[i + 1], RAMP_H, hl, xs[i + 1], 0, -hl,
                    c[0], c[1], c[2]);
        }

        // Side walls: light ice strip along the slope, deeper blue triangle underneath.
        b.gloss(0.88f);
        float drop = 0.24f;
        float pz = -hl + drop * RAMP_LEN / RAMP_H;
        for (int side = -1; side <= 1; side += 2) {
            float x = side * hw;
            if (side > 0) {
                rampQuad(b, 1, 0, 0,
                        x, 0, -hl, x, RAMP_H, hl, x, RAMP_H - drop, hl, x, 0, pz,
                        iceTop[0], iceTop[1], iceTop[2]);
                rampTri(b, 1, 0, 0,
                        x, 0, pz, x, RAMP_H - drop, hl, x, 0, hl,
                        iceMid[0], iceMid[1], iceMid[2]);
            } else {
                rampQuad(b, -1, 0, 0,
                        x, 0, -hl, x, 0, pz, x, RAMP_H - drop, hl, x, RAMP_H, hl,
                        iceTop[0], iceTop[1], iceTop[2]);
                rampTri(b, -1, 0, 0,
                        x, 0, pz, x, 0, hl, x, RAMP_H - drop, hl,
                        iceMid[0], iceMid[1], iceMid[2]);
            }
        }

        // Exit wall at z = +hl split into ice base and white snow lip.
        b.gloss(0.82f);
        rampQuad(b, 0, 0, 1,
                -hw, 0, hl, hw, 0, hl, hw, RAMP_H - drop, hl, -hw, RAMP_H - drop, hl,
                iceDeep[0], iceDeep[1], iceDeep[2]);
        b.gloss(0.35f);
        rampQuad(b, 0, 0, 1,
                -hw, RAMP_H - drop, hl, hw, RAMP_H - drop, hl, hw, RAMP_H, hl, -hw, RAMP_H, hl,
                snowWhite[0], snowWhite[1], snowWhite[2]);

        // Bottom face closes the wedge; the entry edge is a zero-height line.
        b.gloss(0.78f);
        rampQuad(b, 0, -1, 0,
                -hw, 0, -hl, hw, 0, -hl, hw, 0, hl, -hw, 0, hl,
                iceBottom[0], iceBottom[1], iceBottom[2]);

        // Red/white striped marker poles with yellow caps along both edges.
        b.gloss(0.20f);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (hw - 0.09f);
            for (int k = 0; k < 3; k++) {
                float z = -1.75f + k * 1.75f;
                float baseY = RAMP_H * (z + hl) / RAMP_LEN;
                rampPole(b, x, z, baseY);
            }
        }
        return b;
    }

    private static void rampPole(MeshBuilder b, float x, float z, float baseY) {
        float[] red = {0.92f, 0.22f, 0.26f};
        float[] white = {0.97f, 0.97f, 0.98f};
        float[] yellow = {1.0f, 0.82f, 0.18f};
        float w = 0.11f;
        float y0 = baseY - 0.05f;
        b.box(x, y0 + 0.12f, z, w, 0.24f, w, white[0], white[1], white[2]);
        b.box(x, y0 + 0.36f, z, w, 0.24f, w, red[0], red[1], red[2]);
        b.box(x, y0 + 0.60f, z, w, 0.24f, w, white[0], white[1], white[2]);
        b.box(x, y0 + 0.73f, z, w + 0.06f, 0.14f, w + 0.06f, yellow[0], yellow[1], yellow[2]);
    }

    private static void rampQuad(MeshBuilder b, float nx, float ny, float nz,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float cx, float cy, float cz, float dx, float dy, float dz,
                                 float r, float g, float bl) {
        int i0 = b.vertex(ax, ay, az, nx, ny, nz, r, g, bl, 1f);
        int i1 = b.vertex(bx, by, bz, nx, ny, nz, r, g, bl, 1f);
        int i2 = b.vertex(cx, cy, cz, nx, ny, nz, r, g, bl, 1f);
        int i3 = b.vertex(dx, dy, dz, nx, ny, nz, r, g, bl, 1f);
        b.quad(i0, i1, i2, i3);
    }

    private static void rampTri(MeshBuilder b, float nx, float ny, float nz,
                                float ax, float ay, float az, float bx, float by, float bz,
                                float cx, float cy, float cz, float r, float g, float bl) {
        int i0 = b.vertex(ax, ay, az, nx, ny, nz, r, g, bl, 1f);
        int i1 = b.vertex(bx, by, bz, nx, ny, nz, r, g, bl, 1f);
        int i2 = b.vertex(cx, cy, cz, nx, ny, nz, r, g, bl, 1f);
        b.tri(i0, i1, i2);
    }

    /** Obstacle meshes. Origin at ground centre, facing +Z. */
    static MeshBuilder buildSnowman() {
        MeshBuilder b = new MeshBuilder();
        float[] snow = {0.96f, 0.98f, 1.0f};
        float[] dark = {0.10f, 0.11f, 0.16f};
        float[] orange = {1.0f, 0.52f, 0.14f};
        float[] twig = {0.34f, 0.22f, 0.14f};
        // body
        b.gloss(0.32f);
        b.sphere(0, 0.60f, 0, 0.64f, 0.60f, 0.64f, 12, 8, snow[0], snow[1], snow[2]);
        b.sphere(0, 1.34f, 0, 0.46f, 0.44f, 0.46f, 12, 8, snow[0], snow[1], snow[2]);
        b.sphere(0, 1.90f, 0, 0.34f, 0.33f, 0.34f, 12, 8, snow[0], snow[1], snow[2]);
        // hat
        b.gloss(0.18f);
        b.cylinder(0, 2.17f, 0, 0.34f, 0.34f, 0.06f, 10, dark[0], dark[1], dark[2]);
        b.cylinder(0, 2.23f, 0, 0.22f, 0.22f, 0.34f, 10, dark[0], dark[1], dark[2]);
        // red hat band
        b.gloss(0.10f);
        b.cylinder(0, 2.23f, 0, 0.235f, 0.235f, 0.08f, 10, 0.88f, 0.22f, 0.28f);
        // scarf
        b.cylinder(0, 1.64f, 0, 0.40f, 0.40f, 0.14f, 10, 0.20f, 0.62f, 0.70f);
        // carrot nose pointing +Z
        b.gloss(0.20f);
        b.beam(0, 1.90f, 0.30f, 0, 1.86f, 0.66f, 0.14f, 0.14f, orange[0], orange[1], orange[2]);
        // eyes + coal buttons
        b.gloss(0.12f);
        b.sphere(-0.12f, 1.98f, 0.29f, 0.055f, 0.055f, 0.055f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0.12f, 1.98f, 0.29f, 0.055f, 0.055f, 0.055f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 1.36f, 0.43f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 1.08f, 0.55f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 0.76f, 0.61f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        // twig arms
        b.gloss(0.05f);
        b.beam(-0.40f, 1.44f, 0, -0.95f, 1.70f, 0.04f, 0.07f, 0.07f, twig[0], twig[1], twig[2]);
        b.beam(-0.72f, 1.57f, 0.02f, -0.86f, 1.82f, 0.02f, 0.05f, 0.05f, twig[0], twig[1], twig[2]);
        b.beam(0.40f, 1.44f, 0, 0.95f, 1.70f, 0.04f, 0.07f, 0.07f, twig[0], twig[1], twig[2]);
        b.beam(0.72f, 1.57f, 0.02f, 0.86f, 1.82f, 0.02f, 0.05f, 0.05f, twig[0], twig[1], twig[2]);
        return b;
    }

    static MeshBuilder buildGift(float[] body, float[] ribbon) {
        MeshBuilder b = new MeshBuilder();
        float s = 1.0f;
        float br = Math.min(1f, body[0] * 1.12f + 0.04f);
        float bg = Math.min(1f, body[1] * 1.12f + 0.04f);
        float bb = Math.min(1f, body[2] * 1.12f + 0.04f);
        b.gloss(0.25f);
        b.box(0, 0.5f, 0, s, s, s, body[0], body[1], body[2]);
        b.gloss(0.38f);
        b.box(0, 1.02f, 0, s * 1.12f, 0.2f, s * 1.12f, br, bg, bb);
        b.gloss(0.65f);
        b.box(0, 0.54f, 0, s * 1.13f, 1.06f, 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(0, 0.54f, 0, 0.2f, 1.06f, s * 1.13f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(0.2f, 1.2f, 0, 0.34f, 0.15f, 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(-0.2f, 1.2f, 0, 0.34f, 0.15f, 0.2f, ribbon[0], ribbon[1], ribbon[2]);
        b.box(0, 1.19f, 0, 0.16f, 0.16f, 0.3f, ribbon[0], ribbon[1], ribbon[2]);
        return b;
    }

    static MeshBuilder buildIce() {
        MeshBuilder b = new MeshBuilder();
        float[] cb = {0.30f, 0.62f, 0.95f};
        float[] ct = {0.82f, 0.96f, 1.0f};
        b.gloss(0.95f);
        b.octahedron(0, 1.15f, 0, 0.46f, 1.15f, 0.46f, cb, ct);
        b.octahedron(0.44f, 0.62f, 0.05f, 0.30f, 0.72f, 0.30f, cb, ct);
        b.octahedron(-0.42f, 0.55f, -0.06f, 0.28f, 0.66f, 0.28f, cb, ct);
        // small snow base
        b.gloss(0.30f);
        b.sphere(0, 0.12f, 0, 0.85f, 0.22f, 0.7f, 10, 4, 0.93f, 0.96f, 1.0f);
        return b;
    }

    static MeshBuilder buildStar() {
        MeshBuilder b = new MeshBuilder();
        b.gloss(0.90f);
        b.star(0, 0, 0, 0.56f, 0.24f, 0.17f, 1.0f, 0.82f, 0.22f);
        return b;
    }

    static MeshBuilder buildShadowQuad() {
        MeshBuilder b = new MeshBuilder();
        // XZ plane quad, white vertices (tinted by uColor).
        int a = b.vertex(-0.5f, 0, -0.5f, 0, 1, 0, 1, 1, 1, 1);
        int b2 = b.vertex(0.5f, 0, -0.5f, 0, 1, 0, 1, 1, 1, 1);
        int c = b.vertex(0.5f, 0, 0.5f, 0, 1, 0, 1, 1, 1, 1);
        int d = b.vertex(-0.5f, 0, 0.5f, 0, 1, 0, 1, 1, 1, 1);
        b.quad(a, b2, c, d);
        return b;
    }
}
