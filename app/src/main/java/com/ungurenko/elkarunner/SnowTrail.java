package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** Dynamic ribbon of pressed snowboard tracks left behind the rider. */
final class SnowTrail {
    private static final int MAX_POINTS = 240;
    private static final float POINT_STEP = 0.30f;
    private static final float HALF_W = 0.48f;
    private static final float GROOVE_W = 0.19f;
    private static final int COLS = 6;
    private static final int FLOATS_PER_VERT = 10;
    private static final int MAX_VERTS = MAX_POINTS * COLS;
    private static final int MAX_INDICES = (MAX_POINTS - 1) * (COLS - 1) * 6;

    private final float[] xs = new float[MAX_POINTS];
    private final float[] ss = new float[MAX_POINTS];
    private final boolean[] link = new boolean[MAX_POINTS];
    private int count = 0;
    private float lastS = -1e9f;
    private boolean lastGrounded = false;

    private final float[] vdata = new float[MAX_VERTS * FLOATS_PER_VERT];
    private final short[] idata = new short[MAX_INDICES];
    private final FloatBuffer vbuf;
    private final ShortBuffer ibuf;
    private final int[] vbo = new int[1];
    private final int[] ibo = new int[1];
    private int vCount = 0, iCount = 0;
    private boolean dirty = false;
    private boolean allocated = false;

    SnowTrail() {
        vbuf = ByteBuffer.allocateDirect(vdata.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        ibuf = ByteBuffer.allocateDirect(idata.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
    }

    void update(float x, float s, boolean grounded) {
        if (!grounded) {
            lastGrounded = false;
            return;
        }
        if (count == 0) {
            addPoint(x, s, false);
            lastGrounded = true;
            return;
        }
        float ds = s - lastS;
        if (ds < -4f || ds > 14f) {
            count = 0;
            addPoint(x, s, false);
            lastGrounded = true;
            return;
        }
        if (ds >= POINT_STEP) {
            boolean connect = lastGrounded && ds < 3.5f;
            addPoint(x, s, connect);
            lastGrounded = true;
        }
    }

    private void addPoint(float x, float s, boolean connect) {
        if (count == MAX_POINTS) {
            System.arraycopy(xs, 1, xs, 0, MAX_POINTS - 1);
            System.arraycopy(ss, 1, ss, 0, MAX_POINTS - 1);
            System.arraycopy(link, 1, link, 0, MAX_POINTS - 1);
            count--;
        }
        xs[count] = x;
        ss[count] = s;
        link[count] = connect;
        count++;
        lastS = s;
        dirty = true;
    }

    private void rebuild() {
        vCount = 0;
        iCount = 0;
        for (int i = 0; i < count; i++) {
            float dx, ds;
            if (i > 0 && link[i]) {
                dx = xs[i] - xs[i - 1];
                ds = ss[i] - ss[i - 1];
            } else if (i + 1 < count && link[i + 1]) {
                dx = xs[i + 1] - xs[i];
                ds = ss[i + 1] - ss[i];
            } else {
                dx = 0f;
                ds = 1f;
            }
            float len = (float) Math.sqrt(dx * dx + ds * ds);
            if (len < 1e-4f) { dx = 0f; ds = 1f; len = 1f; }
            float pxn = ds / len;
            float psn = -dx / len;
            float x0 = xs[i], s0 = ss[i];
            putColumn(x0, s0, pxn, psn, -HALF_W, 0.0f, 0.898f, 0.910f, 0.949f);
            putColumn(x0, s0, pxn, psn, -.29f, -.21f, .99f, .99f, 1f);
            putColumn(x0, s0, pxn, psn, -GROOVE_W, .24f, .64f, .75f, .93f);
            putColumn(x0, s0, pxn, psn, GROOVE_W, -.10f, .72f, .81f, .96f);
            putColumn(x0, s0, pxn, psn, .29f, .23f, .98f, .99f, 1f);
            putColumn(x0, s0, pxn, psn, HALF_W, 0.0f, 0.898f, 0.910f, 0.949f);
        }
        for (int i = 1; i < count; i++) {
            if (!link[i]) continue;
            int prev = (i - 1) * COLS;
            int cur = i * COLS;
            for (int c = 0; c < COLS - 1; c++) {
                int a = prev + c, b = prev + c + 1;
                int d = cur + c, e = cur + c + 1;
                idata[iCount++] = (short) a; idata[iCount++] = (short) b; idata[iCount++] = (short) e;
                idata[iCount++] = (short) a; idata[iCount++] = (short) e; idata[iCount++] = (short) d;
            }
        }
        if (!allocated) {
            GLES20.glGenBuffers(1, vbo, 0);
            GLES20.glGenBuffers(1, ibo, 0);
            allocated = true;
        }
        vbuf.clear();
        vbuf.put(vdata, 0, vCount * FLOATS_PER_VERT);
        vbuf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vCount * FLOATS_PER_VERT * 4, vbuf, GLES20.GL_DYNAMIC_DRAW);
        ibuf.clear();
        ibuf.put(idata, 0, iCount);
        ibuf.position(0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo[0]);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, iCount * 2, ibuf, GLES20.GL_DYNAMIC_DRAW);
        dirty = false;
    }

    private void putColumn(float x0, float s0, float pxn, float psn, float off, float tilt,
                           float r, float g, float b) {
        float x = x0 + pxn * off;
        float s = s0 + psn * off;
        float y = WorldBuilder.terrainH(x, s) + 0.035f;
        float nl = (float) Math.sqrt(tilt * tilt + 1f + WorldBuilder.SLOPE * WorldBuilder.SLOPE);
        int k = vCount * FLOATS_PER_VERT;
        vdata[k++] = x + Course.x(s); vdata[k++] = y + Course.lift(s); vdata[k++] = -s;
        vdata[k++] = tilt / nl; vdata[k++] = 1f / nl; vdata[k++] = (Course.grade(s) + tilt*Course.turn(s)) / nl;
        vdata[k++] = r; vdata[k++] = g; vdata[k++] = b; vdata[k++] = 0.18f;
        vCount++;
    }

    void draw(int aPos, int aNorm, int aCol) {
        if (count < 2) return;
        if (dirty) rebuild();
        if (iCount == 0) return;
        int stride = FLOATS_PER_VERT * 4;
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[0]);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, stride, 3 * 4);
        GLES20.glEnableVertexAttribArray(aNorm);
        GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, stride, 6 * 4);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo[0]);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, iCount, GLES20.GL_UNSIGNED_SHORT, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }
}
