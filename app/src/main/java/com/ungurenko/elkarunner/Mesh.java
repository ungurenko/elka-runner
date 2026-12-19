package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** GPU mesh: three float VBOs (pos/normal/colour) and a short index buffer. Must be built on the GL thread. */
final class Mesh {
    final int vboPos, vboNorm, vboCol, ibo;
    final int indexCount;

    Mesh(MeshBuilder b) {
        indexCount = b.indexCount();
        int[] ids = new int[4];
        GLES20.glGenBuffers(4, ids, 0);
        vboPos = ids[0];
        vboNorm = ids[1];
        vboCol = ids[2];
        ibo = ids[3];

        FloatBuffer pos = floatBuffer(b.posArray(), b.vertexCount() * 3);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, pos.capacity() * 4, pos, GLES20.GL_STATIC_DRAW);

        FloatBuffer norm = floatBuffer(b.normArray(), b.vertexCount() * 3);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboNorm);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, norm.capacity() * 4, norm, GLES20.GL_STATIC_DRAW);

        FloatBuffer col = floatBuffer(b.colArray(), b.vertexCount() * 4);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboCol);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, col.capacity() * 4, col, GLES20.GL_STATIC_DRAW);

        ShortBuffer idx = shortBuffer(b.idxArray(), b.indexCount());
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idx.capacity() * 2, idx, GLES20.GL_STATIC_DRAW);

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    static FloatBuffer floatBuffer(float[] src, int count) {
        ByteBuffer bb = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(src, 0, count);
        fb.position(0);
        return fb;
    }

    static ShortBuffer shortBuffer(short[] src, int count) {
        ByteBuffer bb = ByteBuffer.allocateDirect(count * 2).order(ByteOrder.nativeOrder());
        ShortBuffer sb = bb.asShortBuffer();
        sb.put(src, 0, count);
        sb.position(0);
        return sb;
    }

    void bind(int aPos, int aNorm, int aCol) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        if (aNorm >= 0) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboNorm);
            GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glEnableVertexAttribArray(aNorm);
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboCol);
        GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
    }

    void draw() {
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0);
    }
}
