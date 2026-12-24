package com.ungurenko.elkarunner;

/** Local bounds over an unchanged, contiguous range of triangle indices. */
final class MeshBounds {
    private float minX = Float.POSITIVE_INFINITY, minY = minX, minZ = minX;
    private float maxX = Float.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;

    MeshBounds(MeshBuilder b, int start, int end) {
        float[] p = b.posArray();
        short[] indices = b.idxArray();
        for (int i = start; i < end; i++) {
            int v = (indices[i] & 65535) * 3;
            minX = Math.min(minX, p[v]);
            minY = Math.min(minY, p[v+1]);
            minZ = Math.min(minZ, p[v+2]);
            maxX = Math.max(maxX, p[v]);
            maxY = Math.max(maxY, p[v+1]);
            maxZ = Math.max(maxZ, p[v+2]);
        }
    }

    // Reject only if every corner lies outside the same clip plane.
    // Bent slope sections use translation only. Their shader adds 0..sweep to X.
    boolean visible(float[] m, float sweep) {
        float lo = minX + Math.min(0, sweep), hi = maxX + Math.max(0, sweep);
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                float x = m[3] + sign * m[axis];
                float y = m[7] + sign * m[axis+4];
                float z = m[11] + sign * m[axis+8];
                float w = m[15] + sign * m[axis+12];
                if (w + x * (x < 0 ? lo : hi) + y * (y < 0 ? minY : maxY)
                        + z * (z < 0 ? minZ : maxZ) < -.05f) return false;
            }
        }
        return true;
    }
}
