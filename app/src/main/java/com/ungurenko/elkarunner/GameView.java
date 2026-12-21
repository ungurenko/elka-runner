package com.ungurenko.elkarunner;

import android.content.Context;
import android.content.SharedPreferences;
import android.opengl.GLSurfaceView;
import android.util.Log;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** GLSurfaceView with the game loop, input queue and adaptive resolution. */
public class GameView extends GLSurfaceView {
    static final int MODE_MENU = 0, MODE_PLAYING = 1, MODE_PAUSED = 2, MODE_GAMEOVER = 3;

    private final GameState state;
    private final GameRenderer renderer;
    private volatile int mode = MODE_MENU;
    private volatile float steering;
    private volatile boolean leftHeld, rightHeld;
    private volatile int tapLeft, tapRight, pendingJump;
    private float timeSec = 0f;
    private long lastNs = 0L;
    private long perfStartNs = 0L;
    private int perfFrames = 0;
    private int lastPerfMode = -1;
    private long startedNs;
    private long scaleChangedNs = 0L;
    private final SharedPreferences prefs;
    private final String scaleKey;
    private final float maxScale;
    private float requestedScale, savedScale;
    private int stableWindows, fastWindows;

    GameView(Context ctx, GameState state, Sfx sfx) {
        super(ctx);
        this.state = state;
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        setPreserveEGLContextOnPause(true);
        int displayHeight = getResources().getDisplayMetrics().heightPixels;
        maxScale = Math.min(1.5f, displayHeight / 720f);
        prefs = ctx.getSharedPreferences("elka", Context.MODE_PRIVATE);
        scaleKey = "renderScale_v1_" + displayHeight;
        savedScale = requestedScale = Math.min(maxScale, Math.max(0.7f, prefs.getFloat(scaleKey, maxScale)));
        getHolder().setFixedSize(Math.round(1280 * requestedScale), Math.round(720 * requestedScale));
        renderer = new GameRenderer(ctx.getApplicationContext(), state);
        setRenderer(new Renderer() {
            @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) { renderer.onSurfaceCreated(gl, config); }
            @Override public void onSurfaceChanged(GL10 gl, int w, int h) { renderer.onSurfaceChanged(gl, w, h); }
            @Override public void onDrawFrame(GL10 gl) { GameView.this.onDrawFrame(gl); }
        });
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        setFocusable(false);
        setFocusableInTouchMode(false);
    }

    private void saveScale(float scale) {
        if (savedScale == scale) return;
        savedScale = scale;
        prefs.edit().putFloat(scaleKey, scale).apply();
    }

    private void samplePerformance(float fps, long now) {
        // Simulation time is clamped on slow devices. Warm up in real seconds.
        if (now - startedNs < 5_000_000_000L || now - scaleChangedNs < 2_500_000_000L) return;
        if (fps < 44f && requestedScale > 0.71f) {
            if (requestedScale > 1f) {
                requestedScale = fps < 25f ? 1f : Math.max(1f, requestedScale - 0.25f);
            } else {
                requestedScale = requestedScale <= 0.86f || fps < 25f ? 0.70f : 0.86f;
            }
            scaleChangedNs = now;
            stableWindows = fastWindows = 0;
            return;
        }
        // Only learn from sustained gameplay. Probe a higher quality on the next launch.
        if (mode != MODE_PLAYING) return;
        fastWindows = fps >= 57f ? fastWindows + 1 : 0;
        if (++stableWindows == 3) saveScale(requestedScale);
        if (fastWindows == 10 && requestedScale < maxScale) {
            float higher = requestedScale < 0.85f ? 0.86f : requestedScale < 1f ? 1f : requestedScale + 0.25f;
            saveScale(Math.min(maxScale, higher));
        }
    }

    void resetTo(int newMode) {
        // Publish the fresh state and the mode together, between two rendered frames.
        queueEvent(() -> {
            state.reset();
            setMode(newMode);
        });
    }

    void setMode(int m) { if (m != MODE_PLAYING) releaseAll(); mode = m; }
    int getMode() { return mode; }

    void setSteering(float x) { steering = x; }
    void leftDown() { leftHeld = true; tapLeft++; }
    void leftUp() { leftHeld = false; }
    void rightDown() { rightHeld = true; tapRight++; }
    void rightUp() { rightHeld = false; }
    void queueJump() { pendingJump++; }

    void releaseAll() {
        steering = 0;
        leftHeld = false;
        rightHeld = false;
        tapLeft = 0;
        tapRight = 0;
        pendingJump = 0;
    }

    void onDrawFrame(GL10 unused) {
        long now = System.nanoTime();
        if (lastNs == 0L) { lastNs = now; startedNs = now; perfStartNs = now; }
        boolean resumed = now - lastNs > 1_000_000_000L;
        float dt = (now - lastNs) / 1e9f;
        lastNs = now;
        if (dt > 0.05f) dt = 0.05f;
        if (dt < 0f) dt = 0f;
        timeSec += dt;

        int m = mode;
        if (m != lastPerfMode || resumed) {
            stableWindows = fastWindows = 0;
            lastPerfMode = m;
            perfStartNs = now;
            perfFrames = 0;
        }
        if (m == MODE_PLAYING) {
            float steer = (rightHeld ? 1f : 0f) - (leftHeld ? 1f : 0f);
            if (!leftHeld && !rightHeld) steer = steering;
            float impulse = 0f;
            if (tapLeft > 0) { impulse = -1f; tapLeft = 0; }
            else if (tapRight > 0) { impulse = 1f; tapRight = 0; }
            boolean jump = pendingJump > 0;
            pendingJump = 0;
            state.update(dt, steer, impulse, jump);
            if (state.gameOver && mode == MODE_PLAYING) mode = MODE_GAMEOVER;
        } else {
            releaseAll();
        }

        renderer.draw(timeSec, dt, mode, requestedScale);

        perfFrames++;
        long windowNs = now - perfStartNs;
        if (windowNs >= 2000000000L && perfFrames > 10) {
            float fps = perfFrames * 1e9f / windowNs;
            Log.i("ElkaPerf", "fps=" + Math.round(fps) + " scale=" + requestedScale
                    + " rsize=" + renderer.renderSize() + " mode=" + mode);
            samplePerformance(fps, now);
            perfFrames = 0;
            perfStartNs = now;
        }
    }
}
