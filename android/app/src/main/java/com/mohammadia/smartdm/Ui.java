package com.mohammadia.smartdm;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** লেআউট বানানোর ছোট সাহায্য */
public final class Ui {
    static float density = 3f;

    public static int dp(float v) { return Math.round(v * density); }

    public static void init(Context c) { density = c.getResources().getDisplayMetrics().density; }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setIncludeFontPadding(true);
        return t;
    }

    public static TextView one(Context c, String s, float sp, int color, boolean bold) {
        TextView t = text(c, s, sp, color, bold);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        return t;
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable round(int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = round(color, radiusDp);
        g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    public static GradientDrawable grad(int a, int b, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{a, b});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static Drawable ripple(Drawable content, float radiusDp) {
        int rc = Pal.dark ? 0x33FFFFFF : 0x22000000;
        return new RippleDrawable(ColorStateList.valueOf(rc), content, round(0xFFFFFFFF, radiusDp));
    }

    public static void press(View v, float radiusDp) {
        Drawable bg = v.getBackground();
        if (bg == null) bg = round(0x00000000, radiusDp);
        v.setBackground(ripple(bg, radiusDp));
        v.setClickable(true);
        v.setFocusable(true);
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams lpw(float weight) { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight); }
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, float l, float t, float r, float b) {
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    public static ImageView icon(Context c, int type, int color, float sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(new Icon(type, color));
        v.setLayoutParams(lp(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** গোল আইকন বোতাম */
    public static FrameLayout iconBtn(Context c, int type, int color, float sizeDp, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(c);
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(new Icon(type, color));
        int pad = dp(sizeDp * 0.22f);
        f.addView(iv, new FrameLayout.LayoutParams(dp(sizeDp) - pad * 2, dp(sizeDp) - pad * 2, Gravity.CENTER));
        f.setLayoutParams(lp(dp(sizeDp), dp(sizeDp)));
        f.setBackground(round(0x00000000, sizeDp / 2));
        press(f, sizeDp / 2);
        f.setOnClickListener(l);
        return f;
    }

    /** বড় বোতাম: style 0 = মূল রং, 1 = লাল বর্ডার, 2 = সাধারণ বর্ডার */
    public static LinearLayout button(Context c, int iconType, String label, int style, View.OnClickListener l) {
        LinearLayout b = row(c);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), dp(10), dp(10), dp(10));
        int fg;
        if (style == 0) { b.setBackground(grad(Pal.accent, Pal.dark ? 0xFF67E8F9 : 0xFF06B6D4, 12)); fg = Pal.onAccent; }
        else if (style == 1) { b.setBackground(round(Pal.dark ? 0x22F05252 : 0x10DC2626, 12, Pal.red, 1.4f)); fg = Pal.red; }
        else { b.setBackground(round(Pal.dark ? 0x10FFFFFF : 0xFFFFFFFF, 12, Pal.stroke, 1.2f)); fg = Pal.text; }
        if (iconType > 0) {
            ImageView iv = new ImageView(c);
            int ic = style == 0 ? iconType : iconType;
            iv.setImageDrawable(new Icon(ic, style == 0 ? (Pal.dark ? 0xFF062530 : 0xFF0B3B49) : fg));
            b.addView(iv, margins(lp(dp(20), dp(20)), 0, 0, 7, 0));
        }
        TextView t = one(c, label, 14.5f, fg, true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(t);
        press(b, 12);
        b.setOnClickListener(l);
        return b;
    }

    public static TextView chip(Context c, String label, boolean on, View.OnClickListener l) {
        TextView t = one(c, label, 13.5f, on ? Pal.onAccent : Pal.text, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(on ? round(Pal.accent, 20) : round(Pal.card2, 20, Pal.stroke, 1));
        press(t, 20);
        t.setOnClickListener(l);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(Pal.card, 18, Pal.stroke, 1));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    public static Switch toggle(Context c, boolean on, android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(c);
        s.setChecked(on);
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{Pal.dark ? 0xFFFFFFFF : 0xFFFFFFFF, Pal.dark ? 0xFFCBD5E1 : 0xFFFFFFFF}));
        s.setTrackTintList(new ColorStateList(st, new int[]{Pal.accent, Pal.dark ? 0xFF334155 : 0xFFCBD5E1}));
        s.setOnCheckedChangeListener(l);
        return s;
    }

    /** ফাইলের ধরন দেখানোর ছোট বাক্স (MP4, ZIP, APK ...) */
    public static TextView badge(Context c, String ext, float sizeDp) {
        TextView t = one(c, ext.length() > 4 ? ext.substring(0, 4) : ext, sizeDp / 4.2f, Pal.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(Pal.dark ? 0xFF10243A : 0xFFE0F5FA, sizeDp / 4.5f, Pal.dark ? 0xFF1E4C66 : 0xFFB6E3EE, 1.2f));
        t.setLayoutParams(lp(dp(sizeDp), dp(sizeDp)));
        return t;
    }

    public static View gap(Context c, float dpH) {
        View v = new View(c);
        v.setLayoutParams(lp(1, dp(dpH)));
        return v;
    }

    public static View hline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Pal.stroke);
        v.setLayoutParams(lp(MATCH, Math.max(1, dp(0.8f))));
        return v;
    }

    public static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
}
