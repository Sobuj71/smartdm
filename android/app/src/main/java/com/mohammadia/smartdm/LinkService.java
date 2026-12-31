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

/** পিসি যুক্ত থাকার সময় নোটিফিকেশন: কে ফোন দেখতে পারছে, আর "সংযোগ কাটুন"। অ্যাপ পেছনে গেলেও সংযোগ থাকে। */
public class LinkService extends Service {
    private static final int ID = 1002;
    private static final String CH = "link", ACT_CUT = "com.mohammadia.smartdm.LINK_CUT";
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!Link.on()) { stopSelf(); return; }
            h.postDelayed(this, 5000);
        }
    };

    private static LinkService running;

    /** সংযোগ কাটলে থামানো; সার্ভিস তখনো চালু না হয়ে থাকলে সে নিজেই প্রথম টিকে থামবে */
    static void finish() {
        new Handler(Looper.getMainLooper()).post(() -> { if (running != null && !Link.on()) running.stopSelf(); });
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        running = this;
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, T.s("sh_link_channel"), NotificationManager.IMPORTANCE_LOW));
        Link.Pc pc = Link.pc;
        PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, MainActivity.class).putExtra("tab", 5), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent cut = PendingIntent.getService(this, 6, new Intent(this, LinkService.class).setAction(ACT_CUT), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(T.f("sh_linked", pc == null ? "PC" : pc.name))
                .setContentText(T.s("sh_link_sees"))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, T.s("sh_unlink"), cut).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(ID, n);
        if (i != null && ACT_CUT.equals(i.getAction())) Link.disconnect();
        h.removeCallbacks(tick);
        h.post(tick);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { h.removeCallbacks(tick); running = null; super.onDestroy(); }

    @Override public IBinder onBind(Intent i) { return null; }
}
