package com.ungurenko.elkarunner;

import java.util.ArrayList;
import java.util.Random;

/**
 * Pure gameplay state for the open-slope runner: free lateral steering, ramps, tricks,
 * obstacles, stars, lives and score. Updated on the GL thread.
 */
final class GameState {
    static final int OB_SNOWMAN = 0, OB_GIFT_RED = 1, OB_GIFT_TEAL = 2, OB_ICE = 3;
    static final float OB_CLEAR_Y = 0.62f;
    static final float RAMP_W = CharacterBuilder.RAMP_W;
    static final float RAMP_LEN = CharacterBuilder.RAMP_LEN;
    static final float RAMP_H = CharacterBuilder.RAMP_H;

    interface Listener {
        void onHit();
        void onStar();
        void onGameOver();
    }

    static final class Obstacle {
        float x;
        float s;
        int type;
        float scale;
        float yaw;
        boolean crossed;
    }

    static final class Ramp {
        float x;
        float s;
        boolean used;
    }

    static final class StarItem {
        float x;
        float s;
        float y;
        float phase;
        boolean taken;
    }

    // Player state (read by renderer / HUD on other threads).
    volatile float x = 0f;
    volatile float y = 0f;
    volatile float vx = 0f;
    volatile float vy = 0f;
    volatile float speed = 13f;
    volatile float distance = WorldBuilder.START_S;
    volatile float trickAngle = 0f;
    volatile boolean trickActive = false;
    volatile boolean grounded = true;
    volatile int stars = 0;
    volatile int lives = 3;
    volatile int score = 0;
    volatile int tricks = 0;
    volatile float invuln = 0f;
    volatile float runTime = 0f;
    volatile boolean gameOver = false;

    final ArrayList<Obstacle> obstacles = new ArrayList<>();
    final ArrayList<Ramp> ramps = new ArrayList<>();
    final ArrayList<StarItem> starsList = new ArrayList<>();

    private float airTime = 0f;
    private Ramp currentRamp = null;

    float carve() {
        float curvature = (Course.turn(distance+6)-Course.turn(distance-6))/12f;
        return vx + Math.max(-4f,Math.min(4f,curvature*speed*speed*.38f));
    }

