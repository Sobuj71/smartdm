package com.mohammadia.smartdm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** গান চালানো, স্ক্রিন বন্ধ থাকলেও (নোটিফিকেশনে থামানো/চালানোর বোতাম) */
public class PlayerService extends Service {
    static final String CH = "player", ACT_TOGGLE = "com.mohammadia.smartdm.PLAY_TOGGLE", ACT_STOP = "com.mohammadia.smartdm.PLAY_STOP";
    static final int ID = 1101;
    static MediaPlayer mp;
    static String name = "";
    static PlayerService self;

    static void start(Context c, Uri u, String title) {
        Intent i = new Intent(c, PlayerService.class).setData(u).putExtra("name", title);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void toggle(Context c) { c.startService(new Intent(c, PlayerService.class).setAction(ACT_TOGGLE)); }
    static void seekBy(int ms) { try { if (mp != null) mp.seekTo(Math.max(0, mp.getCurrentPosition() + ms)); } catch (Exception ignored) { } }
    static void seekTo(int ms) { try { if (mp != null) mp.seekTo(ms); } catch (Exception ignored) { } }
    static int duration() { try { return mp != null ? mp.getDuration() : 0; } catch (Exception e) { return 0; } }
    static int position() { try { return mp != null ? mp.getCurrentPosition() : 0; } catch (Exception e) { return 0; } }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        self = this;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, T.s("ch_player"), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        String act = i == null ? null : i.getAction();
        if (ACT_STOP.equals(act)) { stopAll(); return START_NOT_STICKY; }
        if (ACT_TOGGLE.equals(act)) {
            if (mp != null) { if (mp.isPlaying()) mp.pause(); else mp.start(); }
        } else if (i != null && i.getData() != null) {
            release();
            name = i.getStringExtra("name") == null ? "" : i.getStringExtra("name");
            try {
                mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                mp.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
                mp.setDataSource(this, i.getData());
                mp.setOnPreparedListener(MediaPlayer::start);
                mp.setOnCompletionListener(m -> notifyNow());
                mp.prepareAsync();
            } catch (Exception e) {
                Ui.toast(this, T.s("cant_play"));
                stopAll();
                return START_NOT_STICKY;
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, build());
        } catch (Exception e) { stopAll(); }
        return START_NOT_STICKY;
    }

    Notification build() {
        boolean playing = mp != null && mp.isPlaying();
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent tg = PendingIntent.getService(this, 11, new Intent(this, PlayerService.class).setAction(ACT_TOGGLE), fl);
        PendingIntent st = PendingIntent.getService(this, 12, new Intent(this, PlayerService.class).setAction(ACT_STOP), fl);
        PendingIntent open = PendingIntent.getActivity(this, 13, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl);
        return DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(name)
                .setContentText(T.s("ch_player"))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, playing ? T.s("pause") : T.s("play"), tg).build())
                .addAction(new Notification.Action.Builder(null, T.s("cancel"), st).build())
                .build();
    }

    void notifyNow() { try { getSystemService(NotificationManager.class).notify(ID, build()); } catch (Exception ignored) { } }

    static void release() { try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception ignored) { } mp = null; }

    void stopAll() { release(); stopForeground(true); stopSelf(); }

    @Override public void onDestroy() { release(); self = null; super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
