package com.mohammadia.smartdm;

import android.webkit.CookieManager;

import com.yausername.youtubedl_android.YoutubeDLRequest;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ভিডিও নামানোর বাড়তি অংশ:
 * ১. ভেতরের ব্রাউজারে লগইন থাকলে সেই লগইন দিয়ে প্রাইভেট ভিডিও (cookies শুধু ফোনের ভেতরে, কাজ শেষে মুছে যায়)
 * ২. MP3-তে কভার ছবি আর গানের নাম/শিল্পী
 * ৩. ভিডিওর একটা অংশ কেটে নামানো ("|cut=শুরু-শেষ" সেকেন্ডে)
 */
final class VideoX {
    static final Pattern CUT = Pattern.compile("\\|cut=(\\d+)-(\\d+)");

    static void apply(YoutubeDLRequest r, Item it, boolean mp3, boolean audio, File dir) {
        if (mp3) {   // MP3-তে কভার ছবি আর নাম/শিল্পী (ffmpeg দিয়ে)
            r.addOption("--embed-thumbnail");
            r.addOption("--convert-thumbnails", "jpg");
        }
        if (audio) r.addOption("--embed-metadata");
        int[] c = cut(it.format);
        if (c != null) {
            r.addOption("--download-sections", "*" + c[0] + "-" + c[1]);
            r.addOption("--force-keyframes-at-cuts");
        }
        cookies(r, it.url, dir);
    }

    static int[] cut(String f) {
        if (f == null) return null;
        Matcher m = CUT.matcher(f);
        if (!m.find()) return null;
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
        return b > a ? new int[]{a, b} : null;
    }

    /** "1:30" বা "90" বা "1:02:03" থেকে সেকেন্ড; ভুল হলে -1 */
    static int secs(String s) {
        s = s == null ? "" : s.trim();
        if (s.isEmpty()) return -1;
        if (!s.matches("\\d{1,2}(:\\d{1,2}){0,2}") && !s.matches("\\d+")) return -1;
        int t = 0;
        for (String p : s.split(":")) t = t * 60 + Integer.parseInt(p);
        return t;
    }

    /** লিংকের সাইটের মূল ঠিকানা (fb.watch → facebook.com) */
    static String baseDomain(String url) {
        String h = Sites.host(url);
        if (h.startsWith("www.") || h.startsWith("m.") || h.startsWith("web.") || h.startsWith("mobile.")) h = h.substring(h.indexOf('.') + 1);
        if (h.equals("fb.watch") || h.equals("fb.com")) return "facebook.com";
        if (h.equals("youtu.be")) return "youtube.com";
        if (h.equals("vm.tiktok.com") || h.equals("vt.tiktok.com")) return "tiktok.com";
        if (h.equals("pin.it")) return "pinterest.com";
        String[] p = h.split("\\.");
        return p.length > 2 ? p[p.length - 2] + "." + p[p.length - 1] : h;
    }

    /** ব্রাউজারে লগইন থাকলে yt-dlp-কে সেই cookies দেওয়া (সেটিংসে বন্ধ করা যায়) */
    static void cookies(YoutubeDLRequest r, String url, File dir) {
        if (!PrefsX.useLogin() || url == null || !url.startsWith("http")) return;
        try {
            String dom = baseDomain(url);
            if (dom.isEmpty()) return;
            CookieManager cm = CookieManager.getInstance();
            StringBuilder b = new StringBuilder("# Netscape HTTP Cookie File\n");
            int n = 0;
            for (String host : new String[]{"https://www." + dom + "/", "https://m." + dom + "/", "https://" + dom + "/"}) {
                String all = cm.getCookie(host);
                if (all == null) continue;
                for (String kv : all.split(";")) {
                    int eq = kv.indexOf('=');
                    if (eq <= 0) continue;
                    String k = kv.substring(0, eq).trim(), v = kv.substring(eq + 1).trim();
                    if (b.indexOf("\t" + k + "\t") >= 0) continue;
                    b.append('.').append(dom).append("\tTRUE\t/\tTRUE\t2147483647\t").append(k).append('\t').append(v).append('\n');
                    n++;
                }
            }
            if (n == 0) return;
            dir.mkdirs();
            File f = new File(dir, ".login-cookies.txt");
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(b.toString().getBytes(StandardCharsets.UTF_8)); }
            r.addOption("--cookies", f.getAbsolutePath());
        } catch (Throwable ignored) { }
    }

    /** তথ্য আনার সময়ও লগইন (প্রাইভেট ভিডিওর নাম আর মান দেখাতে) */
    static void infoCookies(YoutubeDLRequest r, String url) {
        if (Hub.app == null) return;
        File d = new File(Hub.app.getCacheDir(), "info-login");
        cookies(r, url, d);
    }

    /** লগইন আছে কিনা (প্রাইভেট ভিডিওর ভুলের বার্তায় কাজে লাগে) */
    static boolean loggedIn(String url) {
        try {
            String c = CookieManager.getInstance().getCookie("https://www." + baseDomain(url) + "/");
            return c != null && c.length() > 20;
        } catch (Throwable e) { return false; }
    }

    static String hms(int s) { return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60); }
}
