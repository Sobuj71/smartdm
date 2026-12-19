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
