package com.mohammadia.smartdm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** ব্রাউজারে কী খোলা হয়েছে আর কোন গান/ভিডিও শোনা হয়েছে, তার তালিকা (ফোনেই থাকে, সেটিংস থেকে বন্ধ করা যায়) */
final class History {
    static final int WEB = 0, PLAY = 1, MAX = 600;

    static final class Entry {
        String title, url, sub, thumb;
        long time;
        int kind;
        JSONObject json() {
            JSONObject o = new JSONObject();
            try { o.put("t", title).put("u", url).put("s", sub == null ? "" : sub).put("th", thumb == null ? "" : thumb).put("at", time).put("k", kind); } catch (Exception ignored) { }
            return o;
        }
        static Entry of(JSONObject o) {
            Entry e = new Entry();
            e.title = o.optString("t", ""); e.url = o.optString("u", ""); e.sub = o.optString("s", "");
            e.thumb = o.optString("th", ""); e.time = o.optLong("at", 0); e.kind = o.optInt("k", WEB);
            return e;
        }
    }

    private static ArrayList<Entry> list;

    static File file() { return new File(Hub.app.getFilesDir(), "history.json"); }

    static synchronized ArrayList<Entry> all() {
        if (list == null) {
            list = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(read(file()));
                for (int i = 0; i < a.length(); i++) list.add(Entry.of(a.getJSONObject(i)));
            } catch (Exception ignored) { }
        }
        return list;
    }

    /** নতুনটা সবার ওপরে; একই ঠিকানা আবার এলে পুরনোটা সরে যায় */
    static synchronized void add(int kind, String title, String url, String sub, String thumb) {
        if (!PrefsX.keepHistory() || url == null || url.isEmpty()) return;
        if (url.startsWith("https://smartdm.local") || url.startsWith("about:") || url.startsWith("data:")) return;
        ArrayList<Entry> l = all();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).kind == kind && url.equals(l.get(i).url)) l.remove(i);
        Entry e = new Entry();
        e.kind = kind; e.url = url; e.title = title == null || title.isEmpty() ? url : title; e.sub = sub; e.thumb = thumb;
        e.time = System.currentTimeMillis();
        l.add(0, e);
        while (l.size() > MAX) l.remove(l.size() - 1);
        save();
    }

    /** পাতার নাম পরে এলে শেষ লেখাটায় বসানো */
    static synchronized void title(String url, String title) {
        if (url == null || title == null || title.isEmpty()) return;
        for (Entry e : all()) if (e.kind == WEB && url.equals(e.url)) { if (!title.equals(e.title)) { e.title = title; save(); } return; }
    }

    static synchronized List<Entry> of(int kind, String q) {
        ArrayList<Entry> out = new ArrayList<>();
        String lq = q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT);
        for (Entry e : all()) {
            if (e.kind != kind) continue;
            if (!lq.isEmpty() && !(e.title + " " + e.url + " " + e.sub).toLowerCase(java.util.Locale.ROOT).contains(lq)) continue;
            out.add(e);
        }
        return out;
    }

    static synchronized void remove(Entry e) { all().remove(e); save(); }

    static synchronized void clear(int kind) {
        ArrayList<Entry> l = all();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).kind == kind) l.remove(i);
        save();
    }

    static synchronized void save() {
        JSONArray a = new JSONArray();
        for (Entry e : all()) a.put(e.json());
        write(file(), a.toString());
    }

    static String read(File f) {
        if (!f.exists()) return "[]";
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) { int r = in.read(b, n, b.length - n); if (r < 0) break; n += r; }
            return new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (Exception e) { return "[]"; }
    }

    static void write(File f, String s) {
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream o = new FileOutputStream(tmp)) { o.write(s.getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { return; }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }
}