    float groundGrade() {
        return Course.rise(distance) + (currentRamp == null ? -WorldBuilder.SLOPE : CharacterBuilder.grade(distance - currentRamp.s));
    }
    private float nextRampS = WorldBuilder.START_S + 30f;
    private float nextWaveS = WorldBuilder.START_S + 50f;
    private float nextStarS = WorldBuilder.START_S + 12f;
    private boolean firstRamp = true;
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
        x = 0f;
        y = 0f;
        vx = 0f;
        vy = 0f;
        grounded = true;
        trickActive = false;
        trickAngle = 0f;
        airTime = 0f;
        distance = WorldBuilder.START_S;
        speed = 13f;
        stars = 0;
        lives = 3;
        tricks = 0;
        score = 0;
        invuln = 0f;
        runTime = 0f;
        gameOver = false;
        obstacles.clear();
        ramps.clear();
        starsList.clear();
        currentRamp = null;
        nextRampS = WorldBuilder.START_S + 30f;
        nextWaveS = WorldBuilder.START_S + 50f;
        nextStarS = WorldBuilder.START_S + 12f;
        firstRamp = true;
        rnd.setSeed(System.nanoTime());
    }

    void update(float dt, float steer, float impulse, boolean jumpInput) {
        if (gameOver) return;
        runTime += dt;
        invuln = Math.max(0f, invuln - dt);

        // Lateral steering: held steer plus short tap impulse.
        if (steer != 0f && Math.abs(steer) < 1f) {
            // A sustained partial tilt selects a speed, so small turns stay precise.
            float delta = 9.5f * steer - vx;
            vx += Math.max(-26f*dt, Math.min(26f*dt, delta));
        } else if (steer != 0f) {
            vx += steer * 26f * dt;
        } else {
            vx -= vx * Math.min(1f, dt * 5f);
        }
        if (impulse != 0f) vx += impulse * 3.2f;
        vx = Math.max(-9.5f, Math.min(9.5f, vx));
        x += vx * dt;
        float maxX = WorldBuilder.HALF_WIDTH - 0.6f;
        if (x > maxX) {
            x = maxX;
            vx = 0f;
        } else if (x < -maxX) {
            x = -maxX;
            vx = 0f;
        }

        // Forward motion and speed ramp-up.
        speed = 13f + Math.min(15f, Math.max(0f, distance - WorldBuilder.START_S) * 0.012f);
        speed *= 1f - .85f * Course.rise(distance);
        float oldS = distance;
        distance += speed * dt;
        score = currentScore();

        // Ramp riding and launch.
        if (grounded) {
            Ramp on = null;
            for (int i = 0; i < ramps.size(); i++) {
                Ramp r = ramps.get(i);
                if (distance >= r.s - RAMP_LEN * 0.5f
                        && distance <= r.s + RAMP_LEN * 0.5f
                        && Math.abs(x - r.x) <= RAMP_W * 0.5f - 0.2f) {
                    on = r;
                    break;
                }
            }
            if (on != null) {
                y = CharacterBuilder.lift(distance - on.s);
                currentRamp = on;
            }
            // Launch as soon as the front edge is passed while still aligned.
            if (currentRamp != null
                    && distance > currentRamp.s + RAMP_LEN * 0.5f
                    && Math.abs(x - currentRamp.x) <= RAMP_W * 0.5f + 0.25f
                    && !currentRamp.used) {
                grounded = false;
                vy = 9.5f + speed * 0.10f;
                y = RAMP_H;
                airTime = 0f;
                currentRamp.used = true;
                currentRamp = null;
                if (sfx != null) sfx.jump();
            }
            // Dropped off the side, or past the edge without launching.
            if (grounded && currentRamp != null) {
                boolean onRamp = distance >= currentRamp.s - RAMP_LEN * 0.5f
                        && distance <= currentRamp.s + RAMP_LEN * 0.5f
                        && Math.abs(x - currentRamp.x) <= RAMP_W * 0.5f - 0.2f;
                if (!onRamp) {
                    currentRamp = null;
                    y = 0f;
                }
            }
            if (grounded && currentRamp == null) y = 0f;
        }

        // Regular jump from the snow.
        if (jumpInput && grounded) {
            vy = 7.4f;
            grounded = false;
            airTime = 0f;
            currentRamp = null;
            if (sfx != null) sfx.jump();
        }

        // Flight and landing.
        if (!grounded) {
            airTime += dt;
            if (trickActive) trickAngle += dt * 13.0f;
            // Preserve vertical momentum when the terrain curves underneath the board.
            vy -= 21.5f * dt + speed * (Course.rise(distance)-Course.rise(oldS));
            y += vy * dt;
            if (y <= 0f && vy <= 0f) {
                y = 0f;
                vy = 0f;
                grounded = true;
                if (trickActive) {
                    int flips = (int) (trickAngle / (2f * (float) Math.PI));
                    if (flips > 0) {
                        tricks += flips;
                        score = currentScore();
                        if (sfx != null) sfx.star();
                        if (listener != null) listener.onStar();
                    }
                    trickActive = false;
                    trickAngle = 0f;
                }
            }
        }

        // Start a flip in the air (not on the jump frame).
        if (jumpInput && !grounded && !trickActive && airTime > 0.05f) {
            trickActive = true;
            trickAngle = 0f;
            if (sfx != null) sfx.jump();
        }

        // Obstacles: crossing and hit check.
        for (int i = obstacles.size() - 1; i >= 0; i--) {
            Obstacle ob = obstacles.get(i);
            if (!ob.crossed && distance >= ob.s) {
                ob.crossed = true;
                if (Math.abs(x - ob.x) < 1.15f && y < OB_CLEAR_Y && invuln <= 0f) hit();
            }
            if (ob.s < distance - 15f || (ob.crossed && ob.s < distance - 10f)) {
                obstacles.remove(i);
            }
        }

        // Stars: pickup check.
        for (int i = starsList.size() - 1; i >= 0; i--) {
            StarItem s = starsList.get(i);
            if (!s.taken && Math.abs(distance - s.s) < 1.9f
                    && Math.abs(x - s.x) < 1.45f
                    && Math.abs(y - s.y) < 1.9f) {
                s.taken = true;
                stars++;
                score = currentScore();
                if (sfx != null) sfx.star();
                if (listener != null) listener.onStar();
            }
            if (s.taken || s.s < distance - 15f) starsList.remove(i);
        }

        // Spawn ahead and clean up old ramps.
        while (nextRampS < distance + 170f) spawnRamp();
        while (nextWaveS < distance + 170f) spawnWave();
        while (nextStarS < distance + 170f) spawnStarLine();
        for (int i = ramps.size() - 1; i >= 0; i--) {
            if (ramps.get(i).s < distance - 20f) ramps.remove(i);
        }
    }

    private int currentScore() {
        return (int) Math.max(0f, distance - WorldBuilder.START_S) + stars * 10 + tricks * 50;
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

    private void spawnRamp() {
        float rx = firstRamp ? 0f : -10.5f + rnd.nextFloat() * 21f;
        firstRamp = false;
        Ramp r = new Ramp();
        r.x = rx;
        r.s = nextRampS;
        r.used = false;
        ramps.add(r);
        // A star line can extend beyond the ramp generation horizon.
        for (StarItem star : starsList) clearDeck(star, r);
        // Arc of five bonus stars over the landing zone.
        for (int i = 0; i < 5; i++) {
            StarItem st = new StarItem();
            st.s = r.s + RAMP_LEN * 0.5f + 2.5f + i * 2.6f;
            st.x = r.x;
            st.y = 1.5f + 2.4f * (float) Math.sin(Math.PI * (i + 0.5) / 5.0);
            st.phase = i * 0.8f;
            st.taken = false;
            starsList.add(st);
        }
        nextRampS += 55f + rnd.nextFloat() * 45f;
    }

    private void spawnWave() {
        // Keep obstacle waves clear of ramps (ramp footprint plus landing arc).
        for (int i = 0; i < ramps.size(); i++) {
            if (Math.abs(nextWaveS - ramps.get(i).s) < 16f) {
                nextWaveS += 18f;
                return;
            }
        }
        // Free corridor centred at freeX; obstacles only in the side zones.
        float freeX = -9.5f + rnd.nextFloat() * 19f;
        float leftLo = -13f, leftHi = freeX - 2.9f;
        float rightLo = freeX + 2.9f, rightHi = 13f;
        int leftCap = (leftHi - leftLo) >= 3f ? 2 : 1;
        int rightCap = (rightHi - rightLo) >= 3f ? 2 : 1;
        int total = 1 + rnd.nextInt(3);
        int leftCount = 0, rightCount = 0;
        for (int i = 0; i < total; i++) {
            boolean placeLeft;
            if (leftCount >= leftCap) placeLeft = false;
            else if (rightCount >= rightCap) placeLeft = true;
            else placeLeft = rnd.nextBoolean();
            if (placeLeft) leftCount++;
            else rightCount++;
        }
        spawnZone(leftLo, leftHi, leftCount, freeX);
        spawnZone(rightLo, rightHi, rightCount, freeX);
        nextWaveS += Math.max(16f, speed * (0.9f + rnd.nextFloat() * 0.4f));
    }

    private void spawnZone(float lo, float hi, int count, float freeX) {
        if (count <= 0) return;
        if (count == 1) {
            spawnObstacle(lo + rnd.nextFloat() * (hi - lo), freeX);
            return;
        }
        // Two obstacles at least 3 m apart inside the zone.
        float span = Math.max(0f, hi - lo - 3f);
        float x0 = lo + rnd.nextFloat() * span;
        float x1 = x0 + 3f + rnd.nextFloat() * Math.max(0f, hi - x0 - 3f);
        spawnObstacle(x0, freeX);
        spawnObstacle(x1, freeX);
    }

    private void spawnObstacle(float ox, float freeX) {
        if (Math.abs(ox - freeX) < 2.9f) {
            ox = freeX + (ox < freeX ? -2.9f : 2.9f);
        }
        if (ox < -13f) ox = -13f;
        if (ox > 13f) ox = 13f;
        Obstacle ob = new Obstacle();
        ob.x = ox;
        ob.s = nextWaveS;
        ob.type = rnd.nextInt(4);
        ob.scale = 0.92f + rnd.nextFloat() * 0.16f;
        ob.yaw = rnd.nextFloat() * 360f;
        ob.crossed = false;
        obstacles.add(ob);
    }

    private static void clearDeck(StarItem star, Ramp ramp) {
        float z = star.s - ramp.s;
        if (Math.abs(star.x-ramp.x) <= RAMP_W*.5f+.65f && Math.abs(z) <= RAMP_LEN*.5f+.55f) {
            star.y = Math.max(star.y, CharacterBuilder.lift(z)+1.1f);
        }
    }

    private void spawnStarLine() {
        float sx = -10f + rnd.nextFloat() * 20f;
        int count = 5 + rnd.nextInt(2);
        for (int i = 0; i < count; i++) {
            float ss = nextStarS + i * 2.6f;
            boolean blocked = false;
            for (int j = 0; j < obstacles.size(); j++) {
                Obstacle ob = obstacles.get(j);
                if (Math.abs(ss - ob.s) < 3f && Math.abs(sx - ob.x) < 2f) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) continue;
            StarItem st = new StarItem();
            st.x = sx;
            st.s = ss;
            st.y = 1.1f;
            for (Ramp ramp : ramps) clearDeck(st, ramp);
            st.phase = i * 0.8f;
            st.taken = false;
            starsList.add(st);
        }
        nextStarS += 30f + rnd.nextFloat() * 35f;
    }
}
