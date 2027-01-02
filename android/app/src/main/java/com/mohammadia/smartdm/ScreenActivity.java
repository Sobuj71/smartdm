package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** অন্য ফোন বা কম্পিউটারের পর্দা দেখা আর চালানো: চাপ, টানা, লেখা */
public class ScreenActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService send = java.util.concurrent.Executors.newSingleThreadExecutor();
    private AccessCore.Client client;
    private ImageView view;
    private TextView note;
    private volatile boolean visible;
    private Thread loop;
    private float downX, downY;
    private long downAt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        client = Access.byKey(getIntent().getIntExtra("link", 0));
        if (client == null) { finish(); return; }
        LinearLayout root = Ui.col(this);
        note = Ui.one(this, T.s("acc_loading"), 12.5f, Pal.sub, false);
        note.setGravity(Gravity.CENTER);
        root.addView(note);
        view = new ImageView(this);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setOnTouchListener((v, e) -> { touch(e); return true; });
        root.addView(view, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(8));
        boolean phone = client.kind.equals("phone");
        if (phone) for (String k : new String[]{"back", "home", "recents"})
            bar.addView(Ui.chip(this, T.s("scr_" + k), false, v -> input("t", k)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        bar.addView(Ui.chip(this, T.s("scr_type"), false, v -> type()));
        if (!phone) bar.addView(Ui.chip(this, "Enter", false, v -> input("t", "key", "k", "Enter")), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 8, 0, 0, 0));
        root.addView(bar);
        setContentView(root);
    }

    private void type() {
        EditText e = SettingsX.field(this, T.s("scr_type"), android.text.InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle(T.s("scr_type")).setView(e)
                .setPositiveButton(T.s("ok"), (d, w) -> input("t", "text", "s", e.getText().toString()))
                .setNegativeButton(T.s("cancel"), null).show();
    }

    private void input(Object... cmd) {
        send.execute(() -> {
            try { client.input(cmd); }
            catch (Exception e) { h.post(() -> note.setText(off(e))); }
        });
    }

    private static String off(Exception e) { return "off".equals(e.getMessage()) ? T.s("scr_off") : Access.error(e); }

    /** ছবির ভেতরের জায়গা (০–১০০০০); ছবি না থাকলে বা বাইরে হলে কিনারায় */
    private int[] at(float x, float y) {
        if (view.getDrawable() == null) return null;
        float iw = view.getDrawable().getIntrinsicWidth(), ih = view.getDrawable().getIntrinsicHeight();
        float k = Math.min(view.getWidth() / iw, view.getHeight() / ih), left = (view.getWidth() - iw * k) / 2, top = (view.getHeight() - ih * k) / 2;
        return new int[]{Math.max(0, Math.min(10000, Math.round((x - left) / (iw * k) * 10000))), Math.max(0, Math.min(10000, Math.round((y - top) / (ih * k) * 10000)))};
    }

    private void touch(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); downAt = e.getEventTime(); }
        if (e.getAction() != MotionEvent.ACTION_UP) return;
        int[] a = at(downX, downY), z = at(e.getX(), e.getY());
        if (a == null) return;
        if (Math.hypot(e.getX() - downX, e.getY() - downY) < Ui.dp(14)) input("t", e.getEventTime() - downAt > 500 ? "long" : "tap", "x", a[0], "y", a[1]);
        else input("t", "swipe", "x", a[0], "y", a[1], "x2", z[0], "y2", z[1]);
    }

    @Override protected void onResume() {
        super.onResume();
        if (client == null) return;
        visible = true;
        loop = new Thread(() -> {
            byte[] shown = null;
            while (visible) {
                long wait = 80;
                try {
                    AccessCore.Frame f = client.screen();
                    if (!java.util.Arrays.equals(f.data, shown)) {
                        shown = f.data;
                        Bitmap b = BitmapFactory.decodeByteArray(f.data, 0, f.data.length);
                        if (b != null) h.post(() -> { view.setImageBitmap(b); note.setText(T.s("scr_hint")); });
                    }
                } catch (Exception e) {
                    wait = 2000;
                    h.post(() -> note.setText(off(e)));
                    if (client.dead) break;
                }
                try { Thread.sleep(wait); } catch (InterruptedException e) { return; }
            }
        }, "screen-view");
        loop.start();
    }

    @Override protected void onPause() {
        visible = false;
        if (loop != null) loop.interrupt();
        super.onPause();
    }

    @Override protected void onDestroy() { send.shutdown(); super.onDestroy(); }
}
