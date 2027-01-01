package com.mohammadia.smartdm;

import android.content.Context;
import android.content.SharedPreferences;

/** নতুন সুবিধার সেটিংস (আলাদা ফাইলে, যাতে পুরনো সেটিংসে হাত না পড়ে) */
final class PrefsX {
    private static SharedPreferences sp;
    static SharedPreferences sp() {
        if (sp == null) sp = Hub.app.getSharedPreferences("smartdm_x", Context.MODE_PRIVATE);
        return sp;
    }

    // দৈনিক মোবাইল ডেটা সীমা (MB, 0 = নেই)
    static long capMb() { return sp().getLong("cap_mb", 0); }
    static void capMb(long v) { sp().edit().putLong("cap_mb", Math.max(0, v)).apply(); }

    // শুধু রাতে (মিনিট হিসেবে, দিনের শুরু থেকে)
    static boolean night() { return sp().getBoolean("night", false); }
    static void night(boolean v) { sp().edit().putBoolean("night", v).apply(); }
    static int nightFrom() { return sp().getInt("night_from", 0); }        // রাত ১২টা
    static void nightFrom(int v) { sp().edit().putInt("night_from", v).apply(); }
    static int nightTo() { return sp().getInt("night_to", 8 * 60); }      // সকাল ৮টা
    static void nightTo(int v) { sp().edit().putInt("night_to", v).apply(); }

    static boolean chargeOnly() { return sp().getBoolean("charge_only", false); }
    static void chargeOnly(boolean v) { sp().edit().putBoolean("charge_only", v).apply(); }
    static boolean lowBattery() { return sp().getBoolean("low_batt", false); }
    static void lowBattery(boolean v) { sp().edit().putBoolean("low_batt", v).apply(); }

    // ফাইলের ধরনের ছাঁকনি (ডাউনলোড ট্যাব)
    static int typeFilter() { return sp().getInt("type_filter", 0); }
    static void typeFilter(int v) { sp().edit().putInt("type_filter", v).apply(); }

    static String sort() { return sp().getString("sort", "date-desc"); }
    static void sort(String v) { sp().edit().putString("sort", v).apply(); }
    static boolean autoUnzip() { return sp().getBoolean("auto_unzip", true); }
    static void autoUnzip(boolean v) { sp().edit().putBoolean("auto_unzip", v).apply(); }

    // যুক্ত পিসি
    static final String[] PROFILES = {"", "chrome", "firefox", "safari"};
    static String profile() { return sp().getString("ua_profile", ""); }
    static void profile(String v) { sp().edit().putString("ua_profile", v).apply(); }
    /** বাছাই করা ব্রাউজার পরিচয়; খালি মানে নিজে থেকে */
    static String profileUa() {
        String p = sp() == null ? "" : profile();
        if (p.equals("chrome")) return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
        if (p.equals("firefox")) return "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0";
        if (p.equals("safari")) return "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15";
        return "";
    }

    static String githubMirror() { return sp().getString("mirror_github", ""); }
    static String hfMirror() { return sp().getString("mirror_hf", ""); }
    static void mirrors(String git, String hf) { sp().edit().putString("mirror_github", git).putString("mirror_hf", hf).apply(); }

    static String pcAddr() { return sp().getString("pc_addr", ""); }
    static String pcCode() { return sp().getString("pc_code", ""); }
    static String pcName() { return sp().getString("pc_name", ""); }
    static void pc(String addr, String code, String name) { sp().edit().putString("pc_addr", addr).putString("pc_code", code).putString("pc_name", name).apply(); }

    // ব্রাউজারে বিজ্ঞাপন বন্ধ, আর ব্রাউজারের লগইন দিয়ে প্রাইভেট ভিডিও (দুটোই শুরুতে চালু)
    static boolean adblock() { return sp().getBoolean("adblock", true); }
    static void adblock(boolean v) { sp().edit().putBoolean("adblock", v).apply(); }
    static boolean useLogin() { return sp().getBoolean("use_login", true); }
    static void useLogin(boolean v) { sp().edit().putBoolean("use_login", v).apply(); }

    // ব্রাউজারের ভাসমান ডাউনলোড বোতাম কোথায় রাখা (পাতার অনুপাতে; -1 = শুরুর জায়গা)
    static float fabX() { return sp().getFloat("fab_x", -1f); }
    static float fabY() { return sp().getFloat("fab_y", -1f); }
    static void fabPos(float x, float y) { sp().edit().putFloat("fab_x", x).putFloat("fab_y", y).apply(); }

    // ব্রাউজারের বার: উপরে না নিচে, আর পুরো না ছোট
    static boolean barBottom() { return sp().getBoolean("bar_bottom", false); }
    static void barBottom(boolean v) { sp().edit().putBoolean("bar_bottom", v).apply(); }
    static boolean barCompact() { return sp().getBoolean("bar_compact", false); }
    static void barCompact(boolean v) { sp().edit().putBoolean("bar_compact", v).apply(); }
    static boolean desktop() { return sp().getBoolean("desktop", false); }
    static void desktop(boolean v) { sp().edit().putBoolean("desktop", v).apply(); }

    // হিস্টরি রাখা, আর YouTube-এ বিজ্ঞাপন টপকানো ও পেছনে চলা
    static boolean keepHistory() { return sp().getBoolean("keep_history", true); }
    static void keepHistory(boolean v) { sp().edit().putBoolean("keep_history", v).apply(); }
    static boolean ytPremium() { return sp().getBoolean("yt_premium", true); }
    static void ytPremium(boolean v) { sp().edit().putBoolean("yt_premium", v).apply(); }

    // গানের প্লেয়ার
    static float speed() { return sp().getFloat("speed", 1f); }
    static void speed(float v) { sp().edit().putFloat("speed", v).apply(); }
    static int repeat() { return sp().getInt("repeat", 0); }   // 0 = বন্ধ, 1 = পুরো তালিকা, 2 = একটা গান
    static void repeat(int v) { sp().edit().putInt("repeat", v).apply(); }
    static boolean dataSaver() { return sp().getBoolean("data_saver", false); }   // কম মানের অডিও, কম ডেটা
    static void dataSaver(boolean v) { sp().edit().putBoolean("data_saver", v).apply(); }

    // স্ক্রল করলে বার লুকানো, সাইট অ্যাপের মতো দেখানো, ভাসমান ছোট ভিডিও
    static boolean autoHide() { return sp().getBoolean("auto_hide", true); }
    static void autoHide(boolean v) { sp().edit().putBoolean("auto_hide", v).apply(); }
    static boolean appMode() { return sp().getBoolean("app_mode", true); }
    static void appMode(boolean v) { sp().edit().putBoolean("app_mode", v).apply(); }
    static boolean pip() { return sp().getBoolean("pip", true); }
    static void pip(boolean v) { sp().edit().putBoolean("pip", v).apply(); }

    static String hm(int min) { return String.format(java.util.Locale.US, "%02d:%02d", (min / 60) % 24, min % 60); }
}
