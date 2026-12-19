package com.ungurenko.elkarunner;

import java.util.ArrayList;
import java.util.Random;

/** Pure gameplay state: lanes, jump, obstacles, stars, lives, score. Updated on the GL thread. */
final class GameState {
    static final float[] LANE_R = WorldBuilder.LANE_R;
    static final float TRACK_MID = WorldBuilder.TRACK_MID;

    static final int OB_SNOWMAN = 0, OB_GIFT_RED = 1, OB_GIFT_TEAL = 2, OB_ICE = 3;
    static final float OB_CLEAR_Y = 0.62f;

    interface Listener {
        void onHit();
        void onStar();
        void onGameOver();
    }

    static final class Obstacle {
        float angleAbs;
        int lane;
        int type;
        float scale;
        boolean crossed;
    }

    static final class StarItem {
        float angleAbs;
        int lane;
        boolean taken;
        float phase;
    }

    // Player state (read by renderer / HUD on other threads).
    volatile float theta = 0f;
    private float thetaAbs = 0f;
    volatile float laneR = TRACK_MID;
    float laneTargetR = TRACK_MID;
    volatile int lane = 1;
    volatile float y = 0f;
    float vy = 0f;
    boolean grounded = true;
    volatile float speed = 13f;
    volatile float distance = 0f;
    volatile int stars = 0;
    volatile int lives = 3;
    volatile int score = 0;
    volatile float invuln = 0f;
    volatile float runTime = 0f;
    volatile boolean gameOver = false;

    final ArrayList<Obstacle> obstacles = new ArrayList<>();
    final ArrayList<StarItem> starsList = new ArrayList<>();
    private float nextSpawnS = 55f;
    private final Random rnd = new Random();
    private final Sfx sfx;
    private final Listener listener;

    GameState(Sfx sfx, Listener listener) {
        this.sfx = sfx;
        this.listener = listener;
    }

    static float wrapPi(float a) {
        while (a > (float) Math.PI) a -= (float) (Math.PI * 2);
        while (a < -(float) Math.PI) a += (float) (Math.PI * 2);
        return a;
    }

    static float wrap2pi(float a) {
        while (a >= (float) (Math.PI * 2)) a -= (float) (Math.PI * 2);
        while (a < 0) a += (float) (Math.PI * 2);
        return a;
    }

    void reset() {
        theta = 0f;
        thetaAbs = 0f;
        lane = 1;
        laneR = TRACK_MID;
        laneTargetR = TRACK_MID;
        y = 0f;
        vy = 0f;
        grounded = true;
        speed = 13f;
        distance = 0f;
        stars = 0;
        lives = 3;
        score = 0;
        invuln = 0f;
        runTime = 0f;
        gameOver = false;
        obstacles.clear();
        starsList.clear();
        nextSpawnS = 55f;
        rnd.setSeed(System.nanoTime());
    }

    void update(float dt, int moveInput, boolean jumpInput) {
        if (gameOver) return;
        runTime += dt;
        if (invuln > 0f) invuln = Math.max(0f, invuln - dt);

        if (moveInput != 0) {
            int nl = Math.max(0, Math.min(2, lane + moveInput));
            if (nl != lane) {
                lane = nl;
                laneTargetR = LANE_R[lane];
                if (sfx != null) sfx.lane();
            }
        }
        laneR += (laneTargetR - laneR) * Math.min(1f, dt * 12f);

        if (jumpInput && grounded) {
            vy = 7.4f;
            grounded = false;
            if (sfx != null) sfx.jump();
        }
        if (!grounded) {
            vy -= 21.5f * dt;
            y += vy * dt;
            if (y <= 0f) {
                y = 0f;
                vy = 0f;
                grounded = true;
            }
        }

        speed = 13f + Math.min(17f, distance * 0.011f);
        float dTheta = speed / laneR * dt;
        thetaAbs += dTheta;
        theta = wrap2pi(thetaAbs);
        distance += speed * dt;
        score = (int) distance + stars * 10;

        while (nextSpawnS < distance + 108f) spawnWave();

        // Obstacles: crossing check.
        for (int i = obstacles.size() - 1; i >= 0; i--) {
            Obstacle ob = obstacles.get(i);
            float d = ob.angleAbs - thetaAbs;
            if (!ob.crossed && d <= 0f && d > -1.2f) {
                ob.crossed = true;
                if (Math.abs(laneR - LANE_R[ob.lane]) < 1.32f && y < OB_CLEAR_Y) {
                    if (invuln <= 0f) hit();
                }
            }
            if (d < -0.45f) obstacles.remove(i);
        }

        // Stars: pickup check.
        for (int i = starsList.size() - 1; i >= 0; i--) {
            StarItem s = starsList.get(i);
            float d = s.angleAbs - thetaAbs;
            if (!s.taken && Math.abs(d) * TRACK_MID < 1.75f
                    && Math.abs(laneR - LANE_R[s.lane]) < 1.45f && y < 2.0f) {
                s.taken = true;
                stars++;
                score = (int) distance + stars * 10;
                if (sfx != null) sfx.star();
                if (listener != null) listener.onStar();
            }
            if (s.taken || d < -0.45f) starsList.remove(i);
        }
    }

    private void hit() {
        lives--;
        invuln = 1.8f;
        if (sfx != null) sfx.hit();
        if (listener != null) listener.onHit();
        if (lives <= 0) {
            lives = 0;
            gameOver = true;
            if (listener != null) listener.onGameOver();
        }
    }

    private void spawnWave() {
        float ahead = nextSpawnS - distance;
        float baseAngle = thetaAbs + ahead / TRACK_MID;
        int roll = rnd.nextInt(100);
        if (roll < 20) {
            // Line of golden stars in one lane.
            int lanePick = rnd.nextInt(3);
            int count = 4 + rnd.nextInt(3);
            for (int i = 0; i < count; i++) {
                StarItem s = new StarItem();
                s.angleAbs = baseAngle + i * 2.7f / TRACK_MID;
                s.lane = lanePick;
                s.phase = i * 0.8f;
                starsList.add(s);
            }
            nextSpawnS += Math.max(9f, speed * (0.8f + rnd.nextFloat() * 0.45f));
        } else {
            int blocks;
            if (roll < 68) blocks = 1;
            else blocks = 2;
            int freeLane = rnd.nextInt(3);
            for (int l = 0; l < 3; l++) {
                boolean blocked = blocks == 1 ? (l == freeLane) : (l != freeLane);
                if (!blocked) continue;
                Obstacle ob = new Obstacle();
                ob.angleAbs = baseAngle;
                ob.lane = l;
                ob.type = rnd.nextInt(4);
                ob.scale = 0.92f + rnd.nextFloat() * 0.16f;
                obstacles.add(ob);
            }
            nextSpawnS += Math.max(11f, speed * (1.08f + rnd.nextFloat() * 0.62f));
        }
    }
}
