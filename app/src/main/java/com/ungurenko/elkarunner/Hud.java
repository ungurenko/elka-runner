package com.ungurenko.elkarunner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** All 2D UI on top of the GL surface: HUD, hint, menus, pause and game-over cards. */
final class Hud {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GOLD = 0xFFFFD43B;
    private static final int MUTED = 0xFFB9C7F2;
    private static final int DARK = 0xFF1A1438;

    final FrameLayout root;
    private final Context ctx;
    private final float density;

    private LinearLayout hudBar;
    private final TextView[] signs=new TextView[2];
    private LinearLayout fork;
    private final TextView pauseStats, overStats;
    private TextView scoreValue, starsValue, hintView;
    private final View[] hearts = new View[3];
    private View flashView;
    private boolean hintShown;
    private static final String REMOTE_HINT = "←  →   Поворот        OK   Прыжок и сальто        Назад   Пауза";
    private static final String PAD_HINT = "Левый стик или ←  →   Поворот        ×   Прыжок и сальто        Options   Пауза";
    private final TextView[] controls = new TextView[4];

    private FrameLayout menuOverlay, howOverlay, pauseOverlay, overOverlay;
    private TextView menuBest, overScore, overBest, overStars;

    final TextView btnUpdates, updateTitle, updateBody, updateAction, updateClose;
    final android.widget.ProgressBar progress;
    private final FrameLayout updateOverlay;
    final TextView btnPlay, btnHow, btnHowBack, btnResume, btnRestart, btnPauseMenu, btnRetry, btnOverMenu;

