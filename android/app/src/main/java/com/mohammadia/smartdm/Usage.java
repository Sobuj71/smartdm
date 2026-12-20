package com.mohammadia.smartdm;

import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** আজ আর এই মাসে কত ডেটা গেল (মোবাইল ডেটা আর Wi-Fi আলাদা) */
final class Usage {
    static long dayMobile, dayWifi, monMobile, monWifi;
    static String day = "", month = "";
    static boolean loaded;
    static long lastFlush;

    static synchronized void load() {
        if (loaded) return;
        SharedPreferences s = PrefsX.sp();
        day = s.getString("u_day", ""); month = s.getString("u_month", "");
        dayMobile = s.getLong("u_dm", 0); dayWifi = s.getLong("u_dw", 0);
        monMobile = s.getLong("u_mm", 0); monWifi = s.getLong("u_mw", 0);
        loaded = true;
        roll();
    }

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }

    private static void roll() {
        String d = today(), m = d.substring(0, 7);
        if (!d.equals(day)) { day = d; dayMobile = 0; dayWifi = 0; }
        if (!m.equals(month)) { month = m; monMobile = 0; monWifi = 0; }
    }

    static synchronized void add(long bytes, boolean wifi) {
        if (bytes <= 0) return;
        load();
        roll();
        if (wifi) { dayWifi += bytes; monWifi += bytes; } else { dayMobile += bytes; monMobile += bytes; }
        long now = System.currentTimeMillis();
        if (now - lastFlush > 10_000) flush();
    }

    static synchronized void flush() {
        if (!loaded) return;
        lastFlush = System.currentTimeMillis();
        PrefsX.sp().edit().putString("u_day", day).putString("u_month", month)
                .putLong("u_dm", dayMobile).putLong("u_dw", dayWifi).putLong("u_mm", monMobile).putLong("u_mw", monWifi).apply();
    }

    static synchronized long todayMobile() { load(); roll(); return dayMobile; }

    static boolean capReached() {
        long cap = PrefsX.capMb();
        return cap > 0 && todayMobile() >= cap * 1024 * 1024;
    }

    static synchronized String line() {
        load(); roll();
        return T.f("usage_line", Fmt.size(dayMobile), Fmt.size(dayWifi), Fmt.size(monMobile), Fmt.size(monWifi));
    }

    static String shortLine() {
        long cap = PrefsX.capMb();
        return cap > 0 ? T.f("usage_short_cap", Fmt.size(todayMobile()), Fmt.size(cap * 1024 * 1024)) : T.f("usage_short", Fmt.size(todayMobile()));
    }
}
