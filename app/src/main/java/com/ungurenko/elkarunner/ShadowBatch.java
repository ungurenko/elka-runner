package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.FloatBuffer;

/**
 * Per-frame batch of soft shadow quads lying on the snow. Every vertex is projected onto the
 * real terrain height, so long cast shadows follow the slope, berms and side hills.
 */
final class ShadowBatch {
    private static final int MAX_QUADS = 1024;
    private static final int MAX_VERTS = MAX_QUADS * 4;
    private static final float LIFT = 0.06f;

    private final int vboPos, vboUV, ibo;
    private final FloatBuffer posBuf, uvBuf;
    private final float[] pos = new float[MAX_VERTS * 3];
    private final float[] uv = new float[MAX_VERTS * 2];
    private int quads;

    private final Course course;

    ShadowBatch(Course course) {
        this.course=course;
        int[] ids = new int[3];
        GLES20.glGenBuffers(3, ids, 0);
        vboPos = ids[0];
        vboUV = ids[1];
        ibo = ids[2];

        posBuf = Mesh.floatBuffer(new float[MAX_VERTS * 3], MAX_VERTS * 3);
        uvBuf = Mesh.floatBuffer(new float[MAX_VERTS * 2], MAX_VERTS * 2);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAX_VERTS * 3 * 4, null, GLES20.GL_DYNAMIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAX_VERTS * 2 * 4, null, GLES20.GL_DYNAMIC_DRAW);

        short[] idx = new short[MAX_QUADS * 6];
        for (int i = 0; i < MAX_QUADS; i++) {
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

    void begin() { quads = 0; }

    boolean isEmpty() { return quads == 0; }

    private static float groundY(float x, float z) {
        return WorldBuilder.terrainH(x, -z) + LIFT;
    }

    private void putVertex(int v, float x, float z, float u, float w) {
        pos[v * 3] = x + course.x(-z);
        pos[v * 3 + 1] = groundY(x, z) + course.lift(x,-z);
        pos[v * 3 + 2] = z;
        uv[v * 2] = u;
        uv[v * 2 + 1] = w;
    }

    private void quad(float ax, float az, float au, float av,
                      float bx, float bz, float bu, float bv,
                      float cx, float cz, float cu, float cv,
                      float dx, float dz, float du, float dv) {
        if (quads >= MAX_QUADS) return;
        int v = quads * 4;
        putVertex(v, ax, az, au, av);
        putVertex(v + 1, bx, bz, bu, bv);
        putVertex(v + 2, cx, cz, cu, cv);
        putVertex(v + 3, dx, dz, du, dv);
        quads++;
    }

    /** Soft radial contact patch at (x, z) with half extents halfW / halfL along world X / Z. */
    void addContact(float x, float z, float halfW, float halfL) {
        quad(x - halfW, z - halfL, 0f, 0f,
                x + halfW, z - halfL, 1f, 0f,
                x + halfW, z + halfL, 1f, 1f,
                x - halfW, z + halfL, 0f, 1f);
    }

    /**
     * Long soft cast shadow from (x, z) along the unit direction (dirX, dirZ). Tessellated along
     * its length so it hugs the terrain; the directional shadow texture fades to zero at all edges.
     */
    void addLong(float x, float z, float dirX, float dirZ, float length,
                 float halfWBase, float halfWTip, int segments) {
        float px = -dirZ, pz = dirX;
        for (int i = 0; i < segments; i++) {
            float u0 = i / (float) segments;
            float u1 = (i + 1) / (float) segments;
            float d0 = length * u0, d1 = length * u1;
            float w0 = halfWBase + (halfWTip - halfWBase) * u0;
            float w1 = halfWBase + (halfWTip - halfWBase) * u1;
            float ax = x + dirX * d0 - px * w0, az = z + dirZ * d0 - pz * w0;
            float bx = x + dirX * d0 + px * w0, bz = z + dirZ * d0 + pz * w0;
            float cx = x + dirX * d1 + px * w1, cz = z + dirZ * d1 + pz * w1;
            float dx = x + dirX * d1 - px * w1, dz = z + dirZ * d1 - pz * w1;
            quad(ax, az, u0, 0f,
                    bx, bz, u0, 1f,
                    cx, cz, u1, 1f,
                    dx, dz, u1, 0f);
        }
    }

    void draw(int aPos, int aUV) {
        if (quads == 0) return;
        posBuf.put(pos, 0, quads * 4 * 3);
        posBuf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, quads * 4 * 3 * 4, posBuf);
        uvBuf.put(uv, 0, quads * 4 * 2);
        uvBuf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, quads * 4 * 2 * 4, uvBuf);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, quads * 6, GLES20.GL_UNSIGNED_SHORT, 0);
    }
}
