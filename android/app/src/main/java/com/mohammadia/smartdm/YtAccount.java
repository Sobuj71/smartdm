package com.mohammadia.smartdm;

import android.content.Context;
import android.content.Intent;
import android.webkit.CookieManager;

/** আপনার নিজের YouTube (Google) অ্যাকাউন্ট: ভেতরের ব্রাউজারে YouTube-এর নিজের পাতায় সাইন ইন।
 *  অ্যাকাউন্টে YouTube Premium থাকলে বিজ্ঞাপন সরানো YouTube নিজেই করে; SmartDM বিজ্ঞাপনে হাত দেয় না। */
final class YtAccount {
    static final String SIGN_IN = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F";
    static final String MEMBERSHIP = "https://m.youtube.com/paid_memberships";
    static final String MUSIC_HOME = "https://music.youtube.com/";

    /** youtube.com-এ সাইন ইন করা আছে কি না (YouTube-এর নিজের সাইন-ইন কুকি দেখে; কুকির মান কোথাও পাঠানো হয় না) */
    static boolean signedIn() {
        try {
            String c = CookieManager.getInstance().getCookie("https://www.youtube.com/");
            if (c == null) return false;
            return c.contains("SAPISID=") || c.contains("__Secure-3PAPISID=") || c.contains("LOGIN_INFO=");
        } catch (Exception e) { return false; }
    }

    /** গানটা YouTube Music-এর নিজের পাতায় (আপনার অ্যাকাউন্টে) */
    static String musicUrl(Music.Track t) {
        String id = t == null ? null : Music.ytId(t.url);
        return id == null ? MUSIC_HOME : "https://music.youtube.com/watch?v=" + id;
    }

    /** SmartDM-এর প্লেয়ার থামিয়ে ভেতরের ব্রাউজারে খোলা */
    static void openInBrowser(Context c, String url) {
        try { PlayerService.stop(c); } catch (Exception ignored) { }
        Intent i = new Intent(c, MainActivity.class).putExtra("open_url", url)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }
}
