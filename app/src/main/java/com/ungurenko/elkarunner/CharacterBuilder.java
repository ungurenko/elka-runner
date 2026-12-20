package com.ungurenko.elkarunner;

/** Procedural snowboard and obstacle models. */
final class CharacterBuilder {
    private CharacterBuilder() {}

    static MeshBuilder buildBoard() {
        MeshBuilder b = new MeshBuilder();
        snowboard(b);
        return b;
    }

    /** Cross sections of the waist, sidecut and rounded, raised twin tips. */
    private static void snowboard(MeshBuilder b) {
        float[] z = {0, 0.53f, 0.60f, 0.68f, 0.78f, 0.92f, 1.08f, 1.20f, 1.30f, 1.35f};
        float[] w = {0.25f, 0.264f, 0.27f, 0.275f, 0.28f, 0.284f, 0.28f, 0.255f, 0.185f, 0.085f};
        float[] y = {0, 0, 0, 0, 0, 0.015f, 0.055f, 0.113f, 0.18f, 0.23f};
        for (int end : new int[]{-1, 1}) {
            for (int i = 1; i < z.length; i++) {
                float a = z[i-1]*end, c = z[i]*end;
                float u = w[i-1], v = w[i], lo = y[i-1]+0.015f, hi = y[i]+0.015f;
                float tilt = (lo-hi)/(c-a);
                boolean gold = i == 2 || i >= 7;
                b.gloss(0.52f);
                for (int face : new int[]{-1, 1}) {
                    float d = face > 0 ? 0.10f : 0;
                    rampQuad(b, 0,face,face*tilt, -u,lo+d,a, u,lo+d,a, v,hi+d,c, -v,hi+d,c,
                            gold ? 1f : 0.02f, gold ? 0.69f : i == 3 ? 0.11f : 0.65f,
                            gold ? 0.03f : i == 3 ? 0.23f : 0.84f);
                }
                for (int side : new int[]{-1, 1}) {
                    rampQuad(b, side,0,0, side*u,lo,a, side*u,lo+0.10f,a,
                            side*v,hi+0.10f,c, side*v,hi,c, 0.045f,0.12f,0.22f);
                }
                if (i == z.length-1) rampQuad(b, 0,0,end, -v,hi,c, v,hi,c,
                        v,hi+0.10f,c, -v,hi+0.10f,c, 0.045f,0.12f,0.22f);
            }
            // Mountain insignia on the base.
            rampQuad(b, 0,-1,0, 0,0.012f,0.39f, end*0.19f,0.012f,-0.09f,
                    end*0.19f,0.012f,-0.32f, 0,0.012f,0.15f, 1,1,1);
        }
    }

    static final float RAMP_W = 3.6f;
    static final float RAMP_LEN = 5.2f;
    static final float RAMP_H = 1.45f;

    // Local +Z points downhill. The deck, contact point and board tangent use
    // horizontal distances so the exit stays exactly at the launch coordinate.
    static float lift(float z) {
        float t = Math.max(0, Math.min(1, .5f + z/RAMP_LEN));
        return RAMP_H * t * t * (1.45f - .45f*t);
    }

    static float grade(float z) {
        float t = Math.max(0, Math.min(1, .5f + z/RAMP_LEN));
        return RAMP_H/RAMP_LEN * t * (2.9f - 1.35f*t) - WorldBuilder.SLOPE;
    }

    private static float deck(float z) {
        return lift(z) - z*WorldBuilder.SLOPE;
    }

