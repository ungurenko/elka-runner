package com.ungurenko.elkarunner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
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
    private TextView scoreValue, starsValue, hintView;
    private final View[] hearts = new View[3];
    private View flashView;

    private FrameLayout menuOverlay, howOverlay, pauseOverlay, overOverlay;
    private TextView menuBest, overScore, overBest, overStars;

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

        // ---------- Menu screen ----------
        LinearLayout menuCard = makeCard(440);
        menuCard.addView(makeText("СВОБОДНЫЙ СПУСК  ·  ЁЛКА  ·  ГОРЫ", 12, 0xFF9FD3FF, "sans-serif-medium", 0.18f, Gravity.CENTER));
        TextView title = makeText("ЁЛКА-РАННЕР", 44, GOLD, "sans-serif-black", 0.02f, Gravity.CENTER);
        title.setShadowLayer(14f, 0f, 4f, 0xCC000000);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        menuCard.addView(title, tlp);
        menuBest = makeText("Рекорд: 0", 17, 0xFFFFE9A8, "sans-serif-medium", 0.04f, Gravity.CENTER);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0x33FFD43B);
        pill.setCornerRadius(dp(20));
        menuBest.setBackground(pill);
        menuBest.setPadding(dp(20), dp(6), dp(20), dp(6));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(10);
        blp.bottomMargin = dp(14);
        menuCard.addView(menuBest, blp);
        btnPlay = makeButton("Играть", true, 25);
        menuCard.addView(btnPlay, buttonLp(0));
        btnHow = makeButton("Как играть", false, 20);
        menuCard.addView(btnHow, buttonLp(dp(12)));
        TextView foot = makeText("Пульт: влево / вправо — выбор, OK — подтвердить", 12, MUTED, "sans-serif", 0.02f, Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(16);
        menuCard.addView(foot, flp);
        FrameLayout.LayoutParams mlp = (FrameLayout.LayoutParams) menuCard.getLayoutParams();
        mlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        mlp.width = dp(410);
        mlp.leftMargin = dp(56);
        menuCard.setLayoutParams(mlp);
        menuOverlay = wrapOverlay(menuCard);

        // ---------- How to play ----------
        LinearLayout howCard = makeCard(500);
        howCard.addView(makeText("Как играть", 30, GOLD, "sans-serif-black", 0.02f, Gravity.CENTER));
        TextView body = makeText(
                "Ты свободно спускаешься с горы на сноуборде.\n\n" +
                "Влево / вправо — манёвр (держи кнопку, чтобы поворачивать)\n" +
                "OK — прыжок, а в воздухе — сальто-трюк (+50 очков за оборот)\n" +
                "Трамплины подбрасывают высоко — приземляйся после трюка\n" +
                "Back — пауза\n\n" +
                "Объезжай снеговиков, подарки и льдины, собирай золотые звёзды. " +
                "У тебя три жизни, а скорость растёт с каждым метром!",
                16, WHITE, "sans-serif", 0f, Gravity.START);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(12);
        howCard.addView(body, hlp);
        btnHowBack = makeButton("Понятно", true, 22);
        howCard.addView(btnHowBack, buttonLp(dp(16)));
        howOverlay = wrapOverlay(howCard);

        // ---------- Pause ----------
        LinearLayout pauseCard = makeCard(380);
        pauseCard.addView(makeText("Пауза", 34, GOLD, "sans-serif-black", 0.02f, Gravity.CENTER));
        btnResume = makeButton("Продолжить", true, 23);
        pauseCard.addView(btnResume, buttonLp(dp(18)));
        btnRestart = makeButton("Заново", false, 20);
        pauseCard.addView(btnRestart, buttonLp(dp(10)));
        btnPauseMenu = makeButton("В меню", false, 20);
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
        btnRetry = makeButton("Ещё раз", true, 24);
        overCard.addView(btnRetry, buttonLp(0));
        btnOverMenu = makeButton("В меню", false, 20);
        overCard.addView(btnOverMenu, buttonLp(dp(12)));
        overOverlay = wrapOverlay(overCard);

        root.addView(menuOverlay, fullLp());
        root.addView(howOverlay, fullLp());
        root.addView(pauseOverlay, fullLp());
        root.addView(overOverlay, fullLp());

        hideAllOverlays();
        hudBar.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------ builders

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
        bg.setColor(0xEE0D1740);
        bg.setCornerRadius(dp(28));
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

    private TextView makeButton(String label, boolean primary, float textSp) {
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
        if (primary) {
            tv.setTextColor(new ColorStateList(states, new int[]{DARK, DARK, WHITE}));
            tv.setBackground(buttonBackground(0xFFFFD43B, 0xFFFFFFFF, 0xFFFF8A3D, 0x33FFFFFF));
        } else {
            tv.setTextColor(new ColorStateList(states, new int[]{DARK, DARK, 0xFFF2F5FF}));
            tv.setBackground(buttonBackground(0xFFFFD43B, 0xFFFFFFFF, 0x26FFFFFF, 0x55FFFFFF));
        }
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
        g.setColor(fill);
        g.setCornerRadius(dp(18));
        g.setStroke(Math.max(1, strokeWidth), stroke);
        return g;
    }

    private void buildHud() {
        hudBar = new LinearLayout(ctx);
        hudBar.setOrientation(LinearLayout.HORIZONTAL);
        hudBar.setGravity(Gravity.CENTER_VERTICAL);
        hudBar.setPadding(dp(38), dp(20), dp(38), 0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        hudBar.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(makeText("ОЧКИ", 12, MUTED, "sans-serif-medium", 0.2f, Gravity.START));
        scoreValue = makeText("0", 32, WHITE, "sans-serif-black", 0.02f, Gravity.START);
        scoreValue.setShadowLayer(8f, 0f, 3f, 0xAA000000);
        left.addView(scoreValue);
        hudBar.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout center = new LinearLayout(ctx);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) {
            View heart = new View(ctx);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(0xFFFF4F63);
            g.setStroke(dp(2), 0xFFFFFFFF);
            heart.setBackground(g);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(22), dp(22));
            hlp.leftMargin = dp(5);
            hlp.rightMargin = dp(5);
            center.addView(heart, hlp);
            hearts[i] = heart;
        }
        hudBar.addView(center, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView starLabel = makeText("ЗВЁЗДЫ", 12, MUTED, "sans-serif-medium", 0.2f, Gravity.END);
        right.addView(starLabel);
        starsValue = makeText("0", 32, GOLD, "sans-serif-black", 0.02f, Gravity.END);
        starsValue.setShadowLayer(8f, 0f, 3f, 0xAA000000);
        right.addView(starsValue);
        hudBar.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(hudBar);
    }

    private void buildHint() {
        hintView = makeText("Влево / вправо — манёвр     OK — прыжок и трюк     Back — пауза", 16, 0xFFF2F5FF, "sans-serif-medium", 0.02f, Gravity.CENTER);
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

    void hideAllOverlays() {
        menuOverlay.setVisibility(View.GONE);
        howOverlay.setVisibility(View.GONE);
        pauseOverlay.setVisibility(View.GONE);
        overOverlay.setVisibility(View.GONE);
    }

    void showMenu(int best) {
        hideAllOverlays();
        hudBar.setVisibility(View.GONE);
        hintView.setVisibility(View.GONE);
        hintView.animate().cancel();
        flashView.setAlpha(0f);
        menuBest.setText("Рекорд: " + fmt(best));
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
        hintView.setVisibility(View.VISIBLE);
        hintView.setAlpha(1f);
        hintView.animate().cancel();
        hintView.animate().alpha(0f).setStartDelay(5500).setDuration(700).start();
        updateHud(0, 0, 3);
    }

    void showPause() {
        pauseOverlay.setVisibility(View.VISIBLE);
        focus(btnResume);
    }

    void showGameOver(int score, int best, boolean record, int stars, int tricks) {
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
            hearts[i].setVisibility(i < lives ? View.VISIBLE : View.INVISIBLE);
        }
    }

    void flashHit() {
        flashView.animate().cancel();
        flashView.setAlpha(0.55f);
        flashView.animate().alpha(0f).setDuration(400).start();
    }
}
