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

    final RideStats stats = new RideStats();
    private boolean previousPlaying;
    private final GameState state;
    private final GameRenderer renderer;
    private volatile int mode = MODE_MENU;
    final RideInput input = new RideInput();
    private final RideInput.Frame frame = new RideInput.Frame();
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
        if (mode != MODE_PLAYING) return;
        if (fps < 29.9f && requestedScale > 0.71f) {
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
            stats.reset();
            previousPlaying = false;
            state.reset();
            renderer.resetRide();
            mode = newMode;
        });
    }

    void setMode(int m) {
        if (m != MODE_PLAYING) releaseAll();
        queueEvent(() -> {
            previousPlaying = false;
            mode = m;
        });
    }

    void releaseAll() { input.clear(); }

    void onDrawFrame(GL10 unused) {
        long now = System.nanoTime();
        if (lastNs == 0L) { lastNs = now; startedNs = now; perfStartNs = now; }
        boolean resumed = now - lastNs > 1_000_000_000L;
        if (previousPlaying && mode == MODE_PLAYING) {
            stats.record(now - lastNs, renderer.renderWidth(), renderer.renderHeight());
        }
        previousPlaying = mode == MODE_PLAYING;
        float dt = (now - lastNs) / 1e9f;
        lastNs = now;
        dt = resumed ? 0f : Math.min(dt, .10f);
        if (dt < 0f) dt = 0f;
        if (mode == MODE_MENU || mode == MODE_PLAYING) timeSec += dt;

        int m = mode;
        if (m != lastPerfMode || resumed) {
            stableWindows = fastWindows = 0;
            lastPerfMode = m;
            perfStartNs = now;
            perfFrames = -1; // First frame starts the interval.
        }
        if (m == MODE_PLAYING) {
            input.read(frame);
            state.update(dt, frame.steer, frame.impulse, frame.jump);
            if (state.gameOver) mode = MODE_GAMEOVER;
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
