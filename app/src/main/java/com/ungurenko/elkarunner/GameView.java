package com.ungurenko.elkarunner;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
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
    private int upWindows = 0;
    private long scaleChangedNs = 0L;
    private float requestedScale;
    private float maxScale;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    GameView(Context ctx, GameState state, Sfx sfx) {
        super(ctx);
        this.state = state;
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        setPreserveEGLContextOnPause(true);
        renderer = new GameRenderer(ctx.getApplicationContext(), state);
        setRenderer(new Renderer() {
            @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) { renderer.onSurfaceCreated(gl, config); }
            @Override public void onSurfaceChanged(GL10 gl, int w, int h) { renderer.onSurfaceChanged(gl, w, h); }
            @Override public void onDrawFrame(GL10 gl) { GameView.this.onDrawFrame(gl); }
        });
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        // Keep the existing 720p scale steps and lower limit on budget TVs.
        requestedScale = maxScale = Math.min(1.5f, getResources().getDisplayMetrics().heightPixels / 720f);
        getHolder().setFixedSize(Math.round(1280 * requestedScale), Math.round(720 * requestedScale));
        setFocusable(false);
        setFocusableInTouchMode(false);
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
        if (lastNs == 0L) { lastNs = now; perfStartNs = now; }
        float dt = (now - lastNs) / 1e9f;
        lastNs = now;
        if (dt > 0.05f) dt = 0.05f;
        if (dt < 0f) dt = 0f;
        timeSec += dt;

        int m = mode;
        if (m != lastPerfMode) {
            lastPerfMode = m;
            perfStartNs = now;
            perfFrames = 0;
            upWindows = 0;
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

        renderer.draw(timeSec, dt, mode);

        perfFrames++;
        long windowNs = now - perfStartNs;
        if (windowNs >= 2000000000L && perfFrames > 10) {
            float fps = perfFrames * 1e9f / windowNs;
            int rw = Math.round(1280 * requestedScale), rh = Math.round(720 * requestedScale);
            Log.i("ElkaPerf", "fps=" + Math.round(fps) + " scale=" + requestedScale + " rsize=" + rw + "x" + rh
                    + " size=" + getWidth() + "x" + getHeight() + " mode=" + mode);
            // Ignore the first seconds (shader warm-up) and the window right after a resize.
            if (timeSec > 5f && now - scaleChangedNs > 2500000000L) {
                if (fps < 44f && requestedScale > 0.71f) {
                    requestedScale = requestedScale > 1f ? Math.max(1f, requestedScale - 0.25f)
                            : Math.max(0.70f, requestedScale - 0.14f);
                    maxScale = Math.min(maxScale, requestedScale);
                    upWindows = 0;
                    scaleChangedNs = now;
                    final float s = requestedScale;
                    mainHandler.post(() -> getHolder().setFixedSize(Math.round(1280 * s), Math.round(720 * s)));
                } else if (fps > 58.5f && requestedScale < maxScale) {
                    upWindows++;
                    if (upWindows >= 3) {
                        requestedScale = Math.min(maxScale, requestedScale + 0.07f);
                        upWindows = 0;
                        scaleChangedNs = now;
                        final float s = requestedScale;
                        mainHandler.post(() -> getHolder().setFixedSize(Math.round(1280 * s), Math.round(720 * s)));
                    }
                } else {
                    upWindows = 0;
                }
            }
            perfFrames = 0;
            perfStartNs = now;
        }
    }
}
