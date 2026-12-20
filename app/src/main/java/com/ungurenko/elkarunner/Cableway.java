package com.ungurenko.elkarunner;

/** Cross-valley lift. Both the suspended cabins and the cable use the same sag. */
final class Cableway {
    static final int SECTION = 3;
    static final float CROSSING = 95f;
    static final float HALF_SPAN = 23f;
    static final float LANE = 2.45f;
    private static final float EXTENT = 96f;

    private Cableway() {}

    static float height(float x) {
        float u = Math.abs(x) / HALF_SPAN;
        return 12.6f + (u < 1 ? 2.8f*u*u : 2.8f + 6*(u-1));
    }

    static float position(int slot, int direction, float time) {
        return direction * ((slot*32 + time*4.1f) % (2*EXTENT) - EXTENT);
    }

    static MeshBuilder line() {
        MeshBuilder b = new MeshBuilder();
        b.gloss(.26f);
        for (int side : new int[]{-1,1}) {
            float x=side*HALF_SPAN;
            b.cylinder(x,-5,0,.82f,.47f,20,10,.065f,.13f,.19f);
            b.cylinder(x,-3,0,1.04f,.93f,6,10,.9f,.12f,.03f);
            b.box(x,14.68f,0,1.1f,.6f,7,.065f,.12f,.19f);
            for (int d : new int[]{-1,1}) {
                b.beam(x,11,0,x,14.5f,d*2.7f,.22f,.22f,.09f,.16f,.2f);
                b.box(x,15.1f,d*LANE,2.4f,.36f,.51f,.28f,.37f,.49f);
            }
            b.box(x,15.1f,0,1.3f,.23f,6.9f,.97f,.99f,1);
            float z=side*LANE;
            for (int i=-48;i<48;i++) {
                float a=i*2, c=a+2;
                b.beam(a,height(a),z,c,height(c),z,.085f,.085f,.023f,.047f,.084f);
            }
        }
        return b;
    }

    static MeshBuilder cabin() {
        MeshBuilder b = new MeshBuilder();
        b.gloss(.37f);
        b.box(0,0,0,.91f,.23f,.31f,.08f,.12f,.16f);
        b.beam(0,0,0,0,-1.23f,0,.13f,.17f,.095f,.13f,.17f);
        b.box(0,-1.29f,0,2.9f,.24f,2.4f,.81f,.045f,.018f);
        b.box(0,-1.13f,0,2.75f,.14f,2.24f,.97f,.98f,1);
        b.box(0,-3.22f,0,2.78f,.94f,2.22f,.97f,.055f,.018f);
        b.box(0,-3.74f,0,2.41f,.15f,1.92f,.025f,.055f,.12f);
        b.box(0,-2.87f,0,2.8f,.12f,2.24f,1,.86f,.55f);
        b.gloss(.78f);
        b.box(0,-2.06f,0,2.65f,1.36f,2.1f,.036f,.18f,.31f);
        for(int d:new int[]{-1,1}) {
            b.gloss(.22f);
            for(int j=-1;j<=1;j++)
                b.box(1.31f*j,-2.07f,d*1.05f,.1f,1.41f,.11f,.026f,.049f,.096f);
            b.box(0,-1.57f,d*1.063f,2.52f,.14f,.02f,.25f,.53f,.72f);
            b.gloss(1);
            b.box(d*1.13f,-3.29f,0,.19f,.17f,2.27f,1,.67f,.18f);
        }
        return b;
    }
}
