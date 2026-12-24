package com.ungurenko.elkarunner;

/** UI thread writes edges, GL thread takes one coherent snapshot per frame. */
final class RideInput {
    private boolean left, right;
    private int latest, hat;
    private float stick, pendingTurn;
    private int jumps;

    private int direction() {
        if (left && right) return latest;
        return left ? -1 : right ? 1 : hat;
    }

    synchronized void key(int side, boolean down) {
        int before = direction();
        if (side < 0) left = down;
        else right = down;
        if (down) latest = side;
        if (direction() != before && direction() != 0) pendingTurn = direction();
    }

    synchronized void axes(float x, float hatX) {
        int before = direction();
        stick = x;
        hat = Math.abs(hatX) > .5f ? (hatX > 0 ? 1 : -1) : 0;
        if (direction() != before && direction() != 0) pendingTurn = direction();
    }

    synchronized void jump() { jumps = Math.min(2, jumps + 1); }

    synchronized void clear() {
        left = right = false;
        latest = hat = jumps = 0;
        pendingTurn = stick = 0;
    }

    static final class Frame {
        float steer, impulse;
        boolean jump;
    }

    synchronized void read(Frame frame) {
        int dir = direction();
        frame.steer = dir == 0 ? stick : dir;
        frame.impulse = pendingTurn;
        pendingTurn = 0;
        frame.jump = jumps > 0;
        if (frame.jump) jumps--;
    }
}
