package com.mohammadia.smartdm;

import android.net.Uri;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** কোন লিংক ভিডিও সাইটের, আর শেয়ার করা লেখা থেকে লিংক বের করা */
public final class Sites {
    static final String[] VIDEO_HOSTS = {"facebook.com", "fb.watch", "fb.com", "instagram.com", "tiktok.com", "youtube.com", "youtu.be",
            "twitter.com", "x.com", "vimeo.com", "dailymotion.com", "likee.video", "pinterest.com", "pin.it", "reddit.com", "threads.net",
            "snapchat.com", "soundcloud.com", "twitch.tv", "bilibili.com"};

    public static String host(String url) {
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Exception e) { return ""; }
    }

    public static boolean isVideoSite(String url) {
        String h = host(url);
        for (String v : VIDEO_HOSTS) if (h.equals(v) || h.endsWith("." + v)) return true;
        return false;
    }

    public static String siteName(String url) {
        String h = host(url);
        if (h.contains("facebook") || h.contains("fb.")) return "Facebook";
        if (h.contains("instagram")) return "Instagram";
        if (h.contains("tiktok")) return "TikTok";
        if (h.contains("youtu")) return "YouTube";
        if (h.contains("twitter") || h.equals("x.com") || h.endsWith(".x.com")) return "X";
        if (h.startsWith("www.")) h = h.substring(4);
        return h;
    }

    static final Pattern URL = Pattern.compile("(https?://[^\\s<>\"']+)", Pattern.CASE_INSENSITIVE);

    /** শেয়ার করা লেখার ভেতর থেকে প্রথম লিংকটা নেয় */
    public static String extract(String text) {
        if (text == null) return null;
        Matcher m = URL.matcher(text);
        if (!m.find()) {
            String t = text.trim();
            if (t.matches("^(www\\.)?[a-z0-9.-]+\\.[a-z]{2,}(/\\S*)?$")) return "https://" + t;
            return null;
        }
        String u = m.group(1);
        while (u.endsWith(".") || u.endsWith(",") || u.endsWith(")") || u.endsWith("]")) u = u.substring(0, u.length() - 1);
        return u;
    }
}
