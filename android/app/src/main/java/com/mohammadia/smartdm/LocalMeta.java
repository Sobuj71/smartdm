package com.mohammadia.smartdm;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** ফোনে নামানো গানের ভেতরের তথ্য: নাম, শিল্পী, অ্যালবাম, দৈর্ঘ্য আর কভার ছবি (ফাইলে থাকলে)। একবার পড়ে মনে রাখে। */
final class LocalMeta {
    static final String EMBED = "embed:";
    static JSONObject cache;

    static synchronized JSONObject cache() {
        if (cache != null) return cache;
        try {
            File f = file();
            cache = f.exists() ? new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)) : new JSONObject();
        } catch (Exception e) { cache = new JSONObject(); }
        return cache;
    }

    static File file() { return new File(Music.app().getFilesDir(), "local_meta.json"); }

    static synchronized void save() {
        try { java.nio.file.Files.write(file().toPath(), cache().toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
    }

    /** আগে পড়া তথ্য থাকলে গানে বসানো; ফাইলটা আগে না পড়া হলে false */
    static boolean apply(Music.Track t) {
        JSONObject o = cache().optJSONObject(t.local);
        if (o == null) return false;
        String ti = o.optString("t", "");
        if (!ti.isEmpty()) t.title = ti;
        t.artist = o.optString("a", t.artist);
        t.album = o.optString("al", "");
        if (o.optInt("d", 0) > 0) t.dur = o.optInt("d", 0);
        if (o.optBoolean("pic", false)) t.thumb = EMBED + t.local;
        return true;
    }

    /** না পড়া ফাইলগুলো পেছনে পড়ে নেওয়া, শেষ হলে done মূল থ্রেডে */
    static void scan(List<Music.Track> list, Runnable done) {
        new Thread(() -> {
            boolean changed = false;
            for (Music.Track t : list) {
                if (!t.isLocal() || cache().has(t.local)) continue;
                read(t);
                changed = true;
            }
            if (changed) { save(); Img.h.post(done); }
        }, "local-meta").start();
    }

    static void read(Music.Track t) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        JSONObject o = new JSONObject();
        try {
            r.setDataSource(Music.app(), Uri.parse(t.local));
            put(o, "t", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
            String ar = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (ar == null || ar.trim().isEmpty()) ar = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
            put(o, "a", ar);
            put(o, "al", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM));
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) o.put("d", (int) (Long.parseLong(d) / 1000));
            o.put("pic", r.getEmbeddedPicture() != null);
        } catch (Exception ignored) {
        } finally { try { r.release(); } catch (Exception ignored) { } }
        synchronized (LocalMeta.class) { try { cache().put(t.local, o); } catch (Exception ignored) { } }
    }

    static void put(JSONObject o, String k, String v) {
        try { if (v != null && !v.trim().isEmpty()) o.put(k, v.trim()); } catch (Exception ignored) { }
    }

    /** ফাইলের ভেতরের কভার ছবি (Img "embed:" ঠিকানার জন্য) */
    static Bitmap picture(String uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(Music.app(), Uri.parse(uri));
            byte[] b = r.getEmbeddedPicture();
            if (b == null) return null;
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, op);
            int s = 1;
            while (op.outWidth / s > 800) s *= 2;
            op = new BitmapFactory.Options();
            op.inSampleSize = s;
            return BitmapFactory.decodeByteArray(b, 0, b.length, op);
        } catch (Exception e) { return null; }
        finally { try { r.release(); } catch (Exception ignored) { } }
    }
}
