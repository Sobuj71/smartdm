package com.mohammadia.smartdm;

import android.content.Context;
import android.content.SharedPreferences;

/** অ্যাপের সেটিংস */
public final class Prefs {
    private static SharedPreferences sp;
    static void init(Context c) { sp = c.getSharedPreferences("smartdm", Context.MODE_PRIVATE); }

    public static String theme() { return sp.getString("theme", "dark"); }      // dark | light | system
    public static void theme(String v) { sp.edit().putString("theme", v).apply(); }
    public static String lang() { return sp.getString("lang", "bn"); }          // bn | en
    public static void lang(String v) { sp.edit().putString("lang", v).apply(); }
    public static int conns() { return sp.getInt("conns", 8); }
    public static void conns(int v) { sp.edit().putInt("conns", v).apply(); }
    public static int parallel() { return sp.getInt("parallel", 2); }
    public static void parallel(int v) { sp.edit().putInt("parallel", v).apply(); }
    public static long limit() { return sp.getLong("limit", 0); }
    public static void limit(long v) { sp.edit().putLong("limit", v).apply(); }
    public static boolean wifiOnly() { return sp.getBoolean("wifi", false); }
    public static void wifiOnly(boolean v) { sp.edit().putBoolean("wifi", v).apply(); }
    public static boolean background() { return sp.getBoolean("bg", true); }
    public static void background(boolean v) { sp.edit().putBoolean("bg", v).apply(); }
    public static boolean openWhenDone() { return sp.getBoolean("open", false); }
    public static void openWhenDone(boolean v) { sp.edit().putBoolean("open", v).apply(); }
    public static boolean notifyWhenDone() { return sp.getBoolean("notify", true); }
    public static void notifyWhenDone(boolean v) { sp.edit().putBoolean("notify", v).apply(); }
    public static boolean vibrate() { return sp.getBoolean("vibrate", true); }
    public static void vibrate(boolean v) { sp.edit().putBoolean("vibrate", v).apply(); }
    public static String quality() { return sp.getString("quality", "ask"); }   // ask | best | 1080 | 720 | 480 | audio
    public static void quality(String v) { sp.edit().putString("quality", v).apply(); }
    public static boolean clipboard() { return sp.getBoolean("clip", true); }
    public static void clipboard(boolean v) { sp.edit().putBoolean("clip", v).apply(); }
    public static long ytUpdated() { return sp.getLong("yt_upd", 0); }
    public static void ytUpdated(long v) { sp.edit().putLong("yt_upd", v).apply(); }
    public static String lastClip() { return sp.getString("last_clip", ""); }
    public static void lastClip(String v) { sp.edit().putString("last_clip", v).apply(); }
    public static boolean stats() { return sp.getBoolean("stats", true); }
    public static void stats(boolean v) { sp.edit().putBoolean("stats", v).apply(); }
    public static String installId() {
        String id = sp.getString("install_id", "");
        if (id.isEmpty()) { id = java.util.UUID.randomUUID().toString(); sp.edit().putString("install_id", id).apply(); }
        return id;
    }
    public static String pingDay() { return sp.getString("ping_day", ""); }
    public static void pingDay(String v) { sp.edit().putString("ping_day", v).apply(); }
    /** ডাউনলোডের ডিফল্ট ফোল্ডার ("" = Download/SmartDM) */
    public static String saveDir() { return sp.getString("save_dir", ""); }
    public static void saveDir(String v) { sp.edit().putString("save_dir", v).apply(); }
    public static boolean askedNotif() { return sp.getBoolean("asked_notif", false); }
    public static void askedNotif(boolean v) { sp.edit().putBoolean("asked_notif", v).apply(); }
}
