package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SmartDM Music: YouTube Music থেকে গান খোঁজা, বিজ্ঞাপন ছাড়া সরাসরি শোনা (স্ক্রিন বন্ধেও),
 * পছন্দের তালিকা, আর Spotify-র প্লেলিস্টের গানের নাম এনে YouTube Music-এ মিলিয়ে চালানো।
 * Spotify-র নিজের গান (তালাবদ্ধ) চালানো বা নামানো হয় না; শুধু গানের নাম আর শিল্পী নেওয়া হয়।
 */
final class Music {
    static final String TAG = "SmartDM";

    /** একটা গান বা ভিডিও */
    static final class Track {
        String id = "", url = "", title = "", artist = "", thumb = "", query = "";
        String album = "";   // ফোনের গানের অ্যালবাম (ফাইলে থাকলে)
        int dur;           // সেকেন্ড
        boolean video;     // YouTube-এর ভিডিও খোঁজ থেকে (গানের তালিকার নয়)
        String local;      // ফোনে নামানো ফাইল (content://)

        static Track local(Uri u, String name) {
            Track t = new Track();
            t.local = u.toString();
            t.title = name == null ? "" : name;
            t.url = u.toString();
            try { LocalMeta.apply(t); } catch (Exception ignored) { }   // ফাইলের ভেতরের নাম, শিল্পী, কভার (আগে পড়া থাকলে)
            return t;
        }

        /** শুধু নাম জানা (Spotify থেকে আনা): চালানোর সময় YouTube Music-এ খুঁজে নেওয়া হয় */
        static Track byName(String title, String artist, int durSec) {
            Track t = new Track();
            t.title = title == null ? "" : title;
            t.artist = artist == null ? "" : artist;
            t.query = (t.title + " " + t.artist).trim();
            t.dur = durSec;
            return t;
        }

        String key() { return !url.isEmpty() ? url : "q:" + query; }
        boolean isLocal() { return local != null && !local.isEmpty(); }
        boolean needsLookup() { return url.isEmpty() && !query.isEmpty(); }

        JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id).put("u", url).put("t", title).put("a", artist).put("th", thumb).put("q", query).put("d", dur);
                if (local != null) o.put("l", local);
            } catch (Exception ignored) { }
            return o;
        }

        static Track of(JSONObject o) {
            Track t = new Track();
            t.id = o.optString("id", ""); t.url = o.optString("u", ""); t.title = o.optString("t", "");
            t.artist = o.optString("a", ""); t.thumb = o.optString("th", ""); t.query = o.optString("q", "");
            t.dur = o.optInt("d", 0);
            if (o.has("l")) t.local = o.optString("l", null);
            return t;
        }
    }

    /** হোমের ধরনগুলো: নাম আর খোঁজার কথা */
    static String[][] moods() {
        return new String[][]{
                {T.s("mu_m_top"), "top hits 2026"},
                {T.s("mu_m_bangla"), "bangla new song 2026"},
                {T.s("mu_m_hindi"), "hindi new songs 2026"},
                {T.s("mu_m_romantic"), "romantic bangla song"},
                {T.s("mu_m_folk"), "bangla folk song"},
                {T.s("mu_m_lofi"), "lofi chill mix"},
                {T.s("mu_m_english"), "english pop hits"},
                {T.s("mu_m_rabindra"), "rabindra sangeet"},
                {T.s("mu_m_nazrul"), "nazrul geeti"},
                {T.s("mu_m_band"), "bangla band song"}};
    }

    // ---------------- খোঁজা ----------------

    /** YouTube Music-এ গান খোঁজে (নাম, শিল্পী, সময়, চারকোনা কভার); না পেলে yt-dlp দিয়ে সাধারণ YouTube খোঁজ */
    static ArrayList<Track> search(String q) throws Exception {
        try {
            ArrayList<Track> l = ytMusic(q);
            android.util.Log.i(TAG, "MUSIC search ytmusic n=" + l.size() + " q=" + q);
            if (!l.isEmpty()) return l;
        } catch (Throwable e) {
            android.util.Log.w(TAG, "MUSIC ytmusic search failed: " + e);
        }
        if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
        ArrayList<Track> l = flat("ytsearch25:" + q, 25);
        android.util.Log.i(TAG, "MUSIC search yt n=" + l.size() + " q=" + q);
        return l;
    }

    static final String YTM_VER = "1.20260707.12.00", SONGS = "EgWKAQIIAWoKEAoQAxAEEAkQBQ==";

    /** YouTube Music-এর নিজের খোঁজ (ওয়েবসাইট যেভাবে খোঁজে), শুধু গান */
    static ArrayList<Track> ytMusic(String q) throws Exception { return MusicWeb.search(q, SONGS); }

    static void collect(Object o, String key, ArrayList<JSONObject> out, int depth) {
        if (depth > 40) return;
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            for (Iterator<String> it = j.keys(); it.hasNext(); ) {
                String k = it.next();
                Object v = j.opt(k);
                if (k.equals(key) && v instanceof JSONObject) out.add((JSONObject) v);
                else collect(v, key, out, depth + 1);
            }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) collect(a.opt(i), key, out, depth + 1);
        }
    }

    static String runs(JSONObject r, int col) {
        JSONArray fc = r.optJSONArray("flexColumns");
        if (fc == null || fc.length() <= col) return "";
        JSONObject t = fc.optJSONObject(col).optJSONObject("musicResponsiveListItemFlexColumnRenderer");
        JSONArray rs = t == null ? null : t.optJSONObject("text") == null ? null : t.optJSONObject("text").optJSONArray("runs");
        if (rs == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < rs.length(); i++) b.append(rs.optJSONObject(i).optString("text", ""));
        return b.toString();
    }

    static final Pattern DUR = Pattern.compile("^(\\d+):(\\d{2})(?::(\\d{2}))?$");

    static Track fromRenderer(JSONObject r) {
        JSONObject pd = r.optJSONObject("playlistItemData");
        String id = pd == null ? "" : pd.optString("videoId", "");
        if (id.length() != 11) return null;
        Track t = new Track();
        t.id = id;
        t.url = "https://www.youtube.com/watch?v=" + id;
        t.title = runs(r, 0);
        String[] parts = runs(r, 1).split(" \u2022 ");
        ArrayList<String> rest = new ArrayList<>();
        for (String p : parts) {
            p = p.trim();
            Matcher m = DUR.matcher(p);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
                t.dur = m.group(3) != null ? a * 3600 + b * 60 + Integer.parseInt(m.group(3)) : a * 60 + b;
            } else if (!p.isEmpty() && !p.equals("Song") && !p.equals("Video") && !p.matches(".*\\b(views|plays)$")) rest.add(p);
        }
        t.artist = rest.isEmpty() ? "" : rest.get(0);
        JSONArray th = null;
        try { th = r.getJSONObject("thumbnail").getJSONObject("musicThumbnailRenderer").getJSONObject("thumbnail").getJSONArray("thumbnails"); } catch (Exception ignored) { }
        if (th != null && th.length() > 0) {
            String u = th.optJSONObject(th.length() - 1).optString("url", "");
            if (u.contains("googleusercontent.com") && u.contains("=w")) u = u.replaceAll("=w\\d+-h\\d+", "=w400-h400");
            t.thumb = u;
        }
        if (t.thumb.isEmpty()) t.thumb = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
        return t;
    }

    static ArrayList<Track> flat(String target, int max) throws Exception {
        YoutubeDLRequest r = new YoutubeDLRequest(target);
        r.addOption("-J");
        r.addOption("--flat-playlist");
        r.addOption("--playlist-end", String.valueOf(max));
        YoutubeDLResponse res = YoutubeDL.getInstance().execute(r, null, null);
        JSONObject j = new JSONObject(res.getOut());
        JSONArray arr = j.optJSONArray("entries");
        ArrayList<Track> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e == null) continue;
            Track t = fromInfo(e);
            if (t.id.isEmpty() || t.id.length() != 11) continue;   // শুধু গান/ভিডিও, চ্যানেল বা অ্যালবাম নয়
            out.add(t);
        }
        return out;
    }

    static Track fromInfo(JSONObject e) {
        Track t = new Track();
        t.id = e.optString("id", "");
        t.url = t.id.length() == 11 ? "https://www.youtube.com/watch?v=" + t.id : e.optString("webpage_url", e.optString("url", ""));
        t.title = e.optString("track", e.optString("title", ""));
        String a = "";
        JSONArray arts = e.optJSONArray("artists");
        if (arts != null && arts.length() > 0) {
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < arts.length(); k++) { if (k > 0) b.append(", "); b.append(arts.optString(k)); }
            a = b.toString();
        }
        if (a.isEmpty()) a = e.optString("artist", "");
        if (a.isEmpty()) a = e.optString("channel", e.optString("uploader", ""));
        if (a.endsWith(" - Topic")) a = a.substring(0, a.length() - 8);
        t.artist = a;
        t.dur = (int) e.optDouble("duration", 0);
        t.thumb = t.id.length() == 11 ? "https://i.ytimg.com/vi/" + t.id + "/hqdefault.jpg" : "";
        JSONArray th = e.optJSONArray("thumbnails");
        if (t.thumb.isEmpty() && th != null && th.length() > 0) t.thumb = th.optJSONObject(th.length() - 1).optString("url", "");
        return t;
    }

    // ---------------- চালানোর ঠিকানা ----------------

    static final class Stream {
        String url;
        Map<String, String> headers = new HashMap<>();
        long at;
    }

    static final HashMap<String, Stream> streams = new HashMap<>();
    static final String AUDIO_FMT = "ba[ext=m4a]/ba[acodec^=mp4a]/ba/b";
    static final String SAVER_FMT = "wa[ext=m4a]/wa[acodec^=mp4a]/wa/ba";
    static final String VIDEO_FMT = "b[height<=720][ext=mp4][vcodec!=none][acodec!=none]/b[vcodec!=none][acodec!=none]/b";
    /** প্রথম ঠিকানা না চললে: একসাথে ভিডিও-অডিও থাকা সাধারণ MP4 (প্রায় সব ফোনে চলে) */
    static final String ALT_FMT = "18/b[ext=mp4][vcodec!=none][acodec!=none]/b[ext=mp4]/b";

    /** নাম দিয়ে আনা গান হলে আগে YouTube Music-এ খুঁজে ঠিকানা বসায় */
    static void lookup(Track t) throws Exception {
        if (!t.needsLookup()) return;
        ArrayList<Track> l = search(t.query);
        if (l.isEmpty()) throw new Exception(T.s("mu_not_found"));
        Track f = l.get(0);
        t.id = f.id; t.url = f.url; t.thumb = f.thumb;
        if (t.dur == 0) t.dur = f.dur;
        if (t.artist.isEmpty()) t.artist = f.artist;
    }

    /** yt-dlp দিয়ে সরাসরি শোনার/দেখার ঠিকানা (৪ ঘণ্টা মনে রাখে) */
    static Stream resolve(Track t, boolean video) throws Exception { return resolve(t, video, false); }

    static String streamKey(Track t, boolean video, boolean alt) {
        return (alt ? "x|" : video ? "v|" : (PrefsX.dataSaver() ? "s|" : "a|")) + t.key();
    }

    /** ঠিকানা আগে থেকেই জানা আছে কি না (তাহলে গান সাথে সাথে শুরু হবে) */
    static boolean cached(Track t, boolean video) {
        if (t == null || t.isLocal()) return true;
        synchronized (streams) {
            Stream s = streams.get(streamKey(t, video, false));
            return s != null && System.currentTimeMillis() - s.at < 4 * 3600_000L;
        }
    }

    static final HashMap<String, Object> locks = new HashMap<>();

    /** তালিকা দেখানোর সময় ওপরের কয়েকটা গানের ঠিকানা পেছনে খুঁজে রাখা, যাতে চাপলেই দ্রুত বাজে */
    static final java.util.concurrent.ExecutorService warmer = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** কোন গান কখন আগে থেকে খোঁজা হয়েছে: একই গান ১০ মিনিটে একবারের বেশি নয় (ব্যর্থ হলেও বারবার নয়) */
    static final HashMap<String, Long> warmed = new HashMap<>();

    static void warm(List<Track> l, int n) {
        if (l == null) return;
        final ArrayList<Track> pick = new ArrayList<>();
        long now = System.currentTimeMillis();
        synchronized (warmed) {
            for (Track t : l) {
                if (pick.size() >= n) break;
                if (t == null || t.isLocal() || cached(t, false)) continue;
                Long at = warmed.get(t.key());
                if (at != null && now - at < 10 * 60_000L) continue;
                warmed.put(t.key(), now);
                pick.add(t);
            }
        }
        for (Track t : pick) warmer.execute(() -> {
            if (cached(t, false)) return;
            long t0 = System.currentTimeMillis();
            try { resolve(t, false, false); android.util.Log.i(TAG, "MUSIC warmed in " + (System.currentTimeMillis() - t0) + "ms id=" + t.id); }
            catch (Throwable e) { android.util.Log.w(TAG, "MUSIC warm failed: " + e.getMessage()); }
        });
    }

    static Stream resolve(Track t, boolean video, boolean alt) throws Exception {
        if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
        // একই গানের একই ধরনের ঠিকানা একসাথে দুবার না খোঁজা: আগে থেকে খোঁজা চললে সেটার শেষ পর্যন্ত অপেক্ষা।
        // ধরন অনুযায়ী আলাদা তালা, যাতে আটকে যাওয়া একটা খোঁজার পেছনে দ্বিতীয় চেষ্টা (অন্য ধরন) আটকে না থাকে।
        String qkey = streamKey(t, video, alt);
        Object lock;
        synchronized (locks) { lock = locks.get(qkey); if (lock == null) { lock = new Object(); locks.put(qkey, lock); } }
        synchronized (lock) {
            synchronized (streams) {
                Stream s = streams.get(qkey);
                if (s != null && System.currentTimeMillis() - s.at < 4 * 3600_000L) return s;
            }
            return resolveNow(t, video, alt, qkey);
        }
    }

    static Stream resolveNow(Track t, boolean video, boolean alt, String qkey) throws Exception {
        lookup(t);
        String key = (alt ? "x|" : video ? "v|" : (PrefsX.dataSaver() ? "s|" : "a|")) + t.url;
        synchronized (streams) {
            Stream s = streams.get(key);
            if (s != null && System.currentTimeMillis() - s.at < 4 * 3600_000L) { if (!qkey.equals(key)) streams.put(qkey, s); return s; }
        }
        YoutubeDLRequest r = new YoutubeDLRequest(t.url);
        r.addOption("-j");
        r.addOption("--no-playlist");
        // নেট আটকে গেলে অনন্তকাল অপেক্ষা নয়: প্রতিটা সংযোগে সর্বোচ্চ ১২ সেকেন্ড, কম বারবার চেষ্টা
        r.addOption("--socket-timeout", "12");
        r.addOption("--retries", "2");
        r.addOption("--extractor-retries", "1");
        r.addOption("-f", alt ? ALT_FMT : video ? VIDEO_FMT : (PrefsX.dataSaver() ? SAVER_FMT : AUDIO_FMT));
        // দ্বিতীয়বার: YouTube-এর অন্য কয়েক ধরনের প্লেয়ার থেকে ঠিকানা চাওয়া (ফোনে JavaScript ছাড়া যেগুলো চলে)
        if (alt && ytId(t.url) != null) r.addOption("--extractor-args", "youtube:player_client=default,android_vr,ios");
        YoutubeDLResponse res = YoutubeDL.getInstance().execute(r, null, null);
        JSONObject j = new JSONObject(res.getOut());
        Stream s = new Stream();
        s.url = j.optString("url", "");
        if (s.url.isEmpty()) {
            JSONArray rf = j.optJSONArray("requested_formats");
            if (rf != null && rf.length() > 0) s.url = rf.optJSONObject(rf.length() - 1).optString("url", "");
        }
        if (s.url.isEmpty()) throw new Exception(T.s("cant_play"));
        JSONObject hd = j.optJSONObject("http_headers");
        if (hd != null) for (Iterator<String> it = hd.keys(); it.hasNext(); ) { String k = it.next(); s.headers.put(k, hd.optString(k)); }
        s.at = System.currentTimeMillis();
        // নাম, শিল্পী, ছবি না থাকলে বসানো
        Track info = fromInfo(j);
        if (t.title.isEmpty()) t.title = info.title;
        if (t.artist.isEmpty()) t.artist = info.artist;
        if (t.dur == 0) t.dur = info.dur;
        if (t.thumb.isEmpty()) t.thumb = j.optString("thumbnail", info.thumb);
        synchronized (streams) { streams.put(key, s); if (!qkey.equals(key)) streams.put(qkey, s); }
        android.util.Log.i(TAG, "MUSIC resolved video=" + video + " alt=" + alt + " id=" + t.id + " ext=" + j.optString("ext") + " host=" + Sites.host(s.url));
        return s;
    }

    // ---------------- Spotify ----------------

    static final class Imported {
        String name = "", kind = "", link = "";
        ArrayList<Track> tracks = new ArrayList<>();
    }

    static final Pattern SPOTIFY = Pattern.compile("open\\.spotify\\.com/(?:intl-[a-z]{2}(?:-[a-zA-Z]+)?/)?(?:embed/)?(track|album|playlist)/([A-Za-z0-9]{10,40})");

    static boolean isSpotify(String s) { return s != null && (s.contains("open.spotify.com/") || s.contains("spotify.link/") || s.contains("spotify.app.link/")); }

    /** Spotify লিংক থেকে গানের নাম আর শিল্পী আনা (Spotify-র খোলা embed পাতা থেকে; কোনো অ্যাকাউন্ট লাগে না) */
    static Imported spotify(String link) throws Exception {
        String u = Sites.extract(link);
        if (u == null) u = link.trim();
        Matcher m = SPOTIFY.matcher(u);
        if (!m.find()) {   // ছোট লিংক (spotify.link): খুলে আসল ঠিকানা বের করা
            String page = get(u);
            m = SPOTIFY.matcher(page);
            if (!m.find()) throw new Exception(T.s("mu_sp_bad"));
        }
        String type = m.group(1), id = m.group(2);
        String html = get("https://open.spotify.com/embed/" + type + "/" + id);
        Matcher d = Pattern.compile("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", Pattern.DOTALL).matcher(html);
        if (!d.find()) throw new Exception(T.s("mu_sp_fail"));
        JSONObject root = new JSONObject(d.group(1));
        JSONObject e = root.optJSONObject("props").optJSONObject("pageProps").optJSONObject("state").optJSONObject("data").optJSONObject("entity");
        if (e == null) throw new Exception(T.s("mu_sp_fail"));
        Imported im = new Imported();
        im.kind = type;
        im.link = "https://open.spotify.com/" + type + "/" + id;
        im.name = e.optString("name", e.optString("title", "Spotify"));
        JSONArray tl = e.optJSONArray("trackList");
        if (tl != null && tl.length() > 0) {
            for (int i = 0; i < tl.length(); i++) {
                JSONObject x = tl.optJSONObject(i);
                if (x == null) continue;
                String title = x.optString("title", "");
                if (title.isEmpty()) continue;
                im.tracks.add(Track.byName(title, x.optString("subtitle", ""), (int) (x.optLong("duration", 0) / 1000)));
            }
        } else {
            String artist = e.optString("subtitle", "");
            JSONArray au = e.optJSONArray("artists");
            if (artist.isEmpty() && au != null && au.length() > 0) artist = au.optJSONObject(0).optString("name", "");
            im.tracks.add(Track.byName(e.optString("title", im.name), artist, (int) (e.optLong("duration", 0) / 1000)));
        }
        if (im.tracks.isEmpty()) throw new Exception(T.s("mu_sp_fail"));
        android.util.Log.i(TAG, "MUSIC spotify " + type + " tracks=" + im.tracks.size());
        return im;
    }

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept-Language", "en");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 4_000_000) o.write(b, 0, n);
            String s = o.toString("UTF-8");
            String fin = c.getURL().toString();
            return fin.contains("open.spotify.com") && !s.contains(fin) ? fin + "\n" + s : s;
        } finally { c.disconnect(); }
    }

    // ---------------- পছন্দ আর প্লেলিস্ট (ফোনে থাকে) ----------------

    static final class Playlist {
        String name = "", source = "";
        ArrayList<Track> tracks = new ArrayList<>();
    }

    private static ArrayList<Track> favs;
    private static ArrayList<Playlist> lists;

    static File libFile() { return new File(Hub.app.getFilesDir(), "music.json"); }

    static synchronized void loadLib() {
        if (favs != null) return;
        favs = new ArrayList<>();
        lists = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(History.read(libFile()).startsWith("{") ? History.read(libFile()) : "{}");
            JSONArray f = o.optJSONArray("favs");
            if (f != null) for (int i = 0; i < f.length(); i++) favs.add(Track.of(f.getJSONObject(i)));
            JSONArray l = o.optJSONArray("lists");
            if (l != null) for (int i = 0; i < l.length(); i++) {
                JSONObject x = l.getJSONObject(i);
                Playlist p = new Playlist();
                p.name = x.optString("n", ""); p.source = x.optString("s", "");
                JSONArray tr = x.optJSONArray("t");
                if (tr != null) for (int k = 0; k < tr.length(); k++) p.tracks.add(Track.of(tr.getJSONObject(k)));
                lists.add(p);
            }
        } catch (Exception ignored) { }
    }

    static synchronized void saveLib() {
        loadLib();
        JSONObject o = new JSONObject();
        try {
            JSONArray f = new JSONArray();
            for (Track t : favs) f.put(t.json());
            o.put("favs", f);
            JSONArray l = new JSONArray();
            for (Playlist p : lists) {
                JSONArray tr = new JSONArray();
                for (Track t : p.tracks) tr.put(t.json());
                l.put(new JSONObject().put("n", p.name).put("s", p.source).put("t", tr));
            }
            o.put("lists", l);
        } catch (Exception ignored) { }
        History.write(libFile(), o.toString());
        MusicIndex.invalidate();
    }

    static synchronized List<Track> favorites() { loadLib(); return new ArrayList<>(favs); }

    static synchronized boolean isFav(Track t) {
        loadLib();
        if (t == null) return false;
        for (Track x : favs) if (x.key().equals(t.key())) return true;
        return false;
    }

    static synchronized boolean toggleFav(Track t) {
        loadLib();
        for (int i = 0; i < favs.size(); i++) if (favs.get(i).key().equals(t.key())) { favs.remove(i); saveLib(); return false; }
        favs.add(0, t);
        saveLib();
        return true;
    }

    static synchronized List<Playlist> playlists() { loadLib(); return new ArrayList<>(lists); }

    static synchronized void addPlaylist(String name, String source, List<Track> tracks) {
        loadLib();
        for (int i = lists.size() - 1; i >= 0; i--) if (source != null && !source.isEmpty() && source.equals(lists.get(i).source)) lists.remove(i);
        Playlist p = new Playlist();
        p.name = name; p.source = source == null ? "" : source;
        p.tracks.addAll(tracks);
        lists.add(0, p);
        saveLib();
    }

    static synchronized void removePlaylist(Playlist p) { loadLib(); lists.remove(p); saveLib(); }

    // ---------------- চালানো, নামানো ----------------

    static void play(Activity a, List<Track> list, int at) {
        if (list == null || list.isEmpty()) return;
        PlayerService.play(a, list, at);
        NowPlayingActivity.open(a);
    }

    /** নামানোর পাতা খোলা (সেখানে MP3 বা ভিডিওর মান বাছা যায়) */
    static void download(Activity a, Track t) {
        if (t.isLocal()) return;
        if (!t.needsLookup()) { a.startActivity(new Intent(a, AddActivity.class).putExtra("url", t.url)); return; }
        Ui.toast(a, T.s("mu_finding"));
        new Thread(() -> {
            try {
                lookup(t);
                a.runOnUiThread(() -> a.startActivity(new Intent(a, AddActivity.class).putExtra("url", t.url)));
            } catch (Throwable e) {
                a.runOnUiThread(() -> Ui.toast(a, T.s("mu_not_found")));
            }
        }, "music-dl").start();
    }

    /** YouTube-এর পাতা থেকে "পেছনে চালান": ভিডিওর লিংক দিয়ে প্লেয়ার চালু */
    static void playLink(Activity a, String url, String title) {
        ArrayList<Track> l = new ArrayList<>();
        l.add(linkTrack(url, title));
        play(a, l, 0);
    }

    /** একটা লিংক থেকে গান (YouTube হলে নাম ছাড়াও ছবি বসে) */
    static Track linkTrack(String url, String title) {
        Track t = new Track();
        String id = ytId(url);
        t.id = id == null ? "" : id;
        t.url = id != null ? "https://www.youtube.com/watch?v=" + id : url;
        t.title = title == null ? "" : title.replaceAll(" - YouTube( Music)?$", "");
        t.thumb = id != null ? "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg" : "";
        return t;
    }

    static final Pattern YT_ID = Pattern.compile("(?:v=|youtu\\.be/|/shorts/|/live/|/embed/)([A-Za-z0-9_-]{11})");

    static String ytId(String url) {
        if (url == null) return null;
        String h = Sites.host(url);
        if (!(h.contains("youtube.com") || h.equals("youtu.be"))) return null;
        Matcher m = YT_ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    static String sub(Track t) {
        String s = t.artist == null ? "" : t.artist;
        if (t.dur > 0) s += (s.isEmpty() ? "" : " • ") + Fmt.dur(t.dur);
        return s;
    }

    static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    static Context app() { return Hub.app; }
}