    static MeshBuilder buildRamp() {
        MeshBuilder b = new MeshBuilder();
        float w = RAMP_W/2, l = RAMP_LEN/2;
        float[] bands = {0, w-.29f, w-.22f, w-.08f, w};
        float[][] paint = {{.92f,.98f,1}, {.018f,.12f,.28f}, {1,.34f,.035f}, {.035f,.09f,.19f}};
        for (int side : new int[]{-1,1}) {
            for (int i=0; i<24; i++) {
                float a = -l + RAMP_LEN*i/24, c = -l + RAMP_LEN*(i+1)/24;
                float y = deck(a), h = deck(c), g = grade((a+c)*.5f);
                float ny = 1/(float)Math.sqrt(1+g*g);
                for (int j=0; j<4; j++) {
                    float x = side*bands[j], u = side*bands[j+1];
                    float[] color = paint[j];
                    if (j==2 && (i%6)<2) color = paint[0];
                    b.gloss(j==0 ? -.20f : j==2 && i%6>=2 ? 1f : .38f);
                    rampQuad(b,0,ny,-g*ny, x,y,a, x,h,c, u,h,c, u,y,a,
                            color[0],color[1],color[2]);
                }
                // Packed snow shoulders flare out under the contrasting lip.
                float x = side*w, u = x+side*.08f;
                b.gloss(.32f);
                rampQuad(b,side,.35f,0,x,y,a,x,h,c,u,h-.12f,c,u,y-.12f,a,.04f,.20f,.34f);
                b.gloss(.21f);
                rampQuad(b,side,.46f,0,u,y-.12f,a,u,h-.12f,c,
                        u+side*.48f*lift(c),-c*WorldBuilder.SLOPE-.14f,c,
                        u+side*.48f*lift(a),-a*WorldBuilder.SLOPE-.14f,a,.78f,.89f,1);
            }
            // Segmented paint follows the curve without clipping through the deck.
            for (float start : new float[]{-1.94f,-.56f,.82f}) {
                for (int i=0; i<8; i++) {
                    float x = side*1.12f*(1-i/8f), u = side*1.12f*(1-(i+1)/8f);
                    float a = start+i*.10f, c = a+.10f, e = .39f;
                    b.gloss(.14f);
                    rampQuad(b,0,1,-grade(a),x,deck(a)+.014f,a,u,deck(c)+.014f,c,
                            u,deck(c+e)+.014f,c+e,x,deck(a+e)+.014f,a+e,.014f,.34f,.53f);
                }
            }
            // Padded gate with an outward swept pennant and a luminous cap.
            float x = side*(w+.11f), z = l-.22f, y = deck(z);
            b.gloss(.32f);
            b.cylinder(x,y-.45f,z,.13f,.115f,1.05f,10,.025f,.09f,.2f);
            b.cylinder(x,y+.58f,z,.06f,.045f,1.07f,8,1,.92f,.75f);
            b.cylinder(x,y+.29f,z,.134f,.13f,.16f,10,1,.27f,.04f);
            b.gloss(1);
            b.sphere(x,y+1.66f,z,.092f,.092f,.092f,8,5,1,.59f,.16f);
            b.gloss(.12f);
            for (int j=0;j<4;j++) {
                float a=j*.24f, c=a+.24f;
                float za=z+.09f*(j%2), zc=z+.09f*((j+1)%2);
                rampQuad(b,0,0,-1,x+side*a,y+.84f+.42f*a,za,x+side*a,y+1.57f-.17f*a,za,
                        x+side*c,y+1.57f-.17f*c,zc,x+side*c,y+.84f+.42f*c,zc,
                        1,j==1?.97f:.22f,j==1?.91f:.024f);
            }
        }
        b.gloss(.24f);
        float bottom = -l*WorldBuilder.SLOPE-.14f;
        rampQuad(b,0,0,1,-w-.78f,bottom,l,w+.78f,bottom,l,w,deck(l),l,-w,deck(l),l,.46f,.68f,.89f);
        return b;
    }

    private static void rampQuad(MeshBuilder b, float nx, float ny, float nz,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float cx, float cy, float cz, float dx, float dy, float dz,
                                 float r, float g, float bl) {
        int i0 = b.vertex(ax, ay, az, nx, ny, nz, r, g, bl, 1f);
        int i1 = b.vertex(bx, by, bz, nx, ny, nz, r, g, bl, 1f);
        int i2 = b.vertex(cx, cy, cz, nx, ny, nz, r, g, bl, 1f);
        int i3 = b.vertex(dx, dy, dz, nx, ny, nz, r, g, bl, 1f);
        b.quad(i0, i1, i2, i3);
    }

    static MeshBuilder buildIce() {
        MeshBuilder b = new MeshBuilder();
        float[] cb = {0.035f, 0.27f, 0.85f};
        float[] ct = {0.35f, 0.91f, 1.0f};
        b.gloss(0.53f);
        b.octahedron(0, 1.15f, 0, 0.46f, 1.15f, 0.46f, cb, ct);
        b.octahedron(0.44f, 0.62f, 0.05f, 0.30f, 0.72f, 0.30f, cb, ct);
        b.octahedron(-0.42f, 0.55f, -0.06f, 0.28f, 0.66f, 0.28f, cb, ct);
        // small snow base
        b.gloss(0.18f);
        b.sphere(0, 0.12f, 0, 0.85f, 0.22f, 0.7f, 10, 4, 0.93f, 0.96f, 1.0f);
        return b;
    }

    static MeshBuilder buildStar() {
        MeshBuilder b = new MeshBuilder();
        b.gloss(1f);
        b.star(0, 0, 0, 0.56f, 0.27f, 0.18f, 1.0f, 0.52f, 0.065f);
        return b;
    }

    static MeshBuilder buildShadowQuad() {
        MeshBuilder b = new MeshBuilder();
        // XZ plane quad, white vertices (tinted by uColor).
        int a = b.vertex(-0.5f, 0, -0.5f, 0, 1, 0, 1, 1, 1, 1);
        int b2 = b.vertex(0.5f, 0, -0.5f, 0, 1, 0, 1, 1, 1, 1);
        int c = b.vertex(0.5f, 0, 0.5f, 0, 1, 0, 1, 1, 1, 1);
        int d = b.vertex(-0.5f, 0, 0.5f, 0, 1, 0, 1, 1, 1, 1);
        b.quad(a, b2, c, d);
        return b;
    }
}
