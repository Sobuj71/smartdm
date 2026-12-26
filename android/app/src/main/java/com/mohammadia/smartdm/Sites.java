package com.mohammadia.smartdm;

import android.net.Uri;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** কোন লিংক ভিডিও সাইটের, আর শেয়ার করা লেখা থেকে লিংক বের করা */
public final class Sites {
    static final String[] VIDEO_HOSTS = {"facebook.com", "fb.watch", "fb.com", "instagram.com", "tiktok.com", "youtube.com", "youtu.be",
            "twitter.com", "x.com", "vimeo.com", "dailymotion.com", "likee.video", "pinterest.com", "pin.it", "reddit.com", "threads.net",
            "snapchat.com", "soundcloud.com", "twitch.tv", "bilibili.com", "b23.tv",
            // নতুন সাইট (yt-dlp এগুলো চেনে)
            "linkedin.com", "tumblr.com", "t.me", "imgur.com", "9gag.com", "vk.com", "vkvideo.ru", "ok.ru", "rumble.com", "streamable.com",
            "audiomack.com", "bandcamp.com", "mixcloud.com", "kick.com", "bitchute.com", "ted.com"};

    /** ভেতরের ব্রাউজারের শুরুর পাতার সাইটগুলো: নাম, ঠিকানা, রং */
    static final String[][] TILES = {
            {"Facebook", "https://m.facebook.com/watch/", "#1877F2"}, {"YouTube", "https://m.youtube.com/", "#FF0000"},
            {"TikTok", "https://www.tiktok.com/", "#111111"}, {"Instagram", "https://www.instagram.com/", "#E1306C"},
            {"X", "https://x.com/", "#222222"}, {"Likee", "https://likee.video/", "#FF3C6E"},
            {"Dailymotion", "https://www.dailymotion.com/", "#0D0D0D"}, {"Vimeo", "https://vimeo.com/", "#1AB7EA"},
            {"Pinterest", "https://www.pinterest.com/", "#E60023"}, {"Reddit", "https://www.reddit.com/", "#FF4500"},
            {"SoundCloud", "https://soundcloud.com/", "#FF5500"}, {"LinkedIn", "https://www.linkedin.com/", "#0A66C2"},
            {"Tumblr", "https://www.tumblr.com/", "#36465D"}, {"Telegram", "https://t.me/s/", "#229ED9"},
            {"Twitch", "https://m.twitch.tv/", "#9146FF"}, {"Bilibili", "https://www.bilibili.tv/", "#00A1D6"},
            {"9GAG", "https://9gag.com/", "#222222"}, {"Imgur", "https://imgur.com/", "#1BB76E"},
            {"VK", "https://vk.com/video", "#0077FF"}, {"Rumble", "https://rumble.com/", "#85C742"},
            {"Streamable", "https://streamable.com/", "#0F90FA"}, {"Google", "https://www.google.com/", "#4285F4"}};

