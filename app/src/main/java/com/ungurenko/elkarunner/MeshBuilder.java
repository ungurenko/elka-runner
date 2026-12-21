package com.ungurenko.elkarunner;

import java.util.Arrays;

/** Builds vertex-coloured triangle meshes (pos, normal, rgba where alpha carries gloss, short indices). */
final class MeshBuilder {
    private float gloss = 0.10f;
    private float[] pos = new float[3 * 256];
    private float[] norm = new float[3 * 256];
    private float[] col = new float[4 * 256];
    private short[] idx = new short[256];
    private int vCount = 0;
    private int iCount = 0;

    MeshBuilder copy() {
        MeshBuilder b=new MeshBuilder();
        b.vCount=vCount;
        b.iCount=iCount;
        b.pos=Arrays.copyOf(pos,vCount*3);
        b.norm=Arrays.copyOf(norm,vCount*3);
        b.col=Arrays.copyOf(col,vCount*4);
        b.idx=idx;
        return b;
    }

    int vertexCount() { return vCount; }
    int indexCount() { return iCount; }
    float[] posArray() { return pos; }
    float[] normArray() { return norm; }
    float[] colArray() { return col; }
    short[] idxArray() { return idx; }

    private void ensureVertex(int extra) {
        if ((vCount + extra) * 3 > pos.length) {
            int cap = Math.max((vCount + extra) * 3, pos.length * 2);
            pos = Arrays.copyOf(pos, cap);
            norm = Arrays.copyOf(norm, cap);
        }
        if ((vCount + extra) * 4 > col.length) {
            col = Arrays.copyOf(col, Math.max((vCount + extra) * 4, col.length * 2));
        }
    }

    private void ensureIndex(int extra) {
        if (iCount + extra > idx.length) idx = Arrays.copyOf(idx, Math.max(iCount + extra, idx.length * 2));
    }

    void gloss(float g) { gloss = g; }

    int vertex(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b, float a) {
        ensureVertex(1);
        int i = vCount++;
        pos[i * 3] = x; pos[i * 3 + 1] = y; pos[i * 3 + 2] = z;
        norm[i * 3] = nx; norm[i * 3 + 1] = ny; norm[i * 3 + 2] = nz;
        col[i * 4] = r; col[i * 4 + 1] = g; col[i * 4 + 2] = b; col[i * 4 + 3] = gloss;
        return i;
    }

    void tri(int a, int b, int c) {
        ensureIndex(3);
        idx[iCount++] = (short) a; idx[iCount++] = (short) b; idx[iCount++] = (short) c;
    }

    void quad(int a, int b, int c, int d) { tri(a, b, c); tri(a, c, d); }