    Hud(Context ctx) {
        this.ctx = ctx;
        this.density = ctx.getResources().getDisplayMetrics().density;
        root = new FrameLayout(ctx);

        flashView = new View(ctx);
        flashView.setBackgroundColor(0xFFFF3B4E);
        flashView.setAlpha(0f);
        root.addView(flashView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildHud();
        buildHint();
        fork=new LinearLayout(ctx);
        fork.setOrientation(LinearLayout.HORIZONTAL);
        fork.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams flp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        flp.topMargin=dp(68);
        for(int i=0;i<2;i++) {
            signs[i]=makeText("",17,WHITE,"sans-serif-medium",.01f,Gravity.CENTER);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(215),dp(58));
            lp.setMargins(dp(4),0,dp(4),0);
            fork.addView(signs[i],lp);
        }
        fork.setVisibility(View.GONE);
        root.addView(fork,flp);

        // ---------- Menu screen ----------
        LinearLayout menuCard = makeCard(350);
        menuCard.setBackground(null);
        menuCard.setPadding(0, 0, 0, 0);
        menuCard.setGravity(Gravity.START);
        menuCard.addView(wordmark("ЁЛКА", 90, WHITE));
        menuCard.addView(wordmark("РАННЕР", 74, GOLD), buttonLp(-dp(21)));
        menuBest = makeText("", 18, WHITE, "sans-serif-medium", 0.035f, Gravity.START);
        menuBest.setPadding(dp(6), dp(6), 0, dp(30));
        menuCard.addView(menuBest);
        btnPlay = makeButton("Играть", 24);
        btnHow = makeButton("Как играть", 20);
        btnUpdates = makeButton("Обновления", 18);
        for (TextView button : new TextView[]{btnPlay, btnHow, btnUpdates}) {
            LinearLayout.LayoutParams lp = buttonLp(button == btnPlay ? 0 : dp(11));
            lp.width = dp(284);
            menuCard.addView(button, lp);
        }
        FrameLayout.LayoutParams mlp = (FrameLayout.LayoutParams) menuCard.getLayoutParams();
        mlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        mlp.leftMargin = dp(70);
        menuOverlay = wrapOverlay(menuCard);
        menuOverlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFA0B1639, 0xD7192551, 0x171A2147, 0x001A2147, 0x001A2147}));

        // ---------- How to play ----------
        LinearLayout howCard = makeCard(550);
        howCard.addView(makeText("Как играть", 32, WHITE, "sans-serif-black", 0f, Gravity.CENTER));
        howCard.addView(makeText("На гребне доска взлетает сама. На развилке выбери путь.\nЗелёный проще, красный даёт больше звёзд.", 17,
                MUTED, "sans-serif", 0f, Gravity.CENTER), buttonLp(dp(12)));
        controls[0] = control(howCard, "←   →", "Удерживай для поворота");
        controls[1] = control(howCard, "OK", "Прыжок");
        controls[2] = control(howCard, "OK в полёте", "Сальто  ·  +50 за оборот");
        controls[3] = control(howCard, "Назад", "Пауза");
        btnHowBack = makeButton("Понятно", 22);
        howCard.addView(btnHowBack, buttonLp(dp(22)));
        howOverlay = wrapOverlay(howCard);

        // ---------- Pause ----------
        LinearLayout pauseCard = makeCard(380);
        pauseCard.addView(makeText("Пауза", 34, GOLD, "sans-serif-black", 0.02f, Gravity.CENTER));
        pauseStats = makeText("", 16, MUTED, "sans-serif-medium", 0, Gravity.CENTER);
        pauseCard.addView(pauseStats, buttonLp(dp(10)));
        btnResume = makeButton("Продолжить", 23);
        pauseCard.addView(btnResume, buttonLp(dp(18)));
        btnRestart = makeButton("Заново", 20);
        pauseCard.addView(btnRestart, buttonLp(dp(10)));
        btnPauseMenu = makeButton("В меню", 20);
        pauseCard.addView(btnPauseMenu, buttonLp(dp(10)));
        pauseOverlay = wrapOverlay(pauseCard);

        // ---------- Game over ----------
        LinearLayout overCard = makeCard(420);
        overCard.addView(makeText("СПУСК ОКОНЧЕН", 15, 0xFF9FD3FF, "sans-serif-medium", 0.2f, Gravity.CENTER));
        overScore = makeText("0", 54, GOLD, "sans-serif-black", 0.02f, Gravity.CENTER);
        overScore.setShadowLayer(12f, 0f, 4f, 0xCC000000);
        LinearLayout.LayoutParams oslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oslp.topMargin = dp(4);
        overCard.addView(overScore, oslp);
        overCard.addView(makeText("ОЧКОВ", 12, MUTED, "sans-serif-medium", 0.22f, Gravity.CENTER));
        overStars = makeText("Звёзд собрано: 0", 17, 0xFFFFE9A8, "sans-serif-medium", 0.02f, Gravity.CENTER);
        LinearLayout.LayoutParams osl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        osl.topMargin = dp(10);
        overCard.addView(overStars, osl);
        overBest = makeText("Рекорд: 0", 18, WHITE, "sans-serif-medium", 0.02f, Gravity.CENTER);
        LinearLayout.LayoutParams obl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        obl.topMargin = dp(6);
        obl.bottomMargin = dp(10);
        overCard.addView(overBest, obl);
        overStats = makeText("", 16, MUTED, "sans-serif-medium", 0, Gravity.CENTER);
        overCard.addView(overStats, buttonLp(0));
        btnRetry = makeButton("Ещё раз", 24);
        overCard.addView(btnRetry, buttonLp(dp(12)));
        btnOverMenu = makeButton("В меню", 20);
        overCard.addView(btnOverMenu, buttonLp(dp(12)));
        overOverlay = wrapOverlay(overCard);

        LinearLayout card = makeCard(540);
        updateTitle = makeText("", 28, GOLD, "sans-serif-black", 0, Gravity.CENTER);
        updateBody = makeText("", 17, WHITE, "sans-serif", 0, Gravity.CENTER);
        updateBody.setMaxLines(6);
        updateBody.setEllipsize(android.text.TextUtils.TruncateAt.END);
        updateBody.setLineSpacing(dp(3), 1);
        progress = new android.widget.ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        updateAction = makeButton("", 20);
        updateClose = makeButton("", 18);
        card.addView(updateTitle);
        card.addView(updateBody, buttonLp(dp(16)));
        card.addView(progress, buttonLp(dp(14)));
        card.addView(updateAction, buttonLp(dp(20)));
        card.addView(updateClose, buttonLp(dp(12)));
        updateOverlay = wrapOverlay(card);
        root.addView(updateOverlay, fullLp());
        root.addView(menuOverlay, fullLp());
        root.addView(howOverlay, fullLp());
        root.addView(pauseOverlay, fullLp());
        root.addView(overOverlay, fullLp());

        hideAllOverlays();
        hudBar.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------ builders

    private TextView wordmark(String label, int size, int color) {
        TextView title = makeText(label, size, color, "sans-serif-black", -0.035f, Gravity.START);
        title.getPaint().setTextSkewX(-0.15f);
        title.setPadding(dp(3), 0, dp(18), 0);
        title.setShadowLayer(dp(1), 0, dp(4), 0xCC0C1234);
        return title;
    }

    private TextView control(LinearLayout card, String key, String action) {
        LinearLayout row = new LinearLayout(ctx);
        TextView keycap = makeText(key, 16, GOLD, "sans-serif-medium", 0f, Gravity.CENTER);
        keycap.setBackground(pill(0x221BAEEC, 0x446EC3F9, dp(1)));
        row.addView(keycap, new LinearLayout.LayoutParams(dp(168), dp(38)));
        TextView text = makeText(action, 18, WHITE, "sans-serif-medium", 0f, Gravity.START | Gravity.CENTER_VERTICAL);
        text.setPadding(dp(20), 0, 0, 0);
        row.addView(text, new LinearLayout.LayoutParams(0, dp(38), 1f));
        card.addView(row, buttonLp(dp(12)));
        return keycap;
    }

    void showController(boolean gamepad) {
        controls[0].setText(gamepad ? "Левый стик / ← →" : "←   →");
        controls[1].setText(gamepad ? "×" : "OK");
        controls[2].setText(gamepad ? "× в полёте" : "OK в полёте");
        controls[3].setText(gamepad ? "Options / ○" : "Назад");
        hintView.setText(gamepad ? PAD_HINT : REMOTE_HINT);
    }

    private int dp(float v) { return Math.round(v * density); }

    private FrameLayout.LayoutParams fullLp() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout.LayoutParams buttonLp(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        return lp;
    }

    private TextView makeText(String s, float sp, int color, String family, float letterSpacing, int gravity) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create(family, Typeface.NORMAL));
        tv.setLetterSpacing(letterSpacing);
        tv.setGravity(gravity);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private LinearLayout makeCard(int widthDp) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColors(new int[]{0xFA23365E, 0xFC0A1536});
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(2), 0x55FFFFFF);
        card.setBackground(bg);
        card.setPadding(dp(34), dp(26), dp(34), dp(24));
        card.setLayoutParams(new FrameLayout.LayoutParams(dp(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return card;
    }

    private FrameLayout wrapOverlay(LinearLayout card) {
        FrameLayout overlay = new FrameLayout(ctx);
        overlay.setBackgroundColor(0x5C07102E);
        overlay.addView(card);
        return overlay;
    }

    private TextView makeButton(String label, float textSp) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(26), dp(11), dp(26), dp(11));
        tv.setIncludeFontPadding(false);
        tv.setFocusable(true);
        tv.setFocusableInTouchMode(false);
        tv.setClickable(true);
        tv.setSoundEffectsEnabled(false);
        tv.setDefaultFocusHighlightEnabled(false);

        int[][] states = new int[][]{
                new int[]{android.R.attr.state_focused},
                new int[]{android.R.attr.state_pressed},
                new int[]{}
        };
        tv.setTextColor(new ColorStateList(states, new int[]{DARK, DARK, WHITE}));
        tv.setBackground(buttonBackground(GOLD, WHITE, 0xAA1C2A50, 0x77FFFFFF));
        return tv;
    }

    private StateListDrawable buttonBackground(int focusedFill, int focusedStroke, int normalFill, int normalStroke) {
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, pill(focusedFill, focusedStroke, dp(2.5f)));
        sl.addState(new int[]{android.R.attr.state_pressed}, pill(focusedFill, focusedStroke, dp(2.5f)));
        sl.addState(new int[]{}, pill(normalFill, normalStroke, dp(1.5f)));
        return sl;
    }

    private GradientDrawable pill(int fill, int stroke, int strokeWidth) {
        GradientDrawable g = new GradientDrawable();
        if (fill == GOLD) g.setColors(new int[]{0xFFFFE770, 0xFFFFBB28});
        else g.setColor(fill);
        g.setCornerRadius(dp(12));
        g.setStroke(Math.max(1, strokeWidth), stroke);
        return g;
    }

    private void buildHud() {
        hudBar = new LinearLayout(ctx);
        hudBar.setOrientation(LinearLayout.HORIZONTAL);
        hudBar.setGravity(Gravity.CENTER_VERTICAL);
        hudBar.setPadding(dp(40), dp(22), dp(40), dp(44));
        hudBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xA1091638, 0x55101A40, 0x14101A40, 0x00101A40}));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        hudBar.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(makeText("ОЧКИ", 13, WHITE, "sans-serif-medium", 0.16f, Gravity.START));
        scoreValue = makeText("0", 32, WHITE, "sans-serif-black", 0.02f, Gravity.START);
        scoreValue.setShadowLayer(8f, 0f, 3f, 0xAA000000);
        left.addView(scoreValue);
        hudBar.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout center = new LinearLayout(ctx);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) {
            View heart = new Life(ctx);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(30), dp(28));
            hlp.leftMargin = dp(5);
            hlp.rightMargin = dp(5);
            center.addView(heart, hlp);
            hearts[i] = heart;
        }
        hudBar.addView(center, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView starLabel = makeText("ЗВЁЗДЫ", 13, WHITE, "sans-serif-medium", 0.16f, Gravity.END);
        right.addView(starLabel);
        starsValue = makeText("0", 32, GOLD, "sans-serif-black", 0.02f, Gravity.END);
        starsValue.setShadowLayer(8f, 0f, 3f, 0xAA000000);
        right.addView(starsValue);
        hudBar.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(hudBar);
    }

    private static final class Life extends View {
        private final Path path = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Life(Context context) {
            super(context);
            path.moveTo(15, 25);
            path.cubicTo(12, 22, 2, 15, 2, 9);
            path.cubicTo(2, 2, 10, 0, 15, 6);
            path.cubicTo(20, 0, 28, 2, 28, 9);
            path.cubicTo(28, 15, 18, 22, 15, 25);
            path.close();
            paint.setStrokeWidth(2);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.scale(getWidth()/30f, getHeight()/28f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFF385D);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(WHITE);
            canvas.drawPath(path, paint);
        }
    }

    private void buildHint() {
        hintView = makeText(REMOTE_HINT, 16, 0xFFF2F5FF, "sans-serif-medium", 0.02f, Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB30D1740);
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1.5f), 0x44FFFFFF);
        hintView.setBackground(bg);
        hintView.setPadding(dp(26), dp(9), dp(26), dp(9));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(30);
        hintView.setLayoutParams(lp);
        root.addView(hintView);
    }

    // ------------------------------------------------------------ state

    static String fmt(int n) {
        String s = Integer.toString(n);
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append(' ');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    void showFork(GameState state) {
        int side=state.signSide;
        if(side==0) {
            fork.setVisibility(View.GONE);
            return;
        }
        if(fork.getVisibility()!=View.VISIBLE) {
            for(int i=0;i<2;i++) {
                boolean hard=(i==0?-1:1)==side;
                String name=state.signLarge?Course.NAMES[hard?state.signHard:state.signEasy]
                        :(hard?"Трамплин":"Объезд");
                signs[i].setText((i==0?"←   ":"")+name+(i==1?"   →":"")
                        +"\n"+(hard?"Сложно   ★★★":"Легко   ★"));
                GradientDrawable bg=new GradientDrawable();
                bg.setColor(hard?0xF5A62835:0xF5066353);
                bg.setCornerRadius(dp(8));
                bg.setStroke(dp(1.5f),WHITE);
                signs[i].setBackground(bg);
            }
            fork.setVisibility(View.VISIBLE);
        }
        for(int i=0;i<2;i++) {
            boolean active=state.selectedSide==(i==0?-1:1);
            signs[i].setAlpha(active?1f:.79f);
            signs[i].setScaleX(active?1f:.94f);
            signs[i].setScaleY(active?1f:.94f);
            GradientDrawable bg=(GradientDrawable)signs[i].getBackground();
            bg.setStroke(dp(active?2.5f:1),active?GOLD:WHITE);
        }
        fork.setAlpha(Math.min(1,.7f+state.signProgress*3));
    }

    void hideAllOverlays() {
        fork.setVisibility(View.GONE);
        updateOverlay.setVisibility(View.GONE);
        menuOverlay.setVisibility(View.GONE);
        howOverlay.setVisibility(View.GONE);
        pauseOverlay.setVisibility(View.GONE);
        overOverlay.setVisibility(View.GONE);
    }

    void updateCard(String title, String body, String action, String close) {
        hideAllOverlays();
        updateTitle.setText(title);
        updateBody.setText(body);
        updateAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        updateAction.setText(action);
        updateClose.setText(close);
        progress.setVisibility(View.GONE);
        updateOverlay.setVisibility(View.VISIBLE);
        focus(action == null ? updateClose : updateAction);
    }

    void showMenu(int best) {
        hideAllOverlays();
        hudBar.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
        hintView.animate().cancel();
        flashView.setAlpha(0f);
        menuBest.setText(best > 0 ? "Рекорд   " + fmt(best) : "Свободный спуск");
        menuOverlay.setVisibility(View.VISIBLE);
        focus(btnPlay);
    }

    void showHowTo() {
        hideAllOverlays();
        howOverlay.setVisibility(View.VISIBLE);
        focus(btnHowBack);
    }

    void showPlaying() {
        hideAllOverlays();
        hudBar.setVisibility(View.VISIBLE);
        if (hintShown) {
            hintView.setVisibility(View.GONE);
            return;
        }
        hintShown = true;
        hintView.setVisibility(View.VISIBLE);
        hintView.setAlpha(1f);
        hintView.animate().cancel();
        hintView.animate().alpha(0f).setStartDelay(5500).setDuration(700).start();

    }

    void showPause(String stats) {
        pauseStats.setText(stats);
        fork.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
        pauseOverlay.setVisibility(View.VISIBLE);
        focus(btnResume);
    }

    void showGameOver(int score, int best, boolean record, int stars, int tricks, String stats) {
        overStats.setText(stats);
        hideAllOverlays();
        hudBar.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
        hintView.animate().cancel();
        overScore.setText(fmt(score));
        overStars.setText("Звёзд: " + stars + "   ·   трюков: " + tricks);
        if (record) {
            overBest.setText("Новый рекорд!");
            overBest.setTextColor(GOLD);
        } else {
            overBest.setText("Рекорд: " + fmt(best));
            overBest.setTextColor(WHITE);
        }
        overOverlay.setVisibility(View.VISIBLE);
        focus(btnRetry);
    }

    private void focus(View v) {
        v.post(() -> {
            if (v.getVisibility() == View.VISIBLE) v.requestFocus();
        });
    }

    void updateHud(int score, int stars, int lives) {
        String s = fmt(score);
        if (!s.contentEquals(scoreValue.getText())) scoreValue.setText(s);
        String st = Integer.toString(stars);
        if (!st.contentEquals(starsValue.getText())) starsValue.setText(st);
        for (int i = 0; i < 3; i++) {
            hearts[i].setAlpha(i < lives ? 1f : 0.22f);
        }
    }

    void reward(int score, int stars, int lives, boolean trick) {
        TextView value = trick ? scoreValue : starsValue;
        updateHud(score, stars, lives);
        value.animate().cancel();
        value.setPivotX(value == scoreValue ? 0f : value.getWidth());
        value.setScaleX(1.18f);
        value.setScaleY(1.18f);
        value.animate().scaleX(1f).scaleY(1f).setDuration(170).start();
    }

    void flashHit() {
        flashView.animate().cancel();
        flashView.setAlpha(0.55f);
        flashView.animate().alpha(0f).setDuration(400).start();
    }
}
