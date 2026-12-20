package com.ungurenko.elkarunner;

/** Track coordinates are lateral offset and downhill distance. Only rendering
 * maps them to world X/Y. Each loop descends another 102.4 metres. */
final class Course {
    static final int SECTIONS = 4;
    private static final float STEP = 40f;
    private static final float[] LINE = {0, 3, 17, 9, -9, -17, -16, -14, -3, 14, 8, -9, -18, -6, 12, 4};
    private static final float[] RELIEF = {0, 1, -3, -6, -2, 1, 0, -1, -5, -4, 0, 3, -1, -5, -3, 0};

    private Course() {}

    // Periodic Catmull-Rom interpolation. Return the derivative for board pitch and heading.
    private static float sample(float[] values, float s, boolean derivative) {
        float u = s / STEP;
        int i = (int)Math.floor(u);
        float t = u - i;
        int n = values.length;
        i = Math.floorMod(i,n);
        float a = values[(i+n-1)%n], b = values[i], c = values[(i+1)%n], d = values[(i+2)%n];
        float m = (c-a)*.5f, p = a-2.5f*b+2*c-.5f*d, q = .5f*(d-a+3*(b-c));
        return derivative ? (m+t*(2*p+3*t*q))/STEP : b+t*(m+t*(p+t*q));
    }

    static float x(float s) { return sample(LINE,s,false); }
    static float lift(float s) { return sample(RELIEF,s,false); }
    static float turn(float s) { return sample(LINE,s,true); }
    static float rise(float s) { return sample(RELIEF,s,true); }
    static float grade(float s) { return rise(s)-WorldBuilder.SLOPE; }
    static int section(int k) { return Math.floorMod(k, SECTIONS); }

    static boolean lodge(int k, int side) {
        int section = section(k);
        return (section==0 && side<0) || (section==3 && side>0);
    }

    static void bend(MeshBuilder b, int section) {
        float[] pos=b.posArray(), norm=b.normArray(), color=b.colArray();
        for (int i=0;i<b.vertexCount();i++) {
            int v=3*i;
            float s=section*WorldBuilder.SECTION_LEN-pos[v+2];
            // Reserve negative material values below -1 for the original snow coordinate.
            if (color[4*i+3]<0) color[4*i+3]=-64-pos[v];
            pos[v]+=x(s);
            pos[v+1]+=lift(s);
            norm[v+2]+=turn(s)*norm[v]+rise(s)*norm[v+1];
        }
    }
}
