package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.FloatBuffer;

/** GL_POINTS cloud: positions (3 floats) plus optional rgba colour (4 floats). */
final class PointCloud {
    final int vboPos;
    final int vboCol;
    final int count;
    final boolean hasColor;

    PointCloud(float[] pos, float[] col, int count) {
        this.count = count;
        this.hasColor = col != null;
        int[] ids = new int[hasColor ? 2 : 1];
        GLES20.glGenBuffers(ids.length, ids, 0);
        vboPos = ids[0];

        FloatBuffer pb = Mesh.floatBuffer(pos, count * 3);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, pb.capacity() * 4, pb, GLES20.GL_STATIC_DRAW);

        if (hasColor) {
            vboCol = ids[1];
            FloatBuffer cb = Mesh.floatBuffer(col, count * 4);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboCol);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, cb.capacity() * 4, cb, GLES20.GL_STATIC_DRAW);
        } else {
            vboCol = 0;
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    void bindPos(int aPos) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aPos);
    }

    void bindPosColor(int aPos, int aCol) {
        bindPos(aPos);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboCol);
        GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aCol);
    }

    void draw() {
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count);
    }
}
