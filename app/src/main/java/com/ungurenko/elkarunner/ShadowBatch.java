package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.FloatBuffer;

/** One-draw-call batch of soft contact-shadow quads lying on the slope. */
final class ShadowBatch {
    private static final int MAX = 64;
    private static final float SIN_T;
    private static final float COS_T;

    static {
        float t = (float) Math.atan(WorldBuilder.SLOPE);
        SIN_T = (float) Math.sin(t);
        COS_T = (float) Math.cos(t);
    }

    private final int vboPos, vboUV, ibo;
    private final FloatBuffer posBuf;
    private final float[] pos = new float[MAX * 12];
    private int count;

    ShadowBatch() {
        int[] ids = new int[3];
        GLES20.glGenBuffers(3, ids, 0);
        vboPos = ids[0];
        vboUV = ids[1];
        ibo = ids[2];

        posBuf = Mesh.floatBuffer(new float[MAX * 12], MAX * 12);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAX * 12 * 4, null, GLES20.GL_DYNAMIC_DRAW);

        float[] uv = new float[MAX * 8];
        for (int i = 0; i < MAX; i++) {
            int o = i * 8;
            uv[o] = 0f; uv[o + 1] = 0f;
            uv[o + 2] = 1f; uv[o + 3] = 0f;
            uv[o + 4] = 1f; uv[o + 5] = 1f;
            uv[o + 6] = 0f; uv[o + 7] = 1f;
        }
        FloatBuffer uvBuf = Mesh.floatBuffer(uv, uv.length);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, uvBuf.capacity() * 4, uvBuf, GLES20.GL_STATIC_DRAW);

        short[] idx = new short[MAX * 6];
        for (int i = 0; i < MAX; i++) {
            short b = (short) (i * 4);
            idx[i * 6] = b;
            idx[i * 6 + 1] = (short) (b + 1);
            idx[i * 6 + 2] = (short) (b + 2);
            idx[i * 6 + 3] = b;
            idx[i * 6 + 4] = (short) (b + 2);
            idx[i * 6 + 5] = (short) (b + 3);
        }
        java.nio.ShortBuffer ib = Mesh.shortBuffer(idx, idx.length);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 2, ib, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    void begin() { count = 0; }

    boolean isEmpty() { return count == 0; }

    /** Adds an elliptical shadow centred at (cx, cy, cz), tilted with the slope. */
    void addEllipse(float cx, float cy, float cz, float halfW, float halfL) {
        if (count >= MAX) return;
        int p = count * 12;
        float lx0 = -halfW, lx1 = halfW;
        float lz0 = -halfL, lz1 = halfL;
        pos[p] = cx + lx0; pos[p + 1] = cy + SIN_T * lz0; pos[p + 2] = cz + COS_T * lz0;
        pos[p + 3] = cx + lx1; pos[p + 4] = cy + SIN_T * lz0; pos[p + 5] = cz + COS_T * lz0;
        pos[p + 6] = cx + lx1; pos[p + 7] = cy + SIN_T * lz1; pos[p + 8] = cz + COS_T * lz1;
        pos[p + 9] = cx + lx0; pos[p + 10] = cy + SIN_T * lz1; pos[p + 11] = cz + COS_T * lz1;
        count++;
    }

    void draw(int aPos, int aUV) {
        if (count == 0) return;
        posBuf.put(pos, 0, count * 12);
        posBuf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, count * 12 * 4, posBuf);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count * 6, GLES20.GL_UNSIGNED_SHORT, 0);
    }
}
