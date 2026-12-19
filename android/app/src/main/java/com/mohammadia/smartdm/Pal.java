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
    public static int bg, bg2, card, card2, stroke, text, sub, muted, accent, accent2, onAccent, green, red, amber, gold, track, glow;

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
            bg = 0xFF0A1020; bg2 = 0xFF0D1528; card = 0xFF131C30; card2 = 0xFF1A2440; stroke = 0xFF26324C;
            text = 0xFFF1F5F9; sub = 0xFF9AA8BD; muted = 0xFF64748B; accent = 0xFF22D3EE; accent2 = 0xFF3B82F6;
            onAccent = 0xFF062530; green = 0xFF22C55E; red = 0xFFF05252; amber = 0xFFF59E0B; gold = 0xFFF5B841;
            track = 0xFF22304A; glow = 0x3322D3EE;
        } else {
            bg = 0xFFF3F6FB; bg2 = 0xFFFFFFFF; card = 0xFFFFFFFF; card2 = 0xFFEEF2F8; stroke = 0xFFD9E1EC;
            text = 0xFF0F172A; sub = 0xFF526077; muted = 0xFF8A97AB; accent = 0xFF0891B2; accent2 = 0xFF2563EB;
            onAccent = 0xFFFFFFFF; green = 0xFF16A34A; red = 0xFFDC2626; amber = 0xFFD97706; gold = 0xFFC88A12;
            track = 0xFFE2E8F0; glow = 0x220891B2;
        }
    }

    @SuppressWarnings("deprecation")
    public static void window(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(dark ? bg2 : card);
        w.getDecorView().setBackgroundColor(bg);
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
