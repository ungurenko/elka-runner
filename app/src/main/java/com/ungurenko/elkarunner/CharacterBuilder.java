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
        b.box(0, 0.055f, 0, 0.46f, 0.09f, 1.7f, board[0], board[1], board[2]);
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
        for (int side = -1; side <= 1; side += 2) {
            float bz = side * 0.44f;
            b.box(0.02f, 0.24f, bz, 0.36f, 0.22f, 0.32f, boots[0], boots[1], boots[2]);
            b.box(-0.15f, 0.37f, bz, 0.08f, 0.30f, 0.30f, dark[0], dark[1], dark[2]);
        }

        // ---- Legs: bent knees toward +X ----
        // rear leg (z = -0.42), front leg (z = +0.42)
        b.beam(-0.02f, 1.02f, -0.38f, 0.18f, 0.74f, -0.42f, 0.26f, 0.26f, pants[0], pants[1], pants[2]);
        b.beam(0.18f, 0.74f, -0.42f, 0.05f, 0.36f, -0.44f, 0.22f, 0.22f, pants[0], pants[1], pants[2]);
        b.beam(-0.02f, 1.02f, 0.38f, 0.20f, 0.74f, 0.42f, 0.26f, 0.26f, pants[0], pants[1], pants[2]);
        b.beam(0.20f, 0.74f, 0.42f, 0.05f, 0.36f, 0.44f, 0.22f, 0.22f, pants[0], pants[1], pants[2]);
        // pelvis bridging legs
        b.box(-0.03f, 1.02f, 0, 0.42f, 0.26f, 0.76f, pants[0], pants[1], pants[2]);

        // ---- Torso: puffy jacket leaning forward ----
        b.beam(-0.01f, 1.08f, 0, 0.13f, 1.66f, 0, 0.46f, 0.64f, jacket[0], jacket[1], jacket[2]);
        b.box(0.13f, 1.66f, 0, 0.46f, 0.28f, 0.72f, jacket[0], jacket[1], jacket[2]);
        // zipper stripe on chest (+X)
        b.box(0.37f, 1.38f, 0, 0.03f, 0.62f, 0.10f, yellow[0], yellow[1], yellow[2]);
        // back panel + hood
        b.box(-0.12f, 1.60f, 0, 0.18f, 0.30f, 0.44f, jacketDark[0], jacketDark[1], jacketDark[2]);

        // ---- Arms thrown out for balance ----
        // front arm (+Z)
        b.beam(0.11f, 1.66f, 0.32f, 0.18f, 1.52f, 0.62f, 0.21f, 0.21f, jacket[0], jacket[1], jacket[2]);
        b.beam(0.18f, 1.52f, 0.62f, 0.24f, 1.70f, 0.88f, 0.19f, 0.19f, jacket[0], jacket[1], jacket[2]);
        b.box(0.25f, 1.74f, 0.93f, 0.22f, 0.20f, 0.22f, dark[0], dark[1], dark[2]);
        // back arm (-Z)
        b.beam(0.11f, 1.66f, -0.32f, 0.04f, 1.50f, -0.62f, 0.21f, 0.21f, jacket[0], jacket[1], jacket[2]);
        b.beam(0.04f, 1.50f, -0.62f, 0.0f, 1.68f, -0.88f, 0.19f, 0.19f, jacket[0], jacket[1], jacket[2]);
        b.box(-0.01f, 1.72f, -0.93f, 0.22f, 0.20f, 0.22f, dark[0], dark[1], dark[2]);

        // ---- Scarf streaming behind ----
        b.box(0.12f, 1.82f, 0, 0.34f, 0.11f, 0.46f, yellow[0], yellow[1], yellow[2]);
        b.beam(0.0f, 1.80f, -0.18f, -0.46f, 1.58f, -0.52f, 0.16f, 0.07f, yellow[0], yellow[1], yellow[2]);
        b.beam(-0.46f, 1.58f, -0.52f, -0.72f, 1.42f, -0.82f, 0.14f, 0.06f, red[0], red[1], red[2]);

        // ---- Head, goggles, beanie ----
        b.box(0.13f, 1.84f, 0, 0.20f, 0.14f, 0.20f, skin[0], skin[1], skin[2]);
        b.sphere(0.14f, 2.0f, 0, 0.27f, 0.28f, 0.27f, 10, 7, skin[0], skin[1], skin[2]);
        // goggles: strap + frame + lens facing +X
        b.box(0.17f, 2.02f, 0, 0.36f, 0.07f, 0.56f, dark[0], dark[1], dark[2]);
        b.box(0.385f, 2.02f, 0, 0.10f, 0.19f, 0.42f, dark[0], dark[1], dark[2]);
        b.box(0.44f, 2.02f, 0, 0.035f, 0.13f, 0.34f, cyan[0], cyan[1], cyan[2]);
        // beanie: red cap, white band, white pom
        b.sphere(0.13f, 2.24f, 0, 0.29f, 0.19f, 0.29f, 10, 6, red[0], red[1], red[2]);
        b.sphere(0.13f, 2.14f, 0, 0.30f, 0.075f, 0.30f, 10, 4, white[0], white[1], white[2]);
        b.sphere(0.13f, 2.46f, 0, 0.10f, 0.10f, 0.10f, 8, 5, white[0], white[1], white[2]);
        return b;
    }

    /** Obstacle meshes. Origin at ground centre, facing +Z. */
    static MeshBuilder buildSnowman() {
        MeshBuilder b = new MeshBuilder();
        float[] snow = {0.96f, 0.98f, 1.0f};
        float[] dark = {0.10f, 0.11f, 0.16f};
        float[] orange = {1.0f, 0.52f, 0.14f};
        float[] twig = {0.34f, 0.22f, 0.14f};
        // body
        b.sphere(0, 0.60f, 0, 0.64f, 0.60f, 0.64f, 12, 8, snow[0], snow[1], snow[2]);
        b.sphere(0, 1.34f, 0, 0.46f, 0.44f, 0.46f, 12, 8, snow[0], snow[1], snow[2]);
        b.sphere(0, 1.90f, 0, 0.34f, 0.33f, 0.34f, 12, 8, snow[0], snow[1], snow[2]);
        // hat
        b.cylinder(0, 2.17f, 0, 0.34f, 0.34f, 0.06f, 10, dark[0], dark[1], dark[2]);
        b.cylinder(0, 2.23f, 0, 0.22f, 0.22f, 0.34f, 10, dark[0], dark[1], dark[2]);
        // red hat band
        b.cylinder(0, 2.23f, 0, 0.235f, 0.235f, 0.08f, 10, 0.88f, 0.22f, 0.28f);
        // scarf
        b.cylinder(0, 1.64f, 0, 0.40f, 0.40f, 0.14f, 10, 0.20f, 0.62f, 0.70f);
        // carrot nose pointing +Z
        b.beam(0, 1.90f, 0.30f, 0, 1.86f, 0.66f, 0.14f, 0.14f, orange[0], orange[1], orange[2]);
        // eyes + coal buttons
        b.sphere(-0.12f, 1.98f, 0.29f, 0.055f, 0.055f, 0.055f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0.12f, 1.98f, 0.29f, 0.055f, 0.055f, 0.055f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 1.36f, 0.43f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 1.08f, 0.55f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        b.sphere(0, 0.76f, 0.61f, 0.06f, 0.06f, 0.06f, 6, 4, dark[0], dark[1], dark[2]);
        // twig arms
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
        b.box(0, 0.5f, 0, s, s, s, body[0], body[1], body[2]);
        b.box(0, 1.02f, 0, s * 1.12f, 0.2f, s * 1.12f, br, bg, bb);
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
        b.octahedron(0, 1.15f, 0, 0.46f, 1.15f, 0.46f, cb, ct);
        b.octahedron(0.44f, 0.62f, 0.05f, 0.30f, 0.72f, 0.30f, cb, ct);
        b.octahedron(-0.42f, 0.55f, -0.06f, 0.28f, 0.66f, 0.28f, cb, ct);
        // small snow base
        b.sphere(0, 0.12f, 0, 0.85f, 0.22f, 0.7f, 10, 4, 0.93f, 0.96f, 1.0f);
        return b;
    }

    static MeshBuilder buildStar() {
        MeshBuilder b = new MeshBuilder();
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
