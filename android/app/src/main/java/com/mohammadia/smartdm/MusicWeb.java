package com.mohammadia.smartdm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

/** YouTube Music-এর ওয়েবসাইট যেভাবে খোঁজে: গান, ভিডিও, লেখার সময়ের পরামর্শ আর "একই রকম গান"। কোনো অ্যাকাউন্ট লাগে না। */
final class MusicWeb {
    static final String VIDEOS = "EgWKAQIQAWoKEAkQChAFEAMQBA==";

    static JSONObject call(String endpoint, JSONObject body) throws Exception {
        body.put("context", new JSONObject().put("client", new JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", Music.YTM_VER)
                .put("hl", "en").put("gl", "BD")));
        HttpURLConnection c = (HttpURLConnection) new URL("https://music.youtube.com/youtubei/v1/" + endpoint + "?prettyPrint=false").openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        c.setRequestProperty("Origin", "https://music.youtube.com");
        c.setRequestProperty("Referer", "https://music.youtube.com/");
        c.setRequestProperty("X-YouTube-Client-Name", "67");
        c.setRequestProperty("X-YouTube-Client-Version", Music.YTM_VER);
        try {
            try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes("UTF-8")); }
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                return new JSONObject(o.toString("UTF-8"));
            }
        } finally { c.disconnect(); }
    }

    static ArrayList<Music.Track> search(String q, String params) throws Exception {
        JSONObject res = call("search", new JSONObject().put("query", q).put("params", params));
        ArrayList<JSONObject> items = new ArrayList<>();
        Music.collect(res, "musicResponsiveListItemRenderer", items, 0);
        ArrayList<Music.Track> out = new ArrayList<>();
        for (JSONObject r : items) {
            Music.Track t = Music.fromRenderer(r);
            if (t != null && out.size() < 30) { t.video = VIDEOS.equals(params); out.add(t); }
        }
        return out;
    }

    static String text(JSONObject o, String key) {
        JSONObject t = o.optJSONObject(key);
        JSONArray rs = t == null ? null : t.optJSONArray("runs");
        if (rs == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < rs.length(); i++) b.append(rs.optJSONObject(i).optString("text", ""));
        return b.toString();
    }

    static ArrayList<String> suggest(String input) throws Exception {
        JSONObject res = call("music/get_search_suggestions", new JSONObject().put("input", input));
        ArrayList<JSONObject> items = new ArrayList<>();
        Music.collect(res, "searchSuggestionRenderer", items, 0);
        ArrayList<String> out = new ArrayList<>();
        for (JSONObject r : items) {
            String s = text(r, "suggestion");
            if (!s.isEmpty() && !out.contains(s) && out.size() < 8) out.add(s);
        }
        return out;
    }

    /** এই গানের সাথে মেলে এমন গান (YouTube Music-এর রেডিও তালিকা) */
    static ArrayList<Music.Track> radio(String videoId) throws Exception {
        JSONObject res = call("next", new JSONObject().put("videoId", videoId).put("playlistId", "RDAMVM" + videoId).put("isAudioOnly", true));
        ArrayList<JSONObject> items = new ArrayList<>();
        Music.collect(res, "playlistPanelVideoRenderer", items, 0);
        ArrayList<Music.Track> out = new ArrayList<>();
        for (JSONObject r : items) {
            String id = r.optString("videoId", "");
            if (id.length() != 11 || id.equals(videoId) || out.size() >= 24) continue;
            Music.Track t = new Music.Track();
            t.id = id;
            t.url = "https://www.youtube.com/watch?v=" + id;
            t.title = text(r, "title");
            t.artist = text(r, "longBylineText").split(" \u2022 ")[0].trim();
            java.util.regex.Matcher m = Music.DUR.matcher(text(r, "lengthText"));
            if (m.find()) {
                int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
                t.dur = m.group(3) != null ? a * 3600 + b * 60 + Integer.parseInt(m.group(3)) : a * 60 + b;
            }
            JSONObject th = r.optJSONObject("thumbnail");
            JSONArray ta = th == null ? null : th.optJSONArray("thumbnails");
            if (ta != null && ta.length() > 0) {
                String u = ta.optJSONObject(ta.length() - 1).optString("url", "");
                if (u.contains("googleusercontent.com")) u = u.replaceAll("=w\\d+-h\\d+", "=w400-h400");
                t.thumb = u;
            }
            if (t.thumb.isEmpty()) t.thumb = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            out.add(t);
        }
        android.util.Log.i(Music.TAG, "MUSIC radio n=" + out.size() + " id=" + videoId);
        return out;
    }
}
