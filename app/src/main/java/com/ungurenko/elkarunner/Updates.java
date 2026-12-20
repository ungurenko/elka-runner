package com.ungurenko.elkarunner;

import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class Updates {
    private final MainActivity host;
    private final Hud hud;
    private final SharedPreferences prefs;
    private Thread task;
    private boolean foreground, prompted, returningFromSettings, ready;
    private Release available;
    private long checked;
    private String current;

    Updates(MainActivity host, Hud hud) {
        this.host = host;
        this.hud = hud;
        prefs = host.getSharedPreferences("updates", Context.MODE_PRIVATE);
        try { current = Release.installed(host).versionName; }
        catch (Exception e) { current = ""; }
        hud.updateClose.setOnClickListener(v -> close());
        UpdateJob.schedule(host);
    }

    void resume() {
        foreground = true;
        if (returningFromSettings) {
            returningFromSettings = false;
            if (host.getPackageManager().canRequestPackageInstalls()) download();
            else offer();
        } else if (ready) install();
        else if (host.inMenu()) {
            if ("open.update".equals(host.getIntent().getAction())) {
                host.getIntent().setAction(null);
                check(true);
            } else if (checked == 0 || android.os.SystemClock.elapsedRealtime() - checked > 3600000) check(false);
        }
    }

    void pause() { foreground = false; }

    void destroy() {
        if (task != null) task.interrupt();
        task = null;
    }

    void close() {
        destroy();
        ready = returningFromSettings = false;
        if (available != null) prefs.edit().putString("later", available.version)
                .putLong("until", System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1)).apply();
        host.leaveUpdates();
    }

    private void card(String title, String text, String action, Runnable next, String close) {
        host.enterUpdates();
        hud.updateCard(title, text, action, close);
        hud.updateAction.setOnClickListener(next == null ? null : v -> next.run());
    }

    private void post(Runnable action) {
        Thread source = Thread.currentThread();
        host.runOnUiThread(() -> { if (task == source) action.run(); });
    }

    void check(boolean manual) {
        destroy();
        available = null;
        checked = android.os.SystemClock.elapsedRealtime();
        if (manual) card("Проверяем обновления", "Установлена версия " + current, null, null, "Назад");
        task = new Thread(() -> {
            try {
                Release release = Release.check(host);
                post(() -> {
                    available = release;
                    hud.btnUpdates.setText(release == null ? "Обновления" : "Обновить до " + release.version);
                    if (release == null) {
                        if (manual) upToDate();
                    } else if (manual || (foreground && host.inMenu() && !prompted &&
                            !(release.version.equals(prefs.getString("later", "")) &&
                                    System.currentTimeMillis() < prefs.getLong("until", 0)))) offer();
                });
            } catch (Exception e) {
                android.util.Log.w("Updates", "Release check failed", e);
                if (manual) post(() -> card("Проверка не удалась", "Проверьте доступ к интернету и GitHub.\nИграть можно без сети.",
                        "Повторить", () -> check(true), "В меню"));
            }
        });
        task.start();
    }

    private void upToDate() {
        if (Build.VERSION.SDK_INT >= 33 && host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            card("Установлена версия " + current, "Это последняя версия. Хотите получать уведомления о новых выпусках?",
                    "Включить уведомления", () -> {
                        host.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 390);
                        close();
                    }, "В меню");
        } else card("Игра обновлена", "Установлена последняя версия · " + current, null, null, "В меню");
    }

    private void offer() {
        prompted = true;
        card("Доступна версия " + available.version, available.notes,
                String.format(new Locale("ru"), "Обновить · %.1f МБ", available.size / 1048576.0),
                this::prepare, "Позже");
    }

    private void prepare() {
        if (host.getPackageManager().canRequestPackageInstalls()) { download(); return; }
        card("Разрешите установку", "В настройках разрешите игре «Ёлка-раннер» устанавливать приложения. Затем вернитесь в игру.",
                "Открыть настройки", () -> {
                    try {
                        returningFromSettings = true;
                        host.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + host.getPackageName())));
                    } catch (RuntimeException e) {
                        returningFromSettings = false;
                        card("Настройки недоступны", "Разрешите установку из неизвестных источников для игры в настройках телевизора.",
                                "Повторить", this::prepare, "В меню");
                    }
                }, "Позже");
    }

    private void download() {
        card("Загрузка версии " + available.version, "0 %", null, null, "Отмена");
        hud.progress.setProgress(0);
        hud.progress.setVisibility(View.VISIBLE);
        Release release = available;
        task = new Thread(() -> {
            try {
                release.download(host, value -> post(() -> {
                    hud.progress.setProgress(value);
                    hud.updateBody.setText(value == 100 ? "Проверяем файл…" : value + " %");
                }));
                post(() -> { ready = true; if (foreground) install(); });
            } catch (Exception e) {
                android.util.Log.w("Updates", "Download failed", e);
                post(() -> card("Обновление остановлено", e instanceof SecurityException ?
                        "Файл не прошёл проверку. Текущая версия сохранена." :
                        "Проверьте подключение к интернету и свободное место.",
                        "Повторить", () -> check(true), "В меню"));
            }
        });
        task.start();
    }

    private void install() {
        ready = false;
        offer();
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(UpdateProvider.uri(host), "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            card("Установщик недоступен", "Проверьте разрешение на установку приложений.",
                    "Повторить", this::prepare, "В меню");
        }
    }
}
