package com.ungurenko.elkarunner;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntConsumer;

final class Release {
    private static final String REPO = "ungurenko/elka-runner";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    final String version, notes, url, hash;
    final int size;

    private Release(JSONObject data, JSONObject apk) throws Exception {
        version = data.getString("tag_name").replaceFirst("^v", "");
        url = apk.getString("browser_download_url");
        size = apk.getInt("size");
        hash = apk.getString("digest");
        if (!url.startsWith("https://github.com/" + REPO + "/releases/download/" + data.getString("tag_name") + "/")
                || size <= 0 || size > 128*1024*1024 || !hash.matches("sha256:[0-9a-f]{64}"))
            throw new IOException("Invalid release");
        StringBuilder text = new StringBuilder();
        for (String line : data.optString("body", "").split("\\r?\\n")) {
            if (!line.startsWith("- ") && !line.startsWith("* ")) continue;
            if (text.length() > 0) text.append("\n");
            text.append("• ").append(line.substring(2).replace("**", "").replace("`", ""));
            if (text.length() >= 180 || text.toString().split("\n").length >= 3) break;
        }
        notes = text.length() == 0 ? "Доступна новая версия игры." : text.toString();
    }

    static boolean newer(String next, String current) throws IOException {
        if (!next.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}")) throw new IOException("Invalid tag");
        String[] a = next.split("\\."), b = current.split("\\.");
        for (int i = 0; i < 3; i++) {
            int diff = (i < a.length ? Integer.parseInt(a[i]) : 0) - (i < b.length ? Integer.parseInt(b[i]) : 0);
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static PackageInfo installed(Context c) throws Exception {
        return c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "ElkaRunner-AndroidTV");
        conn.setUseCaches(false);
        return conn;
    }

    static Release check(Context c) throws Exception {
        HttpURLConnection conn = open(API);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = conn.getInputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1;) {
                if (bytes.size() + n > 1024*1024) throw new IOException();
                bytes.write(buf, 0, n);
            }
        } finally { conn.disconnect(); }
        JSONObject data = new JSONObject(bytes.toString("UTF-8"));
        if (data.getBoolean("draft") || data.getBoolean("prerelease") ||
                !newer(data.getString("tag_name").replaceFirst("^v", ""), installed(c).versionName)) return null;
        JSONArray assets = data.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (asset.getString("name").matches("ElkaRunner-v[0-9.]+\\.apk")) return new Release(data, asset);
        }
        throw new IOException("Missing APK");
    }

    void download(Context c, IntConsumer progress) throws Exception {
        File tmp = File.createTempFile("update", ".apk", c.getCacheDir());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            HttpURLConnection conn = open(url);
            int total = 0, last = -1;
            try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[32768];
                for (int n; (n = in.read(buf)) != -1;) {
                    total += n;
                    if (Thread.currentThread().isInterrupted() || total > size) throw new IOException();
                    digest.update(buf, 0, n);
                    out.write(buf, 0, n);
                    int pct = (int)(100L * total / size);
                    if (pct != last) progress.accept(last = pct);
                }
            } finally { conn.disconnect(); }
            StringBuilder actual = new StringBuilder("sha256:");
            for (byte b : digest.digest()) actual.append(String.format(Locale.ROOT, "%02x", b));
            if (total != size || !hash.contentEquals(actual)) throw new SecurityException();
            PackageInfo old = installed(c);
            PackageInfo apk = c.getPackageManager().getPackageArchiveInfo(tmp.getPath(), PackageManager.GET_SIGNATURES);
            if (apk == null || !old.packageName.equals(apk.packageName) || apk.versionCode <= old.versionCode
                    || old.signatures == null || old.signatures.length == 0 || !Arrays.equals(old.signatures, apk.signatures)
                    || newer(version, apk.versionName) || newer(apk.versionName, version)) throw new SecurityException();
            if (Thread.currentThread().isInterrupted() || !tmp.renameTo(UpdateProvider.file(c))) throw new IOException();
        } finally { tmp.delete(); }
    }
}
