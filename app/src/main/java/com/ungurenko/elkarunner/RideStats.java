package com.ungurenko.elkarunner;

import java.util.Locale;

/** Real GL frame intervals, before simulation clamping. UI reads only on pause/finish. */
final class RideStats {
    private long elapsed, window;
    private int frames, windowFrames, width, height;
    private double worst;

    synchronized void reset() {
        elapsed = window = 0;
        frames = windowFrames = width = height = 0;
        worst = Double.POSITIVE_INFINITY;
    }

    synchronized void record(long ns, int w, int h) {
        if (ns <= 0 || w <= 0 || h <= 0) return;
        if (width != w || height != h) {
            reset();
            width = w;
            height = h;
        }
        elapsed += ns;
        frames++;
        window += ns;
        windowFrames++;
        if (window >= 1_000_000_000L) {
            worst = Math.min(worst, windowFrames * 1e9 / window);
            window = 0;
            windowFrames = 0;
        }
    }

    synchronized String summary() {
        if (elapsed < 1_000_000_000L) return "Для замера нужна секунда спуска";
        return String.format(Locale.forLanguageTag("ru"), "%d×%d  ·  %d с  ·  кадр/с\nВ среднем %.1f  ·  Мин. за 1 с %.1f",
                width, height, elapsed / 1_000_000_000L, frames * 1e9 / elapsed, worst);
    }
}
