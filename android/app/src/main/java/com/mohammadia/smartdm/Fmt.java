package com.mohammadia.smartdm;

import java.util.Locale;

/** সাইজ, স্পিড আর সময় লেখার নিয়ম */
public final class Fmt {
    public static String size(long b) {
        if (b < 0) return "?";
        if (b < 1024) return b + " B";
        double k = b / 1024.0;
        if (k < 1024) return String.format(Locale.US, "%.0f KB", k);
        double m = k / 1024.0;
        if (m < 1024) return String.format(Locale.US, m < 100 ? "%.1f MB" : "%.0f MB", m);
        return String.format(Locale.US, "%.2f GB", m / 1024.0);
    }

    /** বড় সংখ্যা আর একক আলাদা করে দেয়: {"1,916", "KB/s"} */
    public static String[] speedParts(long bps) {
        if (bps < 1024) return new String[]{String.valueOf(Math.max(0, bps)), "B/s"};
        double k = bps / 1024.0;
        if (k < 1024) return new String[]{String.format(Locale.US, "%,.0f", k), "KB/s"};
        double m = k / 1024.0;
        return new String[]{String.format(Locale.US, m < 100 ? "%.2f" : "%,.0f", m), "MB/s"};
    }

    public static String speed(long bps) { String[] p = speedParts(bps); return p[0] + " " + p[1]; }

    public static String kb(long b) { return String.format(Locale.US, "%,d KB", Math.max(0, b) / 1024); }

    public static String time(long sec) {
        if (sec < 0) return "--";
        if (sec < 60) return sec + " " + T.s("sec");
        if (sec < 3600) return (sec / 60) + " " + T.s("min") + " " + (sec % 60) + " " + T.s("sec");
        return (sec / 3600) + " " + T.s("hour") + " " + ((sec % 3600) / 60) + " " + T.s("min");
    }

    public static String pct(float f) { return String.format(Locale.US, "%.2f%%", f * 100f); }
    public static String pct0(float f) { return String.format(Locale.US, "%.0f%%", f * 100f); }

    public static String dur(int sec) {
        if (sec <= 0) return "";
        if (sec >= 3600) return String.format(Locale.US, "%d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60);
        return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
    }
}
