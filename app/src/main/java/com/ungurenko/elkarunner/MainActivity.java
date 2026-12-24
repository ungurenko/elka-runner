package com.ungurenko.elkarunner;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class MainActivity extends Activity implements GameState.Listener {
    private static final int M_MENU = 0, M_PLAY = 1, M_PAUSE = 2, M_OVER = 3, M_HOW = 4, M_UPDATE = 5;

    private GameView gameView;
    private GameState state;
    private Sfx sfx;
    private Hud hud;
    private SharedPreferences prefs;
    private int mode = M_MENU;
    private int best = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (mode != M_PLAY) return;
            hud.updateHud(state.score, state.stars, state.lives);
            hud.showFork(state);
            handler.postDelayed(this, 100);
        }
    };

    @SuppressWarnings("deprecation")
    private void applyImmersive() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersive();

        prefs = getSharedPreferences("elka", MODE_PRIVATE);
        best = prefs.getInt("best", 0);

        sfx = new Sfx(this);
        state = new GameState(sfx, this);
        gameView = new GameView(this, state, sfx);
        hud = new Hud(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(gameView, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(hud.root, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        getSystemService(InputManager.class).registerInputDeviceListener(devices, handler);

        updates = new Updates(this, hud);
        hud.btnUpdates.setOnClickListener(v -> updates.check(true));
        hud.btnPlay.setOnClickListener(v -> { sfx.ui(); startGame(); });
        hud.btnHow.setOnClickListener(v -> { sfx.ui(); mode = M_HOW; hud.showHowTo(); });
        hud.btnHowBack.setOnClickListener(v -> { sfx.ui(); mode = M_MENU; hud.showMenu(best); });
        hud.btnResume.setOnClickListener(v -> { sfx.ui(); resumeGame(); });
        hud.btnRestart.setOnClickListener(v -> { sfx.ui(); startGame(); });
        hud.btnPauseMenu.setOnClickListener(v -> { sfx.ui(); goMenu(); });
        hud.btnRetry.setOnClickListener(v -> { sfx.ui(); startGame(); });
        hud.btnOverMenu.setOnClickListener(v -> { sfx.ui(); goMenu(); });

        mode = M_MENU;
        hud.showMenu(best);
    }

    private Updates updates;
    boolean inMenu() { return mode == M_MENU; }
    void enterUpdates() { mode = M_UPDATE; }
    void leaveUpdates() { mode = M_MENU; hud.showMenu(best); }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (inMenu() && "open.update".equals(intent.getAction())) {
            intent.setAction(null);
            updates.check(true);
        }
    }

    private void startGame() {
        handler.removeCallbacks(ticker);
        gameView.releaseAll();
        gameView.resetTo(GameView.MODE_PLAYING);
        mode = M_PLAY;
        hud.showPlaying();
        sfx.setMusicVolume(0.55f);
        sfx.go();
        handler.post(ticker);
    }

    private void resumeGame() {
        if (mode != M_PAUSE) return;
        gameView.setMode(GameView.MODE_PLAYING);
        mode = M_PLAY;
        hud.showPlaying();
        sfx.setMusicVolume(0.55f);
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void pauseGame() {
        if (mode != M_PLAY) return;
        mode = M_PAUSE;
        gameView.releaseAll();
        gameView.setMode(GameView.MODE_PAUSED);
        handler.removeCallbacks(ticker);
        hud.showPause(gameView.stats.summary());
        sfx.setMusicVolume(0.20f);
    }

    private void goMenu() {
        handler.removeCallbacks(ticker);
        gameView.releaseAll();
        gameView.resetTo(GameView.MODE_MENU);
        mode = M_MENU;
        hud.showMenu(best);
        sfx.setMusicVolume(0.55f);
    }

    private void handleGameOver() {
        if (mode != M_PLAY) return;
        mode = M_OVER;
        gameView.releaseAll();
        gameView.setMode(GameView.MODE_GAMEOVER);
        handler.removeCallbacks(ticker);
        int sc = state.score;
        int st = state.stars;
        boolean record = sc > best;
        if (record) {
            best = sc;
            prefs.edit().putInt("best", best).apply();
        }
        hud.showGameOver(sc, best, record, st, state.tricks, gameView.stats.summary());
        sfx.over();
        sfx.setMusicVolume(0.25f);
    }

    // ------------------------------------------------------------ GameState.Listener (GL thread)

    @Override
    public void onHit() {
        runOnUiThread(() -> { if (hud != null) hud.flashHit(); });
    }

    @Override
    public void onReward(boolean trick) {
        runOnUiThread(() -> {
            if (mode == M_PLAY) hud.reward(state.score, state.stars, state.lives, trick);
        });
    }

    @Override
    public void onGameOver() {
        runOnUiThread(this::handleGameOver);
    }

    // ------------------------------------------------------------ input

    private final PadInput pad = new PadInput();
    private int activePad = Integer.MIN_VALUE;

    private void usePad(int id) {
        if (id == activePad) return;
        gameView.releaseAll();
        pad.reset();
        activePad = id;
        hud.showController(true);
    }

    private void releasePad() {
        activePad = Integer.MIN_VALUE;
        pad.reset();
        gameView.releaseAll();
        hud.showController(false);
    }

    private final InputManager.InputDeviceListener devices = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) {}
        @Override public void onInputDeviceChanged(int id) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null || !PadInput.supports(device.getSources())) onInputDeviceRemoved(id);
        }
        @Override public void onInputDeviceRemoved(int id) {
            if (id != activePad) return;
            releasePad();
            pauseGame();
        }
    };

    private void moveFocus(int direction) {
        View current = getCurrentFocus();
        if (current == null || direction == 0) return;
        View next = current.focusSearch(direction > 0 ? View.FOCUS_DOWN : View.FOCUS_UP);
        if (next != null && next != current) next.requestFocus();
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (!PadInput.supports(event.getSource())) return super.dispatchGenericMotionEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            if (event.getDeviceId() == activePad) gameView.releaseAll();
            pad.reset();
            return true;
        }
        if (event.getActionMasked() != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(event);
        float x = PadInput.steering(event.getAxisValue(MotionEvent.AXIS_X),
                PadInput.deadZone(event));
        float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        float y = Math.abs(hatY) > .5f ? hatY : event.getAxisValue(MotionEvent.AXIS_Y);
        if (event.getDeviceId() != activePad && x == 0 && Math.abs(hatX) <= .5f && Math.abs(y) < .62f) {
            boolean tap = false;
            for (int i = 0; i < event.getHistorySize(); i++) {
                if (Math.abs(event.getHistoricalAxisValue(MotionEvent.AXIS_HAT_X, i)) > .5f) tap = true;
            }
            if (!tap || mode != M_PLAY) return true;
        }
        usePad(event.getDeviceId());
        int step = pad.navigate(y);
        if (mode == M_PLAY) {
            for (int i = 0; i < event.getHistorySize(); i++) {
                gameView.input.axes(x, event.getHistoricalAxisValue(MotionEvent.AXIS_HAT_X, i));
            }
            gameView.input.axes(x, hatX);
        }
        else moveFocus(step);
        return true;
    }

    private boolean controllerKey(KeyEvent event) {
        int key = event.getKeyCode();
        boolean confirm = key == KeyEvent.KEYCODE_BUTTON_A;
        boolean back = key == KeyEvent.KEYCODE_BUTTON_B;
        boolean options = key == KeyEvent.KEYCODE_BUTTON_START;
        boolean direction = key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!confirm && !back && !options && !direction) return false;
        if (direction && !PadInput.supports(event.getSource())) {
            InputDevice device = event.getDevice();
            if (device == null || !PadInput.supports(device.getSources())) return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            usePad(event.getDeviceId());
            if (confirm) {
                if (mode == M_PLAY) gameView.input.jump();
                else {
                    View target = getCurrentFocus();
                    if (target != null && target.isShown()) target.performClick();
                }
            } else if (options) {
                if (mode == M_PLAY) pauseGame();
                else if (mode == M_PAUSE) resumeGame();
            } else if (back) {
                onBackPressed();
            } else if (mode != M_PLAY) {
                if (key == KeyEvent.KEYCODE_DPAD_UP) moveFocus(-1);
                if (key == KeyEvent.KEYCODE_DPAD_DOWN) moveFocus(1);
            } else if (key == KeyEvent.KEYCODE_DPAD_LEFT) gameView.input.key(-1, true);
            else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) gameView.input.key(1, true);
        } else if (event.getAction() == KeyEvent.ACTION_UP && event.getDeviceId() == activePad) {
            if (key == KeyEvent.KEYCODE_DPAD_LEFT) gameView.input.key(-1, false);
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT) gameView.input.key(1, false);
        }
        return true;
    }

    private static boolean isGameKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
                return true;
            default:
                return false;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (controllerKey(event)) return true;
        int code = event.getKeyCode();
        if (activePad != Integer.MIN_VALUE && isGameKey(code)
                && event.getAction() == KeyEvent.ACTION_DOWN && event.getDeviceId() != activePad) {
            releasePad();
        }
        int action = event.getAction();
        if (mode == M_PLAY) {
            if (isGameKey(code)) {
                if (action == KeyEvent.ACTION_DOWN) {
                    boolean repeat = event.getRepeatCount() > 0;
                    switch (code) {
                        case KeyEvent.KEYCODE_DPAD_LEFT:
                        case KeyEvent.KEYCODE_DPAD_UP:
                            if (!repeat) gameView.input.key(-1, true);
                            break;
                        case KeyEvent.KEYCODE_DPAD_RIGHT:
                        case KeyEvent.KEYCODE_DPAD_DOWN:
                            if (!repeat) gameView.input.key(1, true);
                            break;
                        case KeyEvent.KEYCODE_DPAD_CENTER:
                        case KeyEvent.KEYCODE_ENTER:
                        case KeyEvent.KEYCODE_NUMPAD_ENTER:
                        case KeyEvent.KEYCODE_SPACE:
                            if (!repeat) gameView.input.jump();
                            break;
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    switch (code) {
                        case KeyEvent.KEYCODE_DPAD_LEFT:
                        case KeyEvent.KEYCODE_DPAD_UP:
                            gameView.input.key(-1, false);
                            break;
                        case KeyEvent.KEYCODE_DPAD_RIGHT:
                        case KeyEvent.KEYCODE_DPAD_DOWN:
                            gameView.input.key(1, false);
                            break;
                        case KeyEvent.KEYCODE_BACK:
                        case KeyEvent.KEYCODE_ESCAPE:
                        case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                        case KeyEvent.KEYCODE_MEDIA_PAUSE:
                        case KeyEvent.KEYCODE_HEADSETHOOK:
                            pauseGame();
                            break;
                    }
                }
                return true;
            }
        } else if (mode == M_MENU && action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            startGame();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        switch (mode) {
            case M_PLAY:
                pauseGame();
                break;
            case M_PAUSE:
                resumeGame();
                break;
            case M_UPDATE:
                updates.close();
                break;
            case M_HOW:
                mode = M_MENU;
                hud.showMenu(best);
                break;
            case M_OVER:
                goMenu();
                break;
            default:
                super.onBackPressed();
                break;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
        else if (gameView != null) {
            gameView.releaseAll();
            pad.reset();
            if (activePad != Integer.MIN_VALUE) pauseGame();
        }
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onPause() {
        super.onPause();
        if (mode == M_PLAY) pauseGame();
        handler.removeCallbacks(ticker);
        updates.pause();
        gameView.onPause();
        sfx.pauseMusic();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        gameView.onResume();
        updates.resume();
        sfx.startMusic();
    }

    @Override
    protected void onDestroy() {
        getSystemService(InputManager.class).unregisterInputDeviceListener(devices);
        updates.destroy();
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (sfx != null) sfx.release();
    }
}
