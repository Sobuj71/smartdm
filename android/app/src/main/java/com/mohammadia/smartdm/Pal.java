package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;

/** ডার্ক আর লাইট মোডের রং */
public final class Pal {
    public static boolean dark = true;
    public static int bg, bg2, card, card2, stroke, text, sub, muted, accent, accent2, onAccent, green, red, amber, gold, track, glow, solid;

    public static boolean wantDark(Context c) {
        String t = Prefs.theme();
        if ("light".equals(t)) return false;
        if ("dark".equals(t)) return true;
        int m = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return m == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void apply(Context c) {
        dark = wantDark(c);
        if (dark) {
            // কার্ডগুলো আধা-স্বচ্ছ, পেছনের রঙিন আলো (Ambient) দেখা যায়
            bg = 0xFF0F0F17; bg2 = 0xFF1A1A28; card = 0x17FFFFFF; card2 = 0x22FFFFFF; stroke = 0x2EFFFFFF;
            text = 0xFFF5F4FA; sub = 0xFFB7B5C8; muted = 0xFF85839A; accent = 0xFFFF9457; accent2 = 0xFFF06A4F;
            onAccent = 0xFF2A1206; green = 0xFF34D399; red = 0xFFFF6B6B; amber = 0xFFFBBF24; gold = 0xFFF5B841;
            track = 0x2BFFFFFF; glow = 0x33FF9457; solid = 0xFF22222F;
        } else {
            bg = 0xFFF5F3F9; bg2 = 0xFFFFFFFF; card = 0xB8FFFFFF; card2 = 0xCCFFFFFF; stroke = 0x1F2A2140;
            text = 0xFF17141F; sub = 0xFF55516A; muted = 0xFF8A869C; accent = 0xFFD9560F; accent2 = 0xFFC23A2A;
            onAccent = 0xFFFFFFFF; green = 0xFF15803D; red = 0xFFDC2626; amber = 0xFFB45309; gold = 0xFFC88A12;
            track = 0x1F2A2140; glow = 0x22D9560F; solid = 0xFFFFFFFF;
        }
    }

    /** কোনো রঙের হালকা আভা (বাছা সারি, ব্যানার) */
    static int tint(int color, int alpha) { return (color & 0x00FFFFFF) | (alpha << 24); }

    @SuppressWarnings("deprecation")
    public static void window(Activity a) {
        Window w = a.getWindow();
        // অবস্থা-বার আর নিচের বার স্বচ্ছ, যাতে আলোটা পুরো পর্দায় থাকে
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        android.graphics.drawable.Drawable now = w.getDecorView().getBackground();
        if (!(now instanceof Ambient) || ((Ambient) now).dark != dark) w.setBackgroundDrawable(new Ambient(dark));
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int bits = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(dark ? 0 : bits, bits);
            }
        } else {
            int f = w.getDecorView().getSystemUiVisibility();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
            w.getDecorView().setSystemUiVisibility(dark ? (f & ~light) : (f | light));
        }
    }
}
