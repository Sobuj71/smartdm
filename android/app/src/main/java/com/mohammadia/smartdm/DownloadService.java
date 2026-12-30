package com.mohammadia.smartdm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** ডাউনলোড চলার সময় নোটিফিকেশন দেখায়, অ্যাপ বন্ধ করলেও কাজ চালু রাখে। */
public class DownloadService extends Service {
    static final String CH_PROGRESS = "progress", CH_DONE = "done_v2";
    static final int ID = 1001;
    static final String ACT_PAUSE_ALL = "com.mohammadia.smartdm.PAUSE_ALL";

    final Handler h = new Handler(Looper.getMainLooper());
    PowerManager.WakeLock wake;
    WifiManager.WifiLock wifi;
    int idleTicks;

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel p = new NotificationChannel(CH_PROGRESS, T.s("ch_progress"), NotificationManager.IMPORTANCE_LOW);
        p.setShowBadge(false);
        nm.createNotificationChannel(p);
        // শেষ হলে ওপরে ভেসে ওঠে; আগের চ্যানেলের গুরুত্ব বদলানো যায় না, তাই নতুন চ্যানেল
        nm.createNotificationChannel(new NotificationChannel(CH_DONE, T.s("ch_done"), NotificationManager.IMPORTANCE_HIGH));
        nm.deleteNotificationChannel("done");
    }

    static Notification.Builder builder(Context c, String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
    }

    // নোটিফিকেশনে SmartDM-এর নতুন লোগো (কিছু ফোন অ্যাপের পুরনো আইকন মনে রেখে দেয়, তাই নিজের ছবি দেওয়া হয়)
    private static android.graphics.Bitmap logoBmp;
    static android.graphics.Bitmap logo(Context c) {
        if (logoBmp == null) { try { logoBmp = android.graphics.BitmapFactory.decodeResource(c.getResources(), R.drawable.notif_logo); } catch (Throwable ignored) { } }
        return logoBmp;
    }

    static int piFlags() { return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0); }

    Notification build() {
        int active = Hub.countActive(), queued = Hub.countQueued();
        Item first = null;
        for (Item it : Hub.snapshot()) if (it.isActive()) { first = it; break; }
        Intent open = new Intent(this, first != null ? DetailActivity.class : MainActivity.class);
        if (first != null) open.putExtra("id", first.id);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, piFlags());
        Intent pa = new Intent(this, DownloadService.class).setAction(ACT_PAUSE_ALL);
        PendingIntent ppi = PendingIntent.getService(this, 2, pa, piFlags());

        Notification.Builder b = builder(this, CH_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setLargeIcon(logo(this))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setShowWhen(false);
        if (active == 0) {
            b.setContentTitle("SmartDM").setContentText(ZipOpen.busy.get() > 0 ? T.s("zip_busy") : queued > 0 ? T.f("n_waiting", queued) : T.s("n_ready"));
        } else {
            String title = active == 1 && first != null ? first.name : T.f("n_running", active);
            String txt = Fmt.speed(Hub.totalSpeed);
            if (first != null && first.total > 0) txt = Fmt.pct0(first.frac()) + " • " + txt + (first.eta() >= 0 ? " • " + Fmt.time(first.eta()) : "");
            if (queued > 0) txt += " • " + T.f("n_waiting", queued);
            b.setContentTitle(title).setContentText(T.s("x_running") + " • " + txt);
            if (first != null) {
                android.graphics.Bitmap t = Thumbs.of(first);
                if (t != null) b.setLargeIcon(t);
            }
            if (active > 1) {   // কয়েকটা একসাথে: প্রতিটার নাম আর কত শতাংশ
                Notification.InboxStyle box = new Notification.InboxStyle();
                int lines = 0;
                for (Item it : Hub.snapshot()) {
                    if (!it.isActive() || lines++ >= 5) continue;
                    box.addLine((it.total > 0 ? Fmt.pct0(it.frac()) : Fmt.size(it.done)) + " • " + it.name);
                }
                b.setStyle(box);
            }
            if (first != null && first.total > 0) b.setProgress(1000, (int) (first.frac() * 1000), false);
            else b.setProgress(0, 0, true);
            b.addAction(new Notification.Action.Builder(null, T.s("pause_all"), ppi).build());
        }
        return b.build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACT_PAUSE_ALL.equals(intent.getAction())) Hub.pauseAll();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(ID, build());
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        locks(true);
        h.removeCallbacks(loop);
        h.postDelayed(loop, 1000);
        return START_NOT_STICKY;
    }

    final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!Hub.busy()) {
                if (++idleTicks >= 3) { locks(false); stopForeground(true); stopSelf(); return; }
            } else idleTicks = 0;
            try { getSystemService(NotificationManager.class).notify(ID, build()); } catch (Exception ignored) { }
            h.postDelayed(this, 1000);
        }
    };

    void locks(boolean on) {
        try {
            if (on && Prefs.background()) {
                if (wake == null) {
                    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                    wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartDM:download");
                    wake.setReferenceCounted(false);
                }
                if (!wake.isHeld()) wake.acquire(6 * 60 * 60 * 1000L);
                if (wifi == null) {
                    WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                    wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SmartDM:wifi");
                    wifi.setReferenceCounted(false);
                }
                if (!wifi.isHeld()) wifi.acquire();
            } else {
                if (wake != null && wake.isHeld()) wake.release();
                if (wifi != null && wifi.isHeld()) wifi.release();
            }
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() { h.removeCallbacks(loop); locks(false); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }

    static void notifyDone(Context c, Item it) {
        if (!it.notifyWhenDone) return;
        postDone(c, it, null);   // আগে খবর, তারপর ছবি তৈরি হলে সেটাসহ
        new Thread(() -> {
            try {
                android.graphics.Bitmap t = Thumbs.load(c, it);
                if (t != null) postDone(c, it, t);
            } catch (Throwable ignored) { }
        }, "done-thumb").start();
    }

    private static void postDone(Context c, Item it, android.graphics.Bitmap thumb) {
        try {
            Intent open = Store.openIntent(it);
            if (open == null) open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, (int) (3000 + it.id), open, piFlags());
            Notification.Builder b = builder(c, CH_DONE)
                    .setSmallIcon(R.drawable.ic_stat_smartdm)
                    .setLargeIcon(thumb != null ? thumb : logo(c))
                    .setContentTitle(T.s("x_done"))
                    .setContentText(it.name + " • " + Fmt.size(it.total))
                    .setContentIntent(pi)
                    .setSubText(SaveDir.label(it.saveDir))
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .addAction(new Notification.Action.Builder(null, T.s("x_open"), pi).build());
            Intent share = Store.shareIntent(it);
            if (share != null) b.addAction(new Notification.Action.Builder(null, T.s("x_share"), PendingIntent.getActivity(c, (int) (6000 + it.id), share, piFlags())).build());
            int type = ListFilter.typeOf(it);
            if (thumb != null && (type == 1 || type == 5)) b.setStyle(new Notification.BigPictureStyle().bigPicture(thumb).bigLargeIcon((android.graphics.Bitmap) null));
            c.getSystemService(NotificationManager.class).notify((int) (5000 + it.id), b.build());
        } catch (Exception ignored) { }
    }

    static void notifyFailed(Context c, Item it) {
        try {
            Intent open = new Intent(c, DetailActivity.class).putExtra("id", it.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, (int) (4000 + it.id), open, piFlags());
            Notification n = builder(c, CH_DONE)
                    .setSmallIcon(R.drawable.ic_stat_smartdm)
                    .setLargeIcon(logo(c))
                    .setContentTitle(T.s("n_failed"))
                    .setContentText(it.name + (it.error != null ? " • " + it.error : ""))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            c.getSystemService(NotificationManager.class).notify((int) (5000 + it.id), n);
        } catch (Exception ignored) { }
    }
}
