package com.ungurenko.elkarunner;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class MainActivity extends Activity implements GameState.Listener {
    private static final int M_MENU = 0, M_PLAY = 1, M_PAUSE = 2, M_OVER = 3, M_HOW = 4;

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

    private void startGame() {
        handler.removeCallbacks(ticker);
        gameView.releaseAll();
        state.reset();
        gameView.setMode(GameView.MODE_PLAYING);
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
        hud.showPause();
        sfx.setMusicVolume(0.20f);
    }

    private void goMenu() {
        handler.removeCallbacks(ticker);
        gameView.releaseAll();
        state.reset();
        gameView.setMode(GameView.MODE_MENU);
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
        hud.showGameOver(sc, best, record, st, state.tricks);
        sfx.over();
        sfx.setMusicVolume(0.25f);
    }

    // ------------------------------------------------------------ GameState.Listener (GL thread)

    @Override
    public void onHit() {
        runOnUiThread(() -> { if (hud != null) hud.flashHit(); });
    }

    @Override
    public void onStar() { }

    @Override
    public void onGameOver() {
        runOnUiThread(this::handleGameOver);
    }

    // ------------------------------------------------------------ input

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
            case KeyEvent.KEYCODE_BUTTON_A:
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
        int code = event.getKeyCode();
        int action = event.getAction();
        if (mode == M_PLAY) {
            if (isGameKey(code)) {
                if (action == KeyEvent.ACTION_DOWN) {
                    boolean repeat = event.getRepeatCount() > 0;
                    switch (code) {
                        case KeyEvent.KEYCODE_DPAD_LEFT:
                        case KeyEvent.KEYCODE_DPAD_UP:
                            if (!repeat) gameView.leftDown();
                            break;
                        case KeyEvent.KEYCODE_DPAD_RIGHT:
                        case KeyEvent.KEYCODE_DPAD_DOWN:
                            if (!repeat) gameView.rightDown();
                            break;
                        case KeyEvent.KEYCODE_DPAD_CENTER:
                        case KeyEvent.KEYCODE_ENTER:
                        case KeyEvent.KEYCODE_NUMPAD_ENTER:
                        case KeyEvent.KEYCODE_SPACE:
                        case KeyEvent.KEYCODE_BUTTON_A:
                            if (!repeat) gameView.queueJump();
                            break;
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    switch (code) {
                        case KeyEvent.KEYCODE_DPAD_LEFT:
                        case KeyEvent.KEYCODE_DPAD_UP:
                            gameView.leftUp();
                            break;
                        case KeyEvent.KEYCODE_DPAD_RIGHT:
                        case KeyEvent.KEYCODE_DPAD_DOWN:
                            gameView.rightUp();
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
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onPause() {
        super.onPause();
        if (mode == M_PLAY) pauseGame();
        handler.removeCallbacks(ticker);
        gameView.onPause();
        sfx.pauseMusic();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        gameView.onResume();
        sfx.startMusic();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (sfx != null) sfx.release();
    }
}
