package com.mohammadia.smartdm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** কাচের চেহারার অংশ: গোল বোতাম, দণ্ডচিত্র, খোঁজার ঢেউ আর পাতায় ঢোকার নড়াচড়া */
final class Glass {
    /** একটার পর একটা নিচ থেকে ভেসে ওঠা */
    static void enter(View page) {
        if (page instanceof android.widget.ScrollView && ((ViewGroup) page).getChildCount() > 0) page = ((ViewGroup) page).getChildAt(0);
        if (!(page instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) page;
        int k = 0;
        for (int i = 0; i < g.getChildCount() && k < 8; i++) {
            View v = g.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.animate().cancel();
            v.setAlpha(0);
            v.setTranslationY(Ui.dp(24));
            v.animate().alpha(1).translationY(0).setStartDelay(k * 45L).setDuration(320).setInterpolator(new DecelerateInterpolator(1.6f)).start();
            k++;
        }
    }

    /** গোল কাচের বোতাম, নিচে নাম */
    static final class Round {
        final LinearLayout view;
        final TextView label;
        private final ImageView icon;
        private int type;

        Round(Context c, int iconType, String text, float sizeDp, View.OnClickListener l) {
            view = Ui.col(c);
            view.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout f = new FrameLayout(c);
            f.setBackground(Ui.round(Pal.card2, sizeDp / 2, Pal.stroke, 1));
            icon = new ImageView(c);
            f.addView(icon, new FrameLayout.LayoutParams(Ui.dp(sizeDp * 0.4f), Ui.dp(sizeDp * 0.4f), Gravity.CENTER));
            Ui.press(f, sizeDp / 2);
            f.setOnClickListener(l);
            f.setContentDescription(text);
            view.addView(f, Ui.lp(Ui.dp(sizeDp), Ui.dp(sizeDp)));
            label = Ui.one(c, text, 12.5f, Pal.text, false);
            view.addView(label, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 6, 0, 0));
            set(iconType, text);
        }

        void set(int iconType, String text) {
            if (iconType == type && label.getText().toString().equals(text)) return;
            type = iconType;
            icon.setImageDrawable(new Icon(iconType, Pal.text));
            label.setText(text);
            ((View) icon.getParent()).setContentDescription(text);
        }
    }

    /** কয়েক দিনের দণ্ড; সবচেয়ে বড়টা কমলা */
    static final class Bars extends View {
        private float[] data = new float[0];
        private float grow = 1;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Bars(Context c) { super(c); }

        void set(float[] d) {
            if (java.util.Arrays.equals(d, data)) return;
            data = d.clone();
            grow = 0;
            invalidate();
        }

        void replay() { grow = 0; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            int n = data.length;
            if (n == 0) return;
            if (grow < 1) { grow = android.animation.ValueAnimator.areAnimatorsEnabled() ? Math.min(1, grow + 0.05f) : 1; postInvalidateOnAnimation(); }
            float w = getWidth(), h = getHeight(), gap = Ui.dp(8), bw = (w - gap * (n - 1)) / n, max = 0;
            int top = 0;
            for (int i = 0; i < n; i++) if (data[i] > max) { max = data[i]; top = i; }
            float ease = 1 - (1 - grow) * (1 - grow);
            for (int i = 0; i < n; i++) {
                float bh = Math.max(Ui.dp(4), max > 0 ? h * data[i] / max * ease : 0);
                r.set(i * (bw + gap), h - bh, i * (bw + gap) + bw, h);
                paint.setColor(i == top && max > 0 ? Pal.accent : Pal.track);
                c.drawRoundRect(r, Ui.dp(5), Ui.dp(5), paint);
            }
        }
    }

    /** ছড়িয়ে পড়া ঢেউ: আশেপাশের যন্ত্র খোঁজা / ফাইলের অপেক্ষা */
    static final class Radar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable icon;

        Radar(Context c, int iconType) {
            super(c);
            icon = new Icon(iconType, Pal.onAccent);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, max = Math.min(cx, cy), core = Ui.dp(26);
            boolean move = android.animation.ValueAnimator.areAnimatorsEnabled();
            float t = move ? (android.os.SystemClock.uptimeMillis() % 2400) / 2400f : 0.35f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(1.5f));
            for (int i = 0; i < 3; i++) {
                float f = (t + i / 3f) % 1f;
                paint.setColor((Pal.accent & 0x00FFFFFF) | ((int) (170 * (1 - f)) << 24));
                c.drawCircle(cx, cy, core + (max - core) * f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Pal.accent);
            c.drawCircle(cx, cy, core, paint);
            icon.setBounds((int) cx - Ui.dp(13), (int) cy - Ui.dp(13), (int) cx + Ui.dp(13), (int) cy + Ui.dp(13));
            icon.draw(c);
            if (move && getWindowVisibility() == VISIBLE && isShown()) postInvalidateDelayed(32);
        }
    }
}
