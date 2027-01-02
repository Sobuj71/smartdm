package com.mohammadia.smartdm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** অ্যাক্সেস চালু থাকার সময় সবসময় দেখা যায় এমন নোটিফিকেশন, "বন্ধ করুন" বোতামসহ */
public class AccessService extends Service {
    private static final int ID = 1005;
    private static final String CH = "access", ACT_OFF = "com.mohammadia.smartdm.ACCESS_OFF";
    private static AccessService running;

    static void finish() {
        new Handler(Looper.getMainLooper()).post(() -> { if (running != null && !Access.on()) running.stopSelf(); });
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        running = this;
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, T.s("dev_title"), NotificationManager.IMPORTANCE_LOW));
        AccessCore.Host h = Access.host;
        String who = h == null ? "" : Access.names(h);
        PendingIntent open = PendingIntent.getActivity(this, 9, new Intent(this, MainActivity.class).putExtra("tab", 5), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent off = PendingIntent.getService(this, 10, new Intent(this, AccessService.class).setAction(ACT_OFF), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(who.isEmpty() ? T.s("acc_waiting") : T.s("acc_live"))
                .setContentText(who.isEmpty() ? T.s("acc_waiting_hint") : who)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, T.s("acc_off"), off).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(ID, n);
        if (i != null && ACT_OFF.equals(i.getAction())) Access.stop();
        if (!Access.on()) stopSelf();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { running = null; super.onDestroy(); }

    @Override public IBinder onBind(Intent i) { return null; }
}
