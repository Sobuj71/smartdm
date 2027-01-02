package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** এই ফোনের পর্দা অনুমোদিত যন্ত্রকে দেখানো। চালু থাকা পর্যন্ত নোটিফিকেশন থাকে, "বন্ধ করুন" বোতামসহ। */
public class ScreenService extends Service {
    private static final int ID = 1007;
    private static final String CH = "screen", ACT_OFF = "com.mohammadia.smartdm.SCREEN_OFF";
    private static volatile ScreenService running;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private AccessCore.Frame last;
    private AudioRecord sound;
    private final ByteArrayOutputStream heard = new ByteArrayOutputStream();
    private volatile long soundAsked;

    static boolean on() { return running != null; }

    static void start(Context c, int result, Intent data) {
        Intent i = new Intent(c, ScreenService.class).putExtra("result", result).putExtra("data", data);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void finish() {
        ScreenService s = running;
        if (s != null) new Handler(Looper.getMainLooper()).post(s::stopSelf);
    }

    static AccessCore.Frame frame() {
        ScreenService s = running;
        return s == null ? null : s.grab();
    }

    static byte[] audio() {
        ScreenService s = running;
        return s == null ? null : s.take();
    }

    /** জমা শব্দ; একটু না জমলে অল্প অপেক্ষা */
    private byte[] take() {
        if (sound == null) return null;
        soundAsked = SystemClock.elapsedRealtime();
        for (int i = 0; ; i++) {
            synchronized (heard) {
                if (heard.size() >= AccessCore.AUDIO_RATE * 4 / 10 || i >= 20) {
                    byte[] b = heard.toByteArray();
                    heard.reset();
                    return b;
                }
            }
            SystemClock.sleep(15);
        }
    }

    /** অন্য অ্যাপের বাজানো গান-ভিডিওর শব্দ (Android 10+); যে অ্যাপ নিষেধ করে রেখেছে তারটা আসে না */
    private void listen() {
        if (Build.VERSION.SDK_INT < 29 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
        try {
            AudioPlaybackCaptureConfiguration what = new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build();
            AudioRecord r = new AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(what)
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(AccessCore.AUDIO_RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
                    .build();
            r.startRecording();
            sound = r;
            Thread t = new Thread(() -> {
                byte[] buf = new byte[4096];
                while (sound == r) {
                    int n = r.read(buf, 0, buf.length);
                    if (n <= 0) break;
                    // কেউ না শুনলে জমানো হয় না
                    if (SystemClock.elapsedRealtime() - soundAsked > 2000) continue;
                    synchronized (heard) {
                        if (heard.size() > AccessCore.AUDIO_RATE * 4) heard.reset();
                        heard.write(buf, 0, n);
                    }
                }
                r.release();
            }, "screen-audio");
            t.start();
        } catch (Exception e) {
            Log.w("SmartDM", "SCREEN audio " + e);
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && ACT_OFF.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, T.s("scr_title"), NotificationManager.IMPORTANCE_LOW));
        PendingIntent off = PendingIntent.getService(this, 12, new Intent(this, ScreenService.class).setAction(ACT_OFF), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(T.s("scr_live"))
                .setContentText(T.s("scr_live_text"))
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, T.s("acc_off"), off).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(ID, n);
        Intent data = i == null ? null : i.getParcelableExtra("data");
        if (data == null || projection != null) { if (projection == null) stopSelf(); return START_NOT_STICKY; }
        try {
            projection = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).getMediaProjection(i.getIntExtra("result", Activity.RESULT_CANCELED), data);
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            }, new Handler(Looper.getMainLooper()));
            Point size = new Point();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
            float k = Math.min(1f, 720f / Math.min(size.x, size.y));
            int w = Math.round(size.x * k) & ~1, h = Math.round(size.y * k) & ~1;
            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
            display = projection.createVirtualDisplay("smartdm", w, h, getResources().getDisplayMetrics().densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, null);
            listen();
            running = this;
            Log.i("SmartDM", "SCREEN on " + w + "x" + h);
        } catch (Exception e) {
            Log.w("SmartDM", "SCREEN " + e);
            stopSelf();
        }
        Access.version++;
        return START_NOT_STICKY;
    }

    /** সর্বশেষ ছবি; পর্দা না বদলালে আগেরটাই */
    private synchronized AccessCore.Frame grab() {
        if (reader == null) return last;
        try (Image img = reader.acquireLatestImage()) {
            if (img != null) {
                Image.Plane p = img.getPlanes()[0];
                int w = img.getWidth(), h = img.getHeight(), wide = p.getRowStride() / p.getPixelStride();
                ByteBuffer buf = p.getBuffer();
                Bitmap full = Bitmap.createBitmap(wide, h, Bitmap.Config.ARGB_8888);
                full.copyPixelsFromBuffer(buf);
                Bitmap cut = wide == w ? full : Bitmap.createBitmap(full, 0, 0, w, h);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                cut.compress(Bitmap.CompressFormat.JPEG, 55, out);
                last = new AccessCore.Frame(out.toByteArray(), w, h);
                if (cut != full) cut.recycle();
                full.recycle();
            }
        } catch (Exception e) {
            Log.w("SmartDM", "SCREEN frame " + e);
        }
        return last;
    }

    @Override public synchronized void onDestroy() {
        running = null;
        AudioRecord r = sound;
        sound = null;
        if (r != null) try { r.stop(); } catch (Exception ignored) { }
        if (display != null) display.release();
        if (reader != null) reader.close();
        reader = null;
        last = null;
        if (projection != null) projection.stop();
        Access.version++;
        Log.i("SmartDM", "SCREEN off");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
