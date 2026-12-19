package com.ungurenko.elkarunner;

/** Small sound-effects / music helper. Safe to call from any thread. */
final class Sfx {
    private final android.content.Context ctx;
    private android.media.SoundPool pool;
    private int idJump, idStar, idHit, idUi, idOver, idGo, idLane;
    private android.media.MediaPlayer music;
    private boolean musicStarted = false;
    private float musicVolume = 0.55f;

    Sfx(android.content.Context ctx) {
        this.ctx = ctx.getApplicationContext();
        try {
            pool = new android.media.SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_GAME)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .build();
            idJump = load("jump.ogg");
            idStar = load("star.ogg");
            idHit = load("hit.ogg");
            idUi = load("ui.ogg");
            idOver = load("over.ogg");
            idGo = load("go.ogg");
            idLane = load("lane.ogg");
        } catch (Throwable t) {
            pool = null;
        }
    }

    private int load(String name) {
        if (pool == null) return 0;
        try (android.content.res.AssetFileDescriptor afd = ctx.getAssets().openFd("audio/" + name)) {
            return pool.load(afd, 1);
        } catch (Exception e) {
            return 0;
        }
    }

    private void play(int id, float vol) {
        if (pool == null || id == 0) return;
        try {
            pool.play(id, vol, vol, 1, 0, 1f);
        } catch (Throwable ignored) { }
    }

    void jump() { play(idJump, 0.85f); }
    void star() { play(idStar, 0.8f); }
    void hit() { play(idHit, 0.95f); }
    void ui() { play(idUi, 0.7f); }
    void go() { play(idGo, 0.85f); }
    void over() { play(idOver, 0.85f); }
    void lane() {
        if (pool == null) return;
        try {
            if (idLane != 0) pool.play(idLane, 0.45f, 0.45f, 1, 0, 1f);
            else if (idUi != 0) pool.play(idUi, 0.35f, 0.35f, 1, 0, 1.25f);
        } catch (Throwable ignored) { }
    }

    void startMusic() {
        try {
            if (music == null) {
                try (android.content.res.AssetFileDescriptor afd = ctx.getAssets().openFd("audio/music.ogg")) {
                    music = new android.media.MediaPlayer();
                    music.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                }
                music.setLooping(true);
                music.setVolume(musicVolume, musicVolume);
                music.prepare();
            }
            if (!music.isPlaying()) music.start();
            musicStarted = true;
        } catch (Throwable t) {
            music = null;
        }
    }

    void pauseMusic() {
        try {
            if (music != null && music.isPlaying()) music.pause();
        } catch (Throwable ignored) { }
    }

    void resumeMusic() {
        try {
            if (music != null && !music.isPlaying()) {
                music.setVolume(musicVolume, musicVolume);
                music.start();
            }
        } catch (Throwable ignored) { }
    }

    void setMusicVolume(float v) {
        musicVolume = v;
        try {
            if (music != null) music.setVolume(v, v);
        } catch (Throwable ignored) { }
    }

    void release() {
        try {
            if (music != null) { music.stop(); music.release(); }
        } catch (Throwable ignored) { }
        music = null;
        try {
            if (pool != null) pool.release();
        } catch (Throwable ignored) { }
        pool = null;
    }
}
