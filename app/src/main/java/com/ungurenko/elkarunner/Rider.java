package com.ungurenko.elkarunner;

import android.content.res.AssetManager;
import android.opengl.Matrix;

/** Rigid parts exported from assets-src/rider/build.py. All pivots are in board space. */
final class Rider {
    private static final int BOOTS = 0, BODY = 1, FRONT = 2, REAR = 3, HEAD = 4, SCARF = 5;
    private static final int SHINS = 6, THIGHS = 7;
    final Mesh[] meshes = new Mesh[8];
    final float[][] pose = new float[meshes.length][16];
    private final float[][] pivots = new float[meshes.length][3];

    private boolean airborne;
    private float lastTime, landingTime = -1f, impact;

    Rider(AssetManager assets) {
        ModelAsset.loadParts(assets, "rider", meshes, pivots);
    }

    private void rotate(int part, int parent, float pitch, float yaw, float roll) {
        float[] p = pivots[part], m = pose[part];
        System.arraycopy(pose[parent], 0, m, 0, 16);
        Matrix.translateM(m, 0, p[0], p[1], p[2]);
        Matrix.rotateM(m, 0, pitch, 1, 0, 0);
        Matrix.rotateM(m, 0, yaw, 0, 1, 0);
        Matrix.rotateM(m, 0, roll, 0, 0, 1);
        Matrix.translateM(m, 0, -p[0], -p[1], -p[2]);
    }

    void update(float[] board, GameState state, float time, boolean menu) {
        System.arraycopy(board, 0, pose[BOOTS], 0, 16);
        float turn = menu ? 0f : Math.max(-1f, Math.min(1f, state.carve() * 0.11f));
        float air = state.grounded ? 0f : Math.min(1f, state.y * 1.4f);
        float tuck = state.trickActive ? air : 0f;
        if (menu || time < lastTime) {
            airborne = false;
            landingTime = -1f;
        }
        if (!menu && !state.grounded) {
            airborne = true;
            impact = Math.min(1f, Math.max(0f, -state.vy / 11f));
        } else if (airborne) {
            airborne = false;
            landingTime = time;
        }
        lastTime = time;
        float phase = Math.min(1f, (time - landingTime) / 0.32f);
        float compression = impact * (float) Math.sin(Math.PI * phase) * (1f - phase);
        float sway = (float) Math.sin(time * (menu ? 2f : 4.4f));
        // The knees share a lateral axis. Rotate the shins about the ankles, then
        // counter-rotate the thighs about the knees, carrying the hips with them.
        float flex=0;
        if(!menu && state.grounded) {
            float s=state.distance;
            flex=Math.min(7,22*Math.max(0,state.course.rise(s+4)-state.course.rise(s-4)));
        }
        float bend = flex + 1.6f + 1.5f*sway + 9f*Math.abs(turn) + 10f*tuck + 4f*air + 18f*compression;
        rotate(SHINS, BOOTS, 0, 0, -bend);
        rotate(THIGHS, SHINS, 0, 0, 2f*bend);
        rotate(BODY, THIGHS, 2f*sway + 12f*tuck, 13f*turn, 10f*turn - 1.28f*bend - 10f*tuck);
        rotate(FRONT, BODY, 13f*turn - 22f*air + 45f*tuck + 3f*sway, 8f*tuck, 0);
        rotate(REAR, BODY, 10f*turn + 24f*air - 46f*tuck - 4f*sway, -12f*tuck, 0);
        rotate(HEAD, BODY, -5f*tuck, -22f*turn + 3f*sway, -12f*turn);
        rotate(SCARF, BODY, 0, 11f*turn + 4f*sway,
                (menu ? 45f : -2f) + 5f*(float)Math.sin(time*8f));
    }
}