    /** শুরুর পাতার ভাগ: নাম (লেখার চাবি), আর প্রতিটা সাইটের নাম, ঠিকানা, রং (লোগো না এলে রং দেখায়) */
    static final Object[][] GROUPS = {
            // টরেন্ট উৎস ও ফ্রি মুভি সাইটসমূহ
            {"br_g_torrent", new String[][]{
                    {"Ubuntu", "https://ubuntu.com/download/alternative-downloads", "#E95420"},
                    {"Debian", "https://cdimage.debian.org/debian-cd/current/amd64/bt-cd/", "#A81D33"},
                    {"Fedora", "https://fedoraproject.org/torrents/", "#3C6EB4"},
                    {"Arch Linux", "https://archlinux.org/download/", "#1793D1"},
                    {"Blender Films", "https://webtorrent.io/free-torrents", "#F5792A"},
                    {"Archive.org", "https://archive.org/details/prelinger", "#333333"},
                    {"Archive Movies", "https://archive.org/details/feature_films", "#4A4A4A"},
                    {"Public Domain", "https://www.publicdomaintorrents.info/", "#2E7D32"},
                    {"Legit Torrents", "https://www.legittorrents.info/", "#1565C0"},
                    {"Vodo", "https://vodo.net/", "#6A1B9A"},
                    {"Tubi TV", "https://tubitv.com/", "#FA382F"},
                    {"Pluto TV", "https://pluto.tv/", "#000000"},
                    {"Plex Movies", "https://watch.plex.tv/", "#E5A00D"},
                    {"1337x", "https://1337x.to/", "#D63600"},
                    {"The Pirate Bay", "https://thepiratebay.org/", "#4C3626"},
                    {"TorLock", "https://www.torlock.com/", "#1E88E5"},
                    {"EXT.to", "https://ext.to/", "#3949AB"},
                    {"LimeTorrents", "https://www.limetorrents.lol/", "#689F38"},
                    {"TorrentDownloads", "https://www.torrentdownloads.pro/", "#0277BD"},
                    {"Knaben", "https://knaben.eu/", "#455A64"},
                    {"EZTV", "https://eztvx.to/", "#00897B"},
                    {"BitSearch", "https://bitsearch.to/", "#5E35B1"},
                    {"Nyaa.si", "https://nyaa.si/", "#1565C0"},
                    {"RuTracker", "https://rutracker.org/", "#263238"},
                    {"FitGirl Repacks", "https://fitgirl-repacks.site/", "#D81B60"},
                    {"TorrentFunk", "https://www.torrentfunk.com/", "#F4511E"},
                    {"Torrends.to", "https://torrends.to/", "#00838F"},
                    {"YTS", "https://yts.mx/", "#6AC045"}}},
            {"br_g_music", new String[][]{
                    {"YT Music", "https://music.youtube.com/", "#FF0000"}, {"Spotify", "https://open.spotify.com/", "#1DB954"},
                    {"SoundCloud", "https://soundcloud.com/", "#FF5500"}, {"Audiomack", "https://audiomack.com/", "#FFA200"},
                    {"Bandcamp", "https://bandcamp.com/", "#1DA0C3"}, {"Mixcloud", "https://www.mixcloud.com/", "#5000FF"},
                    {"JioSaavn", "https://www.jiosaavn.com/", "#2BC5B4"}, {"Deezer", "https://www.deezer.com/", "#A238FF"}}},
            {"br_g_video", new String[][]{
                    {"YouTube", "https://m.youtube.com/", "#FF0000"}, {"Facebook", "https://m.facebook.com/watch/", "#1877F2"},
                    {"TikTok", "https://www.tiktok.com/", "#111111"}, {"Likee", "https://likee.video/", "#FF3C6E"},
                    {"Dailymotion", "https://www.dailymotion.com/", "#0D0D0D"}, {"Vimeo", "https://vimeo.com/", "#1AB7EA"},
                    {"Twitch", "https://m.twitch.tv/", "#9146FF"}, {"Bilibili", "https://www.bilibili.tv/", "#00A1D6"},
                    {"Rumble", "https://rumble.com/", "#85C742"}, {"Streamable", "https://streamable.com/", "#0F90FA"},
                    {"Kick", "https://kick.com/", "#53FC18"}, {"TED", "https://www.ted.com/", "#E62B1E"}}},
            {"br_g_social", new String[][]{
                    {"Instagram", "https://www.instagram.com/", "#E1306C"}, {"X", "https://x.com/", "#222222"},
                    {"Threads", "https://www.threads.net/", "#111111"}, {"Pinterest", "https://www.pinterest.com/", "#E60023"},
                    {"Reddit", "https://www.reddit.com/", "#FF4500"}, {"LinkedIn", "https://www.linkedin.com/", "#0A66C2"},
                    {"Telegram", "https://t.me/s/", "#229ED9"}, {"Tumblr", "https://www.tumblr.com/", "#36465D"},
                    {"9GAG", "https://9gag.com/", "#222222"}, {"Imgur", "https://imgur.com/", "#1BB76E"},
                    {"VK", "https://vk.com/video", "#0077FF"}, {"Google", "https://www.google.com/", "#4285F4"}}}};

    static String base(String host) {
        if (host == null) return "";
        if (host.startsWith("www.")) host = host.substring(4);
        else if (host.startsWith("m.")) host = host.substring(2);
        return host;
    }

    /** শুরুর পাতার কোন সাইটের ঠিকানা এটা (নাম, ঠিকানা, রং), না হলে null */
    static String[] tileFor(String url) {
        if (url == null || !url.startsWith("http")) return null;
        String h = base(host(url));
        if (h.isEmpty()) return null;
        for (Object[] g : GROUPS) for (String[] t : (String[][]) g[1]) {
            String b = base(host(t[1]));
            if (h.equals(b) || h.endsWith("." + b)) return t;
        }
        return null;
    }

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

    static final Pattern URL = Pattern.compile("((?:https?|s?ftp)://[^\\s<>\"']+)", Pattern.CASE_INSENSITIVE);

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
