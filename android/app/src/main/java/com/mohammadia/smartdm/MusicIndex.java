package com.mohammadia.smartdm;

import android.net.Uri;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;

/**
 * সব উৎসের গান এক জায়গায়: ফোনের ফাইল, Spotify থেকে আনা তালিকা, আমার YouTube তালিকা, পছন্দ।
 * একই গান (নাম + শিল্পী) একবারই দেখানো হয়, পাশে কোন কোন জায়গায় আছে তা লেখা থাকে।
 */
final class MusicIndex {
    static final int PHONE = 1, SPOTIFY = 2, MYYT = 4, FAV = 8, YTM = 16, YTVIDEO = 32;

    static final class Entry {
        Music.Track t;
        int bits;
        Entry(Music.Track t, int bits) { this.t = t; this.bits = bits; }
    }

    private static HashMap<String, List<Entry>> byTitle;
    private static ArrayList<Entry> all;
    private static long builtAt;

    private static volatile boolean dirty;

    static void invalidate() { dirty = true; }   // lock ছাড়া, যাতে Music-এর lock-এর সাথে আটকে না যায়

    private static final Pattern NOISE = Pattern.compile("[\\(\\[][^\\)\\]]*(official|video|audio|lyric|visuali[sz]er|\\bmv\\b|\\bhd\\b|4k)[^\\)\\]]*[\\)\\]]", Pattern.CASE_INSENSITIVE);
    private static final Pattern JUNK = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

    static String norm(String s) { return s == null ? "" : JUNK.matcher(Music.lower(NOISE.matcher(s).replaceAll(" "))).replaceAll(""); }

    static String artistKey(String a) {
        if (a == null) return "";
        return norm(a.replace(" - Topic", "").split(",|&|\u2022| feat\\.? | ft\\.? ")[0]);
    }

    static boolean sameArtist(String x, String y) { return x.isEmpty() || y.isEmpty() || x.contains(y) || y.contains(x); }

    private static Entry find(HashMap<String, List<Entry>> map, Music.Track t) {
        List<Entry> l = map.get(norm(t.title));
        if (l == null) return null;
        String a = artistKey(t.artist);
        for (Entry e : l) if (sameArtist(a, artistKey(e.t.artist))) return e;
        return null;
    }

    private static Entry put(HashMap<String, List<Entry>> map, ArrayList<Entry> list, Music.Track t, int bits) {
        if (norm(t.title).isEmpty()) return null;
        Entry e = find(map, t);
        if (e != null) {
            e.bits |= bits;
            // নাম-জানা গানে আসল ঠিকানা থাকলে সেটা নেওয়া
            if (e.t.needsLookup() && !t.url.isEmpty() && !t.isLocal()) { e.t.url = t.url; e.t.id = t.id; if (e.t.thumb.isEmpty()) e.t.thumb = t.thumb; }
            return e;
        }
        Music.Track c = Music.Track.of(t.json());
        c.video = t.video;
        c.album = t.album;
        e = new Entry(c, bits);
        String k = norm(t.title);
        List<Entry> l = map.get(k);
        if (l == null) map.put(k, l = new ArrayList<>(1));
        l.add(e);
        list.add(e);
        return e;
    }

    static ArrayList<Music.Track> phone() {
        ArrayList<Music.Track> out = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE || it.finalUri == null || !PlayerActivity.isAudio(it) || Vault.has(it)) continue;
            out.add(Music.Track.local(Uri.parse(it.finalUri), it.name));
        }
        return out;
    }

    private static synchronized void build() {
        if (byTitle != null && !dirty && System.currentTimeMillis() - builtAt < 5000) return;
        dirty = false;
        HashMap<String, List<Entry>> map = new HashMap<>();
        ArrayList<Entry> list = new ArrayList<>();
        for (Music.Track t : phone()) put(map, list, t, PHONE);
        for (Music.Playlist p : Music.playlists()) if (p.source.contains("spotify")) for (Music.Track t : p.tracks) put(map, list, t, SPOTIFY);
        for (Music.Playlist p : GoogleAccount.playlists()) for (Music.Track t : p.tracks) put(map, list, t, MYYT);
        for (Music.Track t : Music.favorites()) put(map, list, t, FAV);
        byTitle = map;
        all = list;
        builtAt = System.currentTimeMillis();
    }

    /** গানটা কোথায় কোথায় আছে */
    static synchronized int sources(Music.Track t) {
        build();
        int b = t.isLocal() ? PHONE : Music.ytId(t.url) != null ? (t.video ? YTVIDEO : YTM) : 0;
        Entry e = find(byTitle, t);
        if (e != null) b |= e.bits;
        return b;
    }

    /** নিজের কাছে থাকা গান আগে, তারপর YouTube Music-এর; একই গান দুবার নয় */
    static synchronized ArrayList<Music.Track> merge(String q, List<Music.Track> online) {
        build();
        String[] words = Music.lower(q).trim().split("\\s+");
        LinkedHashMap<Entry, Music.Track> mine = new LinkedHashMap<>();
        for (Entry e : all) {
            String hay = Music.lower(e.t.title + " " + e.t.artist + " " + e.t.album);
            boolean ok = true;
            for (String w : words) if (!hay.contains(w)) { ok = false; break; }
            if (ok && mine.size() < 15) mine.put(e, e.t);
        }
        HashMap<String, List<Entry>> seen = new HashMap<>();
        ArrayList<Entry> out = new ArrayList<>();
        for (Entry e : mine.keySet()) put(seen, out, e.t, e.bits);
        for (Music.Track t : online) put(seen, out, t, 0);
        ArrayList<Music.Track> l = new ArrayList<>();
        for (Entry e : out) l.add(e.t);
        return l;
    }

    static boolean mine(Music.Track t) { return (sources(t) & (PHONE | SPOTIFY | MYYT | FAV)) != 0; }

    static List<String> labels(int bits) {
        ArrayList<String> l = new ArrayList<>();
        if ((bits & PHONE) != 0) l.add(T.s("src_phone"));
        if ((bits & SPOTIFY) != 0) l.add("Spotify");
        if ((bits & MYYT) != 0) l.add(T.s("src_myyt"));
        if ((bits & YTM) != 0) l.add("YouTube Music");
        else if ((bits & YTVIDEO) != 0) l.add(T.s("src_video"));
        return l;
    }

    static int color(String label) {
        if ("Spotify".equals(label)) return 0xFF1DB954;
        if (label.equals(T.s("src_phone"))) return 0xFF3B82F6;
        return 0xFFFF4D67;
    }
}
