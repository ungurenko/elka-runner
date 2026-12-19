package com.ungurenko.elkarunner;

import android.opengl.GLES20;

import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** Textured mesh (pos + uv + short indices). */
final class TexMesh {
    final int vboPos, vboUV, ibo;
    final int indexCount;

    TexMesh(float[] pos, int posCount, float[] uv, int uvCount, short[] idx, int idxCount) {
        indexCount = idxCount;
        int[] ids = new int[3];
        GLES20.glGenBuffers(3, ids, 0);
        vboPos = ids[0];
        vboUV = ids[1];
        ibo = ids[2];

        FloatBuffer pb = Mesh.floatBuffer(pos, posCount);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, pb.capacity() * 4, pb, GLES20.GL_STATIC_DRAW);

        FloatBuffer ub = Mesh.floatBuffer(uv, uvCount);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, ub.capacity() * 4, ub, GLES20.GL_STATIC_DRAW);

        ShortBuffer ib = Mesh.shortBuffer(idx, idxCount);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 2, ib, GLES20.GL_STATIC_DRAW);

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    void bind(int aPos, int aUV) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboUV);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
    }

    void draw() {
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0);
    }
}
