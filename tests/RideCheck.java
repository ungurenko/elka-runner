package com.ungurenko.elkarunner;

final class RideCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void inputs() {
        RideInput input = new RideInput();
        RideInput.Frame f = new RideInput.Frame();
        input.key(-1, true);
        input.key(1, true);
        input.read(f);
        check(f.steer == 1 && f.impulse == 1, "last press wins");
        input.key(1, false);
        input.read(f);
        check(f.steer == -1 && f.impulse == -1, "restore held key");
        input.clear();
        input.axes(.4f, -1);
        input.read(f);
        check(f.impulse == -1 && f.steer == -1, "hat edge");
        input.key(-1, true);
        input.read(f);
        check(f.impulse == 0, "duplicate key/hat");
        input.key(-1, false);
        input.axes(.4f, 0);
        input.read(f);
        check(f.steer == .4f && f.impulse == 0, "restore stick");
        input.axes(0, 1);
        input.axes(0, 0);
        input.jump();
        input.jump();
        input.read(f);
        check(f.jump && f.steer == 0 && f.impulse == 1, "between frames");
        input.read(f);
        check(f.jump && f.impulse == 0, "second press");
        input.jump();
        input.clear();
        input.read(f);
        check(!f.jump && f.steer == 0 && f.impulse == 0, "pause");
        check(PadInput.steering(.15f,.16f) == 0 && PadInput.steering(-1,.16f) == -1, "stick range");
    }

    static void run() {
        inputs();
        for (int fps : new int[]{10,20,30,60,120}) {
            float dt = 1f / fps;
            GameState s = new GameState(null, null);
            s.reset(1);
            for (int i=0; i<fps; i++) s.update(dt,0,i==0?1:0,false);
            float tap = s.x;
            check(Math.abs(tap-.54f) < .01f, "tap");
            s.reset(1);
            for (int i=0; i<fps/2; i++) s.update(dt,1,i==0?1:0,false);
            float end = s.x;
            for (int i=0; i<fps; i++) s.update(dt,0,0,false);
            check(Math.abs(s.x-end-1.355f) < .01f, "release");
            System.out.printf("%d fps tap %.3f coast %.3f%n", fps,tap,s.x-end);
            s.reset(1);
            for (int i=0; i<fps/2; i++) s.update(dt,1,i==0?1:0,false);
            s.update(dt,-1,-1,false);
            check(s.vx < 0 && s.x < end, "reverse on first frame");
            s.reset(1);
            s.update(dt,0,0,true);
            check(!s.grounded && !s.trickActive, "single jump");
            s.update(dt,0,0,true);
            float spin = 0;
            for (int i=0; i<fps && !s.grounded; i++) {
                spin = Math.max(spin, s.visualSpin());
                s.update(dt,0,0,false);
            }
            check(s.grounded && s.impact > 0 && s.tricks == 1 && spin > 5, "early double tap");
            s.reset(1);
            s.update(.1f, 0, 0, true);
            for (int i=0; i<4; i++) s.update(.1f,0,0,false);
            s.update(dt,0,0,true);
            check(s.visualSpin() == 0, "late tuck");
            for (int i=0; i<fps; i++) s.update(dt,0,0,false);
            check(s.tricks == 0, "no points for tuck");
            s.reset(1);
            check(s.lean == 0 && s.compression() == 0 && s.visualSpin() == 0, "clean restart");
        }
    }
}
