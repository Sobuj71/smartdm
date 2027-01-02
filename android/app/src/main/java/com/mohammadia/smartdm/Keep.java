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
import android.util.Log;

/**
 * ফাইল দেওয়া-নেওয়া বা ডিভাইস সংযোগ চালু থাকার সময় অ্যাপ পেছনে গেলেও কাজ চলতে থাকে:
 * foreground service (নইলে Android অ্যাপটাকে জমিয়ে রাখে), সাথে CPU আর Wi-Fi জাগিয়ে রাখা। কিছু না থাকলে নিজে বন্ধ।
 */
public class Keep extends Service {
    private static final int ID = 1006;
    private static final String CH = "keep";
    private final Handler h = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;
    private int quiet;

    private static boolean needed() {
        if (Share.receiving() || Share.sending || Link.on() || Link.asking || Access.on() || !Access.clients.isEmpty()) return true;
        for (Share.Session s : Share.sessions) { s.expire(); if (!s.finished()) return true; }
        return false;
    }

    static void start(Context c) {
        try {
            Intent i = new Intent(c.getApplicationContext(), Keep.class);
            if (Build.VERSION.SDK_INT >= 26) c.getApplicationContext().startForegroundService(i);
            else c.getApplicationContext().startService(i);
        } catch (Exception e) {
            Log.w("SmartDM", "KEEP " + e);
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            // শুরুর মুহূর্তে কাজটা তখনো তালিকায় না-ও থাকতে পারে, তাই পরপর কয়েকবার ফাঁকা পেলে তবে বন্ধ
            quiet = needed() ? 0 : quiet + 1;
            if (quiet >= 5) { stopSelf(); return; }
            h.postDelayed(this, 2000);
        }
    };

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, T.s("keep_channel"), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 11, new Intent(this, MainActivity.class).putExtra("tab", 5), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(T.s("keep_title"))
                .setContentText(T.s("keep_text"))
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(ID, n);
        if (wake == null) {
            wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartDM:share");
            wake.setReferenceCounted(false);
            wake.acquire();
            wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SmartDM:share");
            wifi.setReferenceCounted(false);
            wifi.acquire();
            Log.i("SmartDM", "KEEP on");
        }
        quiet = 0;
        h.removeCallbacks(tick);
        h.postDelayed(tick, 2000);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        h.removeCallbacks(tick);
        if (wake != null && wake.isHeld()) wake.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        Log.i("SmartDM", "KEEP off");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
