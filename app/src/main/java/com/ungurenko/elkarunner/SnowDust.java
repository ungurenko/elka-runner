package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;

/** Soft snow powder kicked up by carving turns and landings. */
final class SnowDust {
    private static final int MAX = 220;
    private static final int FLOATS_PER = 5;

    private final float[] px = new float[MAX], py = new float[MAX], pz = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX];
    private final float[] size0 = new float[MAX], size1 = new float[MAX], alpha0 = new float[MAX];
    private int count = 0;

    private final float[] data = new float[MAX * FLOATS_PER];
    private final FloatBuffer buf;
    private final int[] vbo = new int[1];
    private boolean allocated = false;

    private final Random rnd = new Random(17);
    private boolean prevGrounded = true;
    private float prevVy = 0f;
    private float turnAcc = 0f;
    private float lastS = 0f;
    private boolean hasLast = false;

    private final Course course;

    SnowDust(Course course) {
        this.course=course;
        buf = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    void clear() {
        count = 0;
        turnAcc = 0f;
        prevGrounded = true;
        prevVy = 0f;
        hasLast = false;
    }

    boolean isEmpty() { return count == 0; }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    void update(float dt, GameState st, boolean active) {
        if (!active) { clear(); return; }
        if (dt > 0.05f) dt = 0.05f;
        if (!hasLast || Math.abs(st.distance - lastS) > 6f) {
            prevGrounded = st.grounded;
            prevVy = st.vy;
            lastS = st.distance;
            hasLast = true;
            turnAcc = 0f;
        }
        boolean onGround = st.grounded && st.y <= 0.03f;

        if (!prevGrounded && onGround) {
            float impact = clamp((-prevVy - 1.5f) / 10f, 0f, 1.35f);
            if (impact > 0.04f) {
                int n = (int) (24 + 52 * impact);
                for (int i = 0; i < n; i++) emitLanding(st, impact);
            }
            turnAcc = 0f;
        }

        if (onGround) {
            float avx = Math.abs(st.vx);
            float t = clamp((avx - 1.6f) / 6.5f, 0f, 1f);
            if (st.speed > 0f) {
                turnAcc += dt * (st.speed * 4f + 104f * t);
                int guard = 0;
                while (turnAcc >= 1f && guard++ < 8) {
                    turnAcc -= 1f;
                    emitTurn(st, t);
                }
            } else {
                turnAcc = 0f;
            }
        }

        int i = 0;
        while (i < count) {
            age[i] += dt;
            if (age[i] >= life[i]) {
                removeSwap(i);
                continue;
            }
            vy[i] -= 2.6f * dt;
            float drag = (float) Math.exp(-2.2f * dt);
            vx[i] *= drag;
            vz[i] *= drag;
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
            pz[i] += vz[i] * dt;
            float floorY = WorldBuilder.terrainH(px[i], -pz[i]) + 0.04f;
            if (py[i] < floorY) {
                py[i] = floorY;
                if (vy[i] < 0f) vy[i] = 0f;
            }
            i++;
        }

        prevGrounded = onGround;
        prevVy = st.vy;
        lastS = st.distance;
    }

    private void emitLanding(GameState st, float impact) {
        if (count >= MAX) return;
        int i = count++;
        float ang = rnd.nextFloat() * 6.2832f;
        float rad = 0.15f + rnd.nextFloat() * 0.55f;
        float x = st.x + (float) Math.cos(ang) * rad * 1.3f;
        float s = st.distance + (float) Math.sin(ang) * rad * 1.6f;
        px[i] = x;
        py[i] = WorldBuilder.terrainH(x, s) + 0.06f + rnd.nextFloat() * 0.15f;
        pz[i] = -s;
        float out = 1.2f + rnd.nextFloat() * 2.6f * impact;
        vx[i] = (float) Math.cos(ang) * out;
        vy[i] = 0.7f + rnd.nextFloat() * (1.2f + 1.8f * impact);
        vz[i] = -(float) Math.sin(ang) * out * 1.4f;
        age[i] = 0f;
        life[i] = 0.45f + rnd.nextFloat() * 0.55f;
        size0[i] = 0.16f + rnd.nextFloat() * 0.14f;
        size1[i] = 0.76f + rnd.nextFloat() * 0.57f * (0.6f + impact * 0.5f);
        alpha0[i] = 0.55f + rnd.nextFloat() * 0.22f;
    }

    private void emitTurn(GameState st, float t) {
        if (count >= MAX) return;
        int i = count++;
        float dir = t < 0.1f ? (rnd.nextBoolean() ? 1f : -1f) : (st.vx >= 0f ? -1f : 1f);
        float s = st.distance - 0.55f - rnd.nextFloat() * 0.5f;
        float off = dir * (0.30f + rnd.nextFloat() * 0.30f);
        float x = st.x + off - 0.32f * (1f - t);
        px[i] = x;
        py[i] = WorldBuilder.terrainH(x, s) + 0.04f + rnd.nextFloat() * 0.10f;
        pz[i] = -s;
        vx[i] = dir * (0.9f + rnd.nextFloat() * 2.6f * (0.4f + t)) + st.vx * 0.12f;
        vy[i] = 0.5f + rnd.nextFloat() * (0.8f + 1.6f * t);
        vz[i] = -st.speed * .28f + rnd.nextFloat() * 1.7f * (0.5f + t);
        age[i] = 0f;
        life[i] = 0.36f + rnd.nextFloat() * 0.50f;
        size0[i] = 0.14f + rnd.nextFloat() * 0.12f;
        size1[i] = 0.51f + rnd.nextFloat() * 0.54f;
        alpha0[i] = 0.34f + 0.22f * t + rnd.nextFloat() * 0.15f;
        // Sharper grains arc above the plume on hard turns.
        if (rnd.nextFloat() < .42f) {
            size0[i] = .055f;
            size1[i] = .095f;
            alpha0[i] = .96f;
            vy[i] *= 1.55f;
            vx[i] *= 1.38f;
        }
    }

    private void removeSwap(int i) {
        int last = --count;
        if (i != last) {
            px[i] = px[last]; py[i] = py[last]; pz[i] = pz[last];
            vx[i] = vx[last]; vy[i] = vy[last]; vz[i] = vz[last];
            age[i] = age[last]; life[i] = life[last];
            size0[i] = size0[last]; size1[i] = size1[last]; alpha0[i] = alpha0[last];
        }
    }

    void draw(int aPos, int aInfo) {
        if (count <= 0) return;
        int n = 0;
        for (int i = 0; i < count; i++) {
            float u = age[i] / life[i];
            float a = alpha0[i] * (1f - u * u);
            float sz = size0[i] + (size1[i] - size0[i]) * (float) Math.sqrt(u);
            data[n++] = px[i] + course.x(-pz[i]); data[n++] = py[i] + course.lift(px[i],-pz[i]); data[n++] = pz[i];
            data[n++] = sz; data[n++] = a;
        }
        if (!allocated) {
            GLES20.glGenBuffers(1, vbo, 0);
            allocated = true;
        }
        buf.clear();
        buf.put(data, 0, n);
        buf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 4, buf, GLES20.GL_DYNAMIC_DRAW);
        int stride = FLOATS_PER * 4;
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aInfo, 2, GLES20.GL_FLOAT, false, stride, 12);
        GLES20.glEnableVertexAttribArray(aInfo);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count);
    }
}
