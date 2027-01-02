package com.mohammadia.smartdm;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** শেয়ারের আগের দেওয়া-নেওয়া আর মেসেজ (এই ফোনেই থাকে), আর আগে যেসব যন্ত্রে পাঠানো হয়েছে */
final class ShareLog {
    private static final int MAX = 300;
    private static JSONArray list;
    static volatile int version;

    private static File file(Context c) { return new File(c.getFilesDir(), "share-history.json"); }

    private static JSONArray load(Context c) {
        if (list != null) return list;
        list = new JSONArray();
        try (java.io.FileInputStream in = new java.io.FileInputStream(file(c))) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            Store.copy(in, b);
            list = new JSONArray(new String(b.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        return list;
    }

    private static void save(Context c) {
        File tmp = new File(c.getFilesDir(), "share-history.tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(list.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE history " + e);
            return;
        }
        tmp.renameTo(file(c));
    }

    static synchronized void add(Context c, boolean in, String peer, String name, long size, String uri, String text, boolean ok) {
        try {
            JSONArray a = load(c);
            a.put(new JSONObject().put("t", System.currentTimeMillis()).put("in", in).put("peer", peer == null ? "" : peer)
                    .put("name", name).put("size", size).put("uri", uri).put("text", text).put("ok", ok));
            while (a.length() > MAX) a.remove(0);
            save(c);
            version++;
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE history " + e);
        }
    }

    /** পুরনো থেকে নতুন */
    static synchronized ArrayList<JSONObject> all(Context c) {
        JSONArray a = load(c);
        ArrayList<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) out.add(a.optJSONObject(i));
        return out;
    }

    static synchronized void clear(Context c) {
        list = new JSONArray();
        save(c);
        version++;
    }

    // ---------- আগের যন্ত্র ----------

    static final class Dev {
        final String name, addr, code;
        Dev(String name, String addr, String code) { this.name = name; this.addr = addr; this.code = code; }
    }

    static synchronized ArrayList<Dev> devices() {
        ArrayList<Dev> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(PrefsX.sp().getString("share_devs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Dev(o.getString("name"), o.getString("addr"), o.getString("code")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void store(ArrayList<Dev> l) {
        JSONArray a = new JSONArray();
        try {
            for (Dev d : l) a.put(new JSONObject().put("name", d.name).put("addr", d.addr).put("code", d.code));
        } catch (Exception ignored) { }
        PrefsX.sp().edit().putString("share_devs", a.toString()).apply();
    }

    static synchronized void remember(String name, String addr, String code) {
        if (name == null || name.isEmpty()) return;
        ArrayList<Dev> l = devices();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).name.equals(name)) l.remove(i);
        l.add(0, new Dev(name, addr, code));
        while (l.size() > 10) l.remove(l.size() - 1);
        store(l);
    }

    static synchronized void forget(String name) {
        ArrayList<Dev> l = devices();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).name.equals(name)) l.remove(i);
        store(l);
    }

    private ShareLog() { }
}
