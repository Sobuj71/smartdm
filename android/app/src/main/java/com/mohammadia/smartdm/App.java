package com.mohammadia.smartdm;

import android.app.Application;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        T.bn = !"en".equals(Prefs.lang());
        DownloadService.channels(this);
        Hub.init(this);
        // yt-dlp প্রথমবার চালু হতে কয়েক সেকেন্ড লাগে, তাই আলাদা থ্রেডে
        new Thread(() -> {
            String err = null;
            try {
                YoutubeDL.getInstance().init(this);
                try { FFmpeg.getInstance().init(this); } catch (Throwable ignored) { }
            } catch (Throwable e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            Hub.ytInitDone(err);
            android.util.Log.i("SmartDM", err == null ? "YT ready" : "YT init failed: " + err);
            if (err == null) autoUpdate();
        }, "yt-init").start();
        if (Hub.busy()) Hub.kick();
        new Thread(this::ping, "stats-ping").start();
    }

    /** কতজন অ্যাপ ব্যবহার করছে: দিনে একবার এলোমেলো ইনস্টল-আইডি, ভার্সন আর 'android' পাঠায়। নাম, ফাইল, লিংক কিছুই না। সেটিংস থেকে বন্ধ করা যায়। */
    void ping() {
        try {
            if (!Prefs.stats()) return;
            String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
            if (day.equals(Prefs.pingDay())) return;
            String ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            String body = "{\"id\":\"" + Prefs.installId() + "\",\"p\":\"android\",\"v\":\"" + (ver == null ? "" : ver.replaceAll("[^0-9A-Za-z._-]", "")) + "\"}";
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://smartdm.sksobuj7171.workers.dev/api/ping").openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(15000); c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
            if (c.getResponseCode() == 200) Prefs.pingDay(day);
            c.disconnect();
        } catch (Throwable ignored) { }
    }

    /** ফেসবুক/টিকটক প্রায়ই বদলায়, তাই yt-dlp তিন দিনে একবার নিজে থেকে আপডেট হয়। */
    void autoUpdate() {
        if (System.currentTimeMillis() - Prefs.ytUpdated() < 3L * 24 * 3600 * 1000) return;
        try {
            YoutubeDL.UpdateStatus st = YoutubeDL.getInstance().updateYoutubeDL(this, YoutubeDL.UpdateChannel._STABLE);
            Prefs.ytUpdated(System.currentTimeMillis());
            android.util.Log.i("SmartDM", "YT update " + st + " " + YoutubeDL.getInstance().versionName(this));
        } catch (Throwable ignored) { }
    }
}
