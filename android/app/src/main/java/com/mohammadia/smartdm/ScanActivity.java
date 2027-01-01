package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * নিজের QR স্ক্যানার। আগে Google Play services-এর স্ক্যানার ছিল, সেটা আলাদা মডিউল না নামলে খুলত না;
 * এটা অ্যাপের ভেতরের zxing দিয়ে সরাসরি ক্যামেরা থেকে পড়ে, তাই ক্যামেরার অনুমতি লাগে।
 * ফল: RESULT_OK হলে "qr"; ক্যামেরা না খুললে RESULT_FAILED, অনুমতি না দিলে RESULT_DENIED।
 */
@SuppressWarnings("deprecation")   // পুরনো Camera API: minSdk 24-এর সব ফোনে বাড়তি লাইব্রেরি ছাড়া চলে
public class ScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    static final int RESULT_FAILED = RESULT_FIRST_USER, RESULT_DENIED = RESULT_FIRST_USER + 1;

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private SurfaceView surface;
    private boolean surfaceReady, finished, decoding;
    private Camera camera;
    private int width, height, frames;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        root.addView(surface, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH, Gravity.CENTER));
        TextView hint = Ui.text(this, T.s("sh_scan_hint"), 16, 0xFFFFFFFF, true);
        hint.setGravity(Gravity.CENTER);
        hint.setBackgroundColor(0x99000000);
        hint.setPadding(Ui.dp(20), Ui.dp(18), Ui.dp(20), Ui.dp(28));
        root.addView(hint, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));
        setContentView(root);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) open();
        else done(RESULT_DENIED, null);
    }

    @Override protected void onResume() { super.onResume(); open(); }
    @Override protected void onPause() { close(); super.onPause(); }

    @Override public void surfaceCreated(SurfaceHolder s) { surfaceReady = true; open(); }
    @Override public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) { }
    @Override public void surfaceDestroyed(SurfaceHolder s) { surfaceReady = false; close(); }

    private void open() {
        if (camera != null || finished || !surfaceReady || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            int id = 0;
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) { id = i; break; }
            }
            Camera.getCameraInfo(id, info);
            camera = Camera.open(id);
            int screen = getWindowManager().getDefaultDisplay().getRotation() * 90;
            camera.setDisplayOrientation(info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                    ? (360 - (info.orientation + screen) % 360) % 360 : (info.orientation - screen + 360) % 360);
            Camera.Parameters p = camera.getParameters();
            Camera.Size best = best(p.getSupportedPreviewSizes());
            width = best.width;
            height = best.height;
            p.setPreviewSize(width, height);
            List<String> focus = p.getSupportedFocusModes();
            if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(p);
            // ছবি যেন চ্যাপ্টা না হয় (খাড়া পর্দায় ক্যামেরার লম্বা দিকটা উপর-নিচে)
            int w = getResources().getDisplayMetrics().widthPixels;
            surface.setLayoutParams(new FrameLayout.LayoutParams(w, w * width / height, Gravity.CENTER));
            camera.setPreviewDisplay(surface.getHolder());
            camera.addCallbackBuffer(new byte[width * height * 3 / 2]);
            camera.setPreviewCallbackWithBuffer(this);
            camera.startPreview();
            Log.i("SmartDM", "SCAN camera open " + width + "x" + height);
        } catch (Exception e) {
            Log.w("SmartDM", "SCAN camera failed " + e);
            close();
            done(RESULT_FAILED, null);
        }
    }

    /** QR পড়ার জন্য মোটামুটি 1280x720-ই যথেষ্ট */
    private static Camera.Size best(List<Camera.Size> all) {
        Camera.Size best = all.get(0);
        for (Camera.Size s : all) if (Math.abs(s.width * s.height - 1280 * 720) < Math.abs(best.width * best.height - 1280 * 720)) best = s;
        return best;
    }

    private void close() {
        if (camera == null) return;
        try {
            camera.setPreviewCallbackWithBuffer(null);
            camera.stopPreview();
        } catch (Exception ignored) { }
        camera.release();
        camera = null;
    }

    @Override public void onPreviewFrame(byte[] data, Camera c) {
        if (finished || decoding) return;
        decoding = true;
        if (++frames == 5) Log.i("SmartDM", "SCAN frames arriving");
        int w = width, ht = height;
        new Thread(() -> {
            String text = decode(data, w, ht);
            h.post(() -> {
                decoding = false;
                if (text != null) done(RESULT_OK, text);
                else if (camera != null && !finished) camera.addCallbackBuffer(data);
            });
        }, "qr-decode").start();
    }

    /** ক্যামেরার ছবি (উজ্জ্বলতার অংশ) থেকে QR-এর লেখা; না পেলে null। QR যেদিকেই ঘোরানো থাক পড়া যায়। */
    static String decode(byte[] yuv, int w, int h) {
        try {
            Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
            hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
            LuminanceSource src = new PlanarYUVLuminanceSource(yuv, w, h, 0, 0, w, h, false);
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(src)), hints).getText();
        } catch (Exception e) {
            return null;
        }
    }

    private void done(int result, String text) {
        if (finished) return;
        finished = true;
        setResult(result, text == null ? null : new Intent().putExtra("qr", text));
        finish();
    }
}