    static void tp(float[] m, float x, float y, float z, float[] o) {
        o[0] = m[0] * x + m[4] * y + m[8] * z + m[12];
        o[1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        o[2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    }

    static void tn(float[] m, float x, float y, float z, float[] o) {
        float nx = m[0] * x + m[4] * y + m[8] * z;
        float ny = m[1] * x + m[5] * y + m[9] * z;
        float nz = m[2] * x + m[6] * y + m[10] * z;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-8f) l = 1f;
        o[0] = nx / l; o[1] = ny / l; o[2] = nz / l;
    }

    private void face(float[] m, float nx, float ny, float nz,
                      float ax, float ay, float az, float bx, float by, float bz,
                      float cx, float cy, float cz, float dx, float dy, float dz,
                      float r, float g, float b) {
        float[] p = {ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz};
        if (m != null) {
            float[] o = new float[3];
            for (int i = 0; i < 4; i++) {
                int k = i * 3;
                tp(m, p[k], p[k + 1], p[k + 2], o);
                p[k] = o[0]; p[k + 1] = o[1]; p[k + 2] = o[2];
            }
            tn(m, nx, ny, nz, o);
            nx = o[0]; ny = o[1]; nz = o[2];
        }
        int i0 = vertex(p[0], p[1], p[2], nx, ny, nz, r, g, b, 1f);
        int i1 = vertex(p[3], p[4], p[5], nx, ny, nz, r, g, b, 1f);
        int i2 = vertex(p[6], p[7], p[8], nx, ny, nz, r, g, b, 1f);
        int i3 = vertex(p[9], p[10], p[11], nx, ny, nz, r, g, b, 1f);
        quad(i0, i1, i2, i3);
    }

    void box(float[] m, float cx, float cy, float cz, float sx, float sy, float sz, float r, float g, float b) {
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        float x0 = cx - hx, x1 = cx + hx, y0 = cy - hy, y1 = cy + hy, z0 = cz - hz, z1 = cz + hz;
        face(m, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b);
        face(m, 0, 0, -1, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b);
        face(m, 1, 0, 0, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b);
        face(m, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b);
        face(m, 0, 1, 0, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b);
        face(m, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b);
    }

    void box(float cx, float cy, float cz, float sx, float sy, float sz, float r, float g, float b) {
        box(null, cx, cy, cz, sx, sy, sz, r, g, b);
    }

    void beam(float x1, float y1, float z1, float x2, float y2, float z2,
              float wa, float wb, float r, float g, float b) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) return;
        dx /= len; dy /= len; dz /= len;
        float rx, ry, rz;
        if (Math.abs(dy) > 0.92f) { rx = 1; ry = 0; rz = 0; } else { rx = 0; ry = 1; rz = 0; }
        float sx = dy * rz - dz * ry, sy = dz * rx - dx * rz, sz = dx * ry - dy * rx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) sl = 1f;
        sx /= sl; sy /= sl; sz /= sl;
        float ux = sy * dz - sz * dy, uy = sz * dx - sx * dz, uz = sx * dy - sy * dx;
        float[] m = {
                sx, sy, sz, 0,
                ux, uy, uz, 0,
                dx, dy, dz, 0,
                (x1 + x2) * 0.5f, (y1 + y2) * 0.5f, (z1 + z2) * 0.5f, 1
        };
        box(m, 0, 0, 0, wa, wb, len, r, g, b);
    }

    /** rings: {radiusFactor, heightFactor, r, g, b, [gloss]}, bottom to top; radiusFactor 0 = apex. */
    void coneRings(float cx, float baseY, float cz, float radius, float height, int segs, float[][] rings) {
        int nr = rings.length;
        int[] start = new int[nr];
        boolean[] apex = new boolean[nr];
        float savedGloss = gloss;
        for (int j = 0; j < nr; j++) {
            float rf = rings[j][0], hf = rings[j][1];
            gloss = rings[j].length > 5 ? rings[j][5] : savedGloss;
            start[j] = vCount;
            if (rf <= 0.0001f) {
                apex[j] = true;
                vertex(cx, baseY + height * hf, cz, 0, 1, 0, rings[j][2], rings[j][3], rings[j][4], 1f);
            } else {
                for (int i = 0; i <= segs; i++) {
                    double a = Math.PI * 2 * i / segs;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    float nx = ca * height, ny = radius, nz = sa * height;
                    float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    nx /= nl; ny /= nl; nz /= nl;
                    vertex(cx + ca * radius * rf, baseY + height * hf, cz + sa * radius * rf,
                            nx, ny, nz, rings[j][2], rings[j][3], rings[j][4], 1f);
                }
            }
        }
        gloss = savedGloss;
        for (int j = 0; j < nr - 1; j++) {
            if (apex[j]) continue;
            for (int i = 0; i < segs; i++) {
                int a = start[j] + i, b = start[j] + i + 1;
                if (apex[j + 1]) {
                    tri(a, b, start[j + 1]);
                } else {
                    int c = start[j + 1] + i, d = c + 1;
                    quad(a, b, d, c);
                }
            }
        }
    }

    void cone(float cx, float baseY, float cz, float radius, float height, int segs,
              float r0, float g0, float b0, float r1, float g1, float b1) {
        float[][] rings = {
                {1f, 0f, r0, g0, b0},
                {0.55f, 0.45f, (r0 + r1) * 0.5f, (g0 + g1) * 0.5f, (b0 + b1) * 0.5f},
                {0f, 1f, r1, g1, b1}
        };
        coneRings(cx, baseY, cz, radius, height, segs, rings);
    }

    void cylinder(float cx, float baseY, float cz, float rBot, float rTop, float h, int segs, float r, float g, float b) {
        int sideStart = vCount;
        for (int ringIdx = 0; ringIdx < 2; ringIdx++) {
            float rr = ringIdx == 0 ? rBot : rTop;
            float yy = baseY + (ringIdx == 0 ? 0 : h);
            for (int i = 0; i <= segs; i++) {
                double a = Math.PI * 2 * i / segs;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                float ny = (rBot - rTop) / Math.max(0.001f, h);
                float nx = ca, nz = sa;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                vertex(cx + ca * rr, yy, cz + sa * rr, nx / nl, ny / nl, nz / nl, r, g, b, 1f);
            }
        }
        for (int i = 0; i < segs; i++) {
            int va = sideStart + i, vb = va + 1, vc = va + segs + 1, vd = vc + 1;
            quad(va, vb, vd, vc);
        }
        // top cap
        int cTop = vertex(cx, baseY + h, cz, 0, 1, 0, r, g, b, 1f);
        int capStart = vCount;
        for (int i = 0; i <= segs; i++) {
            double a = Math.PI * 2 * i / segs;
            vertex(cx + (float) Math.cos(a) * rTop, baseY + h, cz + (float) Math.sin(a) * rTop, 0, 1, 0, r, g, b, 1f);
        }
        for (int i = 0; i < segs; i++) tri(cTop, capStart + i, capStart + i + 1);
    }

    void sphere(float cx, float cy, float cz, float rx, float ry, float rz, int segs, int rings,
                float r, float g, float b) {
        int base = vCount;
        for (int j = 0; j <= rings; j++) {
            double phi = Math.PI * j / rings;
            float sp = (float) Math.sin(phi), cp = (float) Math.cos(phi);
            for (int i = 0; i <= segs; i++) {
                double th = Math.PI * 2 * i / segs;
                float x = (float) (Math.cos(th) * sp), z = (float) (Math.sin(th) * sp), y = cp;
                float nx = x / rx, ny = y / ry, nz = z / rz;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nl < 1e-6f) nl = 1f;
                vertex(cx + x * rx, cy + y * ry, cz + z * rz, nx / nl, ny / nl, nz / nl, r, g, b, 1f);
            }
        }
        for (int j = 0; j < rings; j++) {
            for (int i = 0; i < segs; i++) {
                int a = base + j * (segs + 1) + i;
                int b2 = a + 1;
                int c = a + segs + 1;
                int d = c + 1;
                quad(a, b2, d, c);
            }
        }
    }

    void octahedron(float cx, float cy, float cz, float rx, float ry, float rz, float[] cb, float[] ct) {
        float[] top = {cx, cy + ry, cz};
        float[] bot = {cx, cy - ry, cz};
        float[] east = {cx + rx, cy, cz};
        float[] west = {cx - rx, cy, cz};
        float[] front = {cx, cy, cz + rz};
        float[] back = {cx, cy, cz - rz};
        float[] eq = {(cb[0] + ct[0]) * 0.5f, (cb[1] + ct[1]) * 0.5f, (cb[2] + ct[2]) * 0.5f};
        octFace(top, front, east, ct, eq, eq);
        octFace(top, west, front, ct, eq, eq);
        octFace(top, back, west, ct, eq, eq);
        octFace(top, east, back, ct, eq, eq);
        octFace(bot, east, front, cb, eq, eq);
        octFace(bot, front, west, cb, eq, eq);
        octFace(bot, west, back, cb, eq, eq);
        octFace(bot, back, east, cb, eq, eq);
    }

    private void octFace(float[] a, float[] b, float[] c, float[] ca, float[] cb, float[] cc) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-8f) nl = 1f;
        nx /= nl; ny /= nl; nz /= nl;
        int i0 = vertex(a[0], a[1], a[2], nx, ny, nz, ca[0], ca[1], ca[2], 1f);
        int i1 = vertex(b[0], b[1], b[2], nx, ny, nz, cb[0], cb[1], cb[2], 1f);
        int i2 = vertex(c[0], c[1], c[2], nx, ny, nz, cc[0], cc[1], cc[2], 1f);
        tri(i0, i1, i2);
    }

    /** 3D five-pointed star in the XY plane, centred at (cx,cy,cz). */
    void star(float cx, float cy, float cz, float rOut, float rIn, float thickness, float r, float g, float b) {
        float hz = thickness * 0.5f;
        float[] px = new float[10], py = new float[10];
        for (int k = 0; k < 10; k++) {
            double a = Math.PI / 2 + k * Math.PI / 5;
            float rad = (k % 2 == 0) ? rOut : rIn;
            px[k] = cx + (float) Math.cos(a) * rad;
            py[k] = cy + (float) Math.sin(a) * rad;
        }
        float cr = Math.min(1f, r * 0.55f + 0.5f), cg = Math.min(1f, g * 0.55f + 0.5f), cbl = Math.min(1f, b * 0.55f + 0.5f);
        int cf = vertex(cx, cy, cz + hz * 2.2f, 0, 0, 1, cr, cg, cbl, 1f);
        int cb = vertex(cx, cy, cz - hz * 2.2f, 0, 0, -1, cr, cg, cbl, 1f);
        int[] f = new int[10], bk = new int[10];
        for (int k = 0; k < 10; k++) {
            float colR = (k % 2 == 0) ? r : r * 0.86f;
            float colG = (k % 2 == 0) ? g : g * 0.86f;
            float colB = (k % 2 == 0) ? b : b * 0.86f;
            f[k] = vertex(px[k], py[k], cz + hz, 0, 0, 1, colR, colG, colB, 1f);
            bk[k] = vertex(px[k], py[k], cz - hz, 0, 0, -1, colR, colG, colB, 1f);
        }
        for (int k = 0; k < 10; k++) {
            int n = (k + 1) % 10;
            tri(cf, f[k], f[n]);
            tri(cb, bk[n], bk[k]);
            float nx = (px[k] + px[n]) * 0.5f - cx, ny = (py[k] + py[n]) * 0.5f - cy;
            float nl = (float) Math.sqrt(nx * nx + ny * ny);
            if (nl < 1e-6f) nl = 1f;
            nx /= nl; ny /= nl;
            int e0 = vertex(px[k], py[k], cz + hz, nx, ny, 0, r * 0.52f, g * 0.23f, b * 0.08f, 1f);
            int e1 = vertex(px[n], py[n], cz + hz, nx, ny, 0, r * 0.52f, g * 0.23f, b * 0.08f, 1f);
            int e2 = vertex(px[n], py[n], cz - hz, nx, ny, 0, r * 0.52f, g * 0.23f, b * 0.08f, 1f);
            int e3 = vertex(px[k], py[k], cz - hz, nx, ny, 0, r * 0.52f, g * 0.23f, b * 0.08f, 1f);
            quad(e0, e1, e2, e3);
        }
    }
}
