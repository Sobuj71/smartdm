package com.mohammadia.smartdm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** নিজের আঁকা ছোট ভিউ: স্পিড গ্রাফ, কানেকশন বার, ব্লক প্রোগ্রেস বার */
public final class Views {

    /** গত কয়েক সেকেন্ডের স্পিডের রেখা */
    public static class Graph extends View {
        float[] data = new float[0];
        final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path p = new Path(), f = new Path();

        public Graph(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Ui.dp(2.2f));
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setStrokeCap(Paint.Cap.ROUND);
        }

        public void set(float[] src, int n) {
            n = Math.min(n, src.length);
            data = new float[n];
            System.arraycopy(src, src.length - n, data, 0, n);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (data.length < 2) {
                line.setColor(Pal.track);
                c.drawLine(0, h - Ui.dp(2), w, h - Ui.dp(2), line);
                return;
            }
            float max = 1;
            for (float v : data) max = Math.max(max, v);
            p.reset(); f.reset();
            float pad = Ui.dp(3);
            for (int i = 0; i < data.length; i++) {
                float x = w * i / (data.length - 1);
                float y = pad + (h - 2 * pad) * (1 - data[i] / (max * 1.1f));
                if (i == 0) { p.moveTo(x, y); f.moveTo(x, h); f.lineTo(x, y); } else { p.lineTo(x, y); f.lineTo(x, y); }
            }
            f.lineTo(w, h); f.close();
            fill.setShader(new LinearGradient(0, 0, 0, h, (Pal.accent & 0x00FFFFFF) | 0x55000000, Pal.accent & 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawPath(f, fill);
            line.setColor(Pal.accent);
            c.drawPath(p, line);
        }
    }

    /** কোন কানেকশন ফাইলের কোথা থেকে শুরু করে কতদূর নামাল */
    public static class SegBar extends View {
        long total;
        final List<long[]> segs = new ArrayList<>();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        public SegBar(Context c) { super(c); }

        public void set(Item it) {
            segs.clear();
            synchronized (it) {
                for (Seg s : it.segs) segs.add(new long[]{s.start, Math.min(s.end, Long.MAX_VALUE - 1), s.pos});
            }
            total = it.total;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float rad = Ui.dp(6);
            r.set(0, 0, w, h);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Pal.track);
            c.drawRoundRect(r, rad, rad, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(1));
            paint.setColor(Pal.stroke);
            c.drawRoundRect(r, rad, rad, paint);
            if (total <= 0) return;
            float in = Ui.dp(3);
            float iw = w - 2 * in;
            c.save();
            c.clipRect(in, in, w - in, h - in);
            for (long[] s : segs) {
                float x0 = in + iw * s[0] / (float) total;
                float x1 = in + iw * Math.min(s[2], total) / (float) total;
                if (x1 > x0) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setShader(new LinearGradient(x0, 0, x1, 0, Pal.accent2, Pal.accent, Shader.TileMode.CLAMP));
                    c.drawRect(x0, in, x1, h - in, paint);
                    paint.setShader(null);
                }
                paint.setColor(Pal.red);
                paint.setStyle(Paint.Style.FILL);
                c.drawRect(x0, in, x0 + Ui.dp(1.6f), h - in, paint);
            }
            c.restore();
        }
    }

    /** মূল প্রোগ্রেস বার: ছোট ছোট ব্লক, ছবির মতো */
    public static class Blocks extends View {
        float frac;
        boolean indeterminate;
        long t0 = System.currentTimeMillis();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        public Blocks(Context c) { super(c); }

        public void set(float f, boolean ind) { frac = f; indeterminate = ind; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float rad = h / 2f;
            r.set(0, 0, w, h);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Pal.track);
            c.drawRoundRect(r, rad, rad, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(1.2f));
            paint.setColor(Pal.stroke);
            c.drawRoundRect(r, rad, rad, paint);
            paint.setStyle(Paint.Style.FILL);
            float in = Ui.dp(4);
            float bw = Ui.dp(5), gap = Ui.dp(3);
            float avail = w - 2 * in;
            float start = 0, end;
            if (indeterminate) {
                float t = ((System.currentTimeMillis() - t0) % 1600) / 1600f;
                start = avail * t * 1.3f - avail * 0.3f;
                end = start + avail * 0.3f;
                postInvalidateDelayed(40);
            } else end = avail * Math.max(0, Math.min(1, frac));
            paint.setShader(new LinearGradient(in, 0, in + avail, 0, Pal.accent2, Pal.accent, Shader.TileMode.CLAMP));
            for (float x = 0; x + bw <= avail; x += bw + gap) {
                if (x + bw < start || x > end) continue;
                r.set(in + x, in, in + x + bw, h - in);
                c.drawRoundRect(r, Ui.dp(1.5f), Ui.dp(1.5f), paint);
            }
            paint.setShader(null);
        }
    }

    /** সরু সাধারণ বার */
    public static class Mini extends View {
        float frac;
        int color;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        public Mini(Context c) { super(c); }

        public void set(float f, int col) { frac = f; color = col; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            paint.setShader(null);
            paint.setColor(Pal.track);
            c.drawRoundRect(r, h / 2, h / 2, paint);
            float x = w * Math.max(0, Math.min(1, frac));
            if (x > 0) {
                r.set(0, 0, Math.max(h, x), h);
                if (color == 0) paint.setShader(new LinearGradient(0, 0, Math.max(h, x), 0, Pal.accent2, Pal.accent, Shader.TileMode.CLAMP));
                else paint.setColor(color);
                c.drawRoundRect(r, h / 2, h / 2, paint);
            }
        }
    }

    /** সবুজ/নীল গোল বিন্দু */
    public static class Dot extends View {
        int color;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Dot(Context c, int color) { super(c); this.color = color; }
        public void color(int c) { if (c != color) { color = c; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float r = Math.min(getWidth(), getHeight()) / 2f;
            paint.setColor((color & 0x00FFFFFF) | 0x44000000);
            c.drawCircle(getWidth() / 2f, getHeight() / 2f, r, paint);
            paint.setColor(color);
            c.drawCircle(getWidth() / 2f, getHeight() / 2f, r * 0.62f, paint);
        }
    }
}
