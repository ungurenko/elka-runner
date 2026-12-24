package com.ungurenko.elkarunner;

final class RenderCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void run() {
        MeshBuilder mesh = new MeshBuilder();
        mesh.vertex(-.5f,-.5f,0,0,0,1,1,1,1,1);
        mesh.vertex(.5f,-.5f,0,0,0,1,1,1,1,1);
        mesh.vertex(0,.5f,0,0,0,1,1,1,1,1);
        mesh.tri(0,1,2);
        MeshBounds b = new MeshBounds(mesh, 0, 3);
        float[] clip = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        check(b.visible(clip,0), "center");
        for (int axis=0; axis<3; axis++) {
            for (int sign : new int[]{-1, 1}) {
                clip[12+axis] = sign*2;
                check(!b.visible(clip,0), "outside clip");
                if (axis == 0) check(b.visible(clip,-2*sign), "fork bend");
                clip[12+axis] = sign;
                check(b.visible(clip,0), "touch clip");
                clip[12+axis] = 0;
            }
        }
        RideStats stats = new RideStats();
        stats.reset();
        String empty = stats.summary();
        for (int i=0; i<50; i++) stats.record(20_000_000,1920,1080);
        for (int i=0; i<25; i++) stats.record(40_000_000,1920,1080);
        String result = stats.summary().replace(',', '.');
        check(result.contains("1920×1080") && result.contains("37.5") && result.contains("25.0"), "real intervals");
        stats.record(20_000_000,1280,720);
        check(stats.summary().equals(empty), "resolution change");
        stats.record(1_200_000_000,1280,720);
        check(!stats.summary().equals(empty), "long frame");
        stats.reset();
        check(stats.summary().equals(empty), "restart");
    }
}
