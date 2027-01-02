package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;

import java.nio.ByteBuffer;
import java.util.Collections;

/**
 * অনুমোদিত যন্ত্র থেকে এই ফোনের ক্যামেরা দেখা। ব্যবহারকারী ফোনে চালু করলে তবেই, পুরোটা সময় নোটিফিকেশন থাকে।
 * ক্যামেরা খোলে শুধু ছবি চাওয়া হলে, আর কেউ না চাইলে কয়েক সেকেন্ডেই বন্ধ (Android-এর সবুজ বিন্দুও তখন যায়)।
 */
public class CameraService extends Service {
    private static final int ID = 1008;
    private static final String CH = "camera", ACT_OFF = "com.mohammadia.smartdm.CAMERA_OFF";
    private static final long IDLE = 5000;
    private static volatile CameraService running;

    private HandlerThread thread;
    private Handler bg;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private boolean front;
    private int width, height;
    private volatile AccessCore.Frame last;
    private volatile long asked;

    static boolean on() { return running != null; }

    static void start(Context c) {
        Intent i = new Intent(c, CameraService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void finish() {
        CameraService s = running;
        if (s != null) new Handler(Looper.getMainLooper()).post(s::stopSelf);
    }

    static AccessCore.Frame frame(boolean front) {
        CameraService s = running;
        return s == null ? null : s.grab(front);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && ACT_OFF.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (i == null || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { stopSelf(); return START_NOT_STICKY; }
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, T.s("cam_title"), NotificationManager.IMPORTANCE_LOW));
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, note(false), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            else startForeground(ID, note(false));
        } catch (Exception e) {
            Log.w("SmartDM", "CAMERA " + e);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (thread == null) {
            thread = new HandlerThread("camera");
            thread.start();
            bg = new Handler(thread.getLooper());
        }
        running = this;
        Access.version++;
        Log.i("SmartDM", "CAMERA allowed");
        return START_NOT_STICKY;
    }

    private Notification note(boolean live) {
        PendingIntent off = PendingIntent.getService(this, 13, new Intent(this, CameraService.class).setAction(ACT_OFF), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(T.s(live ? "cam_live" : "cam_ready"))
                .setContentText(T.s("scr_live_text"))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, T.s("acc_off"), off).build())
                .build();
    }

    /** সার্ভার থ্রেডে ডাকা হয়: দরকার হলে ক্যামেরা খুলে প্রথম ছবির জন্য একটু অপেক্ষা */
    private synchronized AccessCore.Frame grab(boolean wantFront) {
        asked = SystemClock.elapsedRealtime();
        if (device == null || front != wantFront) {
            bg.post(() -> open(wantFront));
            last = null;
        }
        long until = SystemClock.elapsedRealtime() + 4000;
        while (last == null && running == this && SystemClock.elapsedRealtime() < until) SystemClock.sleep(40);
        asked = SystemClock.elapsedRealtime();
        return last;
    }

    private final Runnable idle = new Runnable() {
        @Override public void run() {
            if (device == null) return;
            if (SystemClock.elapsedRealtime() - asked > IDLE) close();
            else bg.postDelayed(this, 1000);
        }
    };

    private void open(boolean wantFront) {
        if (device != null && front == wantFront) return;
        close();
        front = wantFront;
        try {
            CameraManager m = (CameraManager) getSystemService(CAMERA_SERVICE);
            String pick = null;
            int turn = 0;
            for (String id : m.getCameraIdList()) {
                CameraCharacteristics c = m.getCameraCharacteristics(id);
                Integer f = c.get(CameraCharacteristics.LENS_FACING), o = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
                boolean match = f != null && f == (wantFront ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK);
                if (match || pick == null) { pick = id; turn = o == null ? 0 : o; }
                if (match) break;
            }
            if (pick == null) return;
            Size best = null;
            for (Size s : m.getCameraCharacteristics(pick).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.JPEG)) {
                boolean fits = Math.max(s.getWidth(), s.getHeight()) <= 1600;
                boolean bestFits = best != null && Math.max(best.getWidth(), best.getHeight()) <= 1600;
                long area = (long) s.getWidth() * s.getHeight(), bestArea = best == null ? 0 : (long) best.getWidth() * best.getHeight();
                if (best == null || (fits && (!bestFits || area > bestArea)) || (!fits && !bestFits && area < bestArea)) best = s;
            }
            width = best.getWidth();
            height = best.getHeight();
            reader = ImageReader.newInstance(width, height, ImageFormat.JPEG, 3);
            reader.setOnImageAvailableListener(r -> {
                try (Image img = r.acquireLatestImage()) {
                    if (img == null) return;
                    ByteBuffer b = img.getPlanes()[0].getBuffer();
                    byte[] data = new byte[b.remaining()];
                    b.get(data);
                    last = new AccessCore.Frame(data, width, height);
                } catch (Exception e) {
                    Log.w("SmartDM", "CAMERA frame " + e);
                }
            }, bg);
            final int rotate = turn;
            m.openCamera(pick, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) {
                    device = d;
                    try {
                        CaptureRequest.Builder req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        req.addTarget(reader.getSurface());
                        req.set(CaptureRequest.JPEG_ORIENTATION, rotate);
                        req.set(CaptureRequest.JPEG_QUALITY, (byte) 70);
                        d.createCaptureSession(Collections.singletonList(reader.getSurface()), new CameraCaptureSession.StateCallback() {
                            @Override public void onConfigured(CameraCaptureSession s) {
                                session = s;
                                try { s.setRepeatingRequest(req.build(), null, bg); } catch (Exception e) { Log.w("SmartDM", "CAMERA " + e); close(); }
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession s) { close(); }
                        }, bg);
                        getSystemService(NotificationManager.class).notify(ID, note(true));
                        bg.postDelayed(idle, 1000);
                    } catch (Exception e) {
                        Log.w("SmartDM", "CAMERA " + e);
                        close();
                    }
                }
                @Override public void onDisconnected(CameraDevice d) { d.close(); close(); }
                @Override public void onError(CameraDevice d, int error) { Log.w("SmartDM", "CAMERA error " + error); d.close(); close(); }
            }, bg);
        } catch (SecurityException e) {
            Log.w("SmartDM", "CAMERA " + e);
        } catch (Exception e) {
            Log.w("SmartDM", "CAMERA " + e);
            close();
        }
    }

    /** শুধু ক্যামেরার থ্রেডে */
    private void close() {
        bg.removeCallbacks(idle);
        boolean was = device != null;
        if (session != null) try { session.close(); } catch (Exception ignored) { }
        if (device != null) device.close();
        if (reader != null) reader.close();
        session = null;
        device = null;
        reader = null;
        last = null;
        if (was && running == this) getSystemService(NotificationManager.class).notify(ID, note(false));
    }

    @Override public void onDestroy() {
        running = null;
        if (bg != null) {
            bg.post(this::close);
            thread.quitSafely();
        }
        Access.version++;
        Log.i("SmartDM", "CAMERA off");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
