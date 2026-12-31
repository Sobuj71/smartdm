package com.mohammadia.smartdm;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;

/** পুরো পর্দার পেছনের ধীরে নড়া রঙিন আলো (কমলা, বেগুনি, নীল) */
final class Ambient extends Drawable implements Runnable {
    final boolean dark;
    private final Paint[] glow = new Paint[3];
    private final float[] radius = new float[3];
    // প্রতিটি আলোর ঘর (প্রস্থ ও উচ্চতার ভাগে), দোলার মাপ আর এক চক্করের সময় (সেকেন্ড)
    private static final float[][] AT = {{0.05f, 0.04f, 0.14f, 0.05f, 17}, {0.98f, 0.16f, 0.10f, 0.09f, 23}, {0.08f, 0.93f, 0.16f, 0.06f, 29}};
    private boolean waiting;

    Ambient(boolean dark) {
        this.dark = dark;
        for (int i = 0; i < 3; i++) glow[i] = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    }

    @Override protected void onBoundsChange(Rect b) {
        int[] col = dark ? new int[]{0xA6C25A2C, 0xA65B3BC4, 0x991A6BC0} : new int[]{0x66FF9457, 0x558B6CF6, 0x4D3BA0F0};
        for (int i = 0; i < 3; i++) {
            radius[i] = Math.max(1, b.width() * 0.9f);
            glow[i].setShader(new RadialGradient(0, 0, radius[i], new int[]{col[i], col[i] & 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        }
    }

    private static boolean moving() { return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled(); }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        c.drawColor(dark ? 0xFF0F0F17 : 0xFFF5F3F9);
        double t = moving() ? SystemClock.uptimeMillis() / 1000.0 : 0;
        for (int i = 0; i < 3; i++) {
            float[] a = AT[i];
            double p = t * 2 * Math.PI / a[4] + i * 2;
            float x = b.width() * (a[0] + a[2] * (float) Math.sin(p)), y = b.height() * (a[1] + a[3] * (float) Math.cos(p));
            c.save();
            c.translate(x, y);
            c.drawCircle(0, 0, radius[i], glow[i]);
            c.restore();
        }
        if (!waiting && isVisible() && moving()) {
            waiting = true;
            scheduleSelf(this, SystemClock.uptimeMillis() + 60);
        }
    }

    @Override public void run() { waiting = false; invalidateSelf(); }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (!visible) { unscheduleSelf(this); waiting = false; }
        else if (changed) invalidateSelf();
        return changed;
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
