package com.mohammadia.smartdm;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * প্রতিটা ডাউনলোডের ছোট ছবি (পিসি ভার্সনের মতো):
 * ভিডিওর একটা দৃশ্য, ছবির নিজের ছোট রূপ, গানের কভার, PDF-এর প্রথম পাতা, APK-এর আইকন।
 * ভিডিও সাইটের ডাউনলোডে সাইটের থাম্বনেইল শুরু থেকেই দেখা যায়। কিছু না পাওয়া গেলে ThumbView ধরন অনুযায়ী আইকন দেখায়।
 * একবার বানানো ছবি অ্যাপের ভেতরে রাখা হয়, তাই পরে আবার বানাতে হয় না। গোপন ফোল্ডারের ফাইলের ছবি রাখা হয় না।
 */
final class Thumbs {
    static final int MAX = 480;
    private static final LruCache<Long, Bitmap> mem = new LruCache<Long, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(Long k, Bitmap v) { return v.getByteCount(); }
    };
    private static final HashSet<Long> busy = new HashSet<>();
    private static final HashSet<Long> partial = new HashSet<>();   // অর্ধেক ফাইল থেকে বানানো ছবি, শেষ হলে আবার বানানো হবে
    private static final HashMap<Long, long[]> tried = new HashMap<>();   // {কখন, অবস্থা}
    private static final ExecutorService pool = Executors.newSingleThreadExecutor();
    private static final Pattern YT = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})");

    static File file(Context c, long id) { File d = new File(c.getFilesDir(), "thumbs"); d.mkdirs(); return new File(d, id + ".jpg"); }

    /** এখনই যা আছে তা দেয় (না থাকলে null) আর দরকার হলে পেছনে বানাতে শুরু করে। মূল থ্রেড থেকে ডাকা যায়। */
    static Bitmap of(Item it) {
        Context c = Hub.app;
        if (c == null || it == null || it.id <= 0 || Vault.has(it)) return null;
        Bitmap b = mem.get(it.id);
        boolean done = it.status == Item.DONE;
        synchronized (busy) {
            if (busy.contains(it.id)) return b;
            long[] t = tried.get(it.id);
            // পাওয়া গেছে: আর কিছু নয়। না পাওয়া গেলে অবস্থা বদলালে, আর নামার সময় ১০ সেকেন্ড পরপর আবার চেষ্টা
            boolean stale = done && partial.contains(it.id);
            if (b != null && !stale) return b;
            long now = System.currentTimeMillis();
            if (t != null && t[1] == it.status && (done || now - t[0] < 10_000)) return b;
            tried.put(it.id, new long[]{now, it.status});
            busy.add(it.id);
        }
        pool.execute(() -> {
            try { load(c, it); } catch (Throwable ignored) { }
            synchronized (busy) { busy.remove(it.id); }
        });
        return b;
    }

    /** পেছনের থ্রেডে ছবি বানানো (নোটিফিকেশনের জন্যও) */
    static Bitmap load(Context c, Item it) {
        if (Vault.has(it)) return null;
        Bitmap old = mem.get(it.id);
        boolean redo;
        synchronized (busy) { redo = it.status == Item.DONE && partial.contains(it.id); }
        if (old != null && !redo) return old;
        Bitmap b = null;
        boolean half = false;
        File f = file(c, it.id);
        if (f.isFile()) b = BitmapFactory.decodeFile(f.getAbsolutePath());
        boolean keep = false;
        if (b == null) {
            int type = ListFilter.typeOf(it);
            boolean done = it.status == Item.DONE && it.finalUri != null;
            // গানের আসল কভার ফাইলের ভেতরে থাকে; ভিডিওর জন্য সাইটের থাম্বনেইল আগে
            if (done && type == 2) b = fromFile(c, it, type);
            if (b == null) b = fromWeb(it);
            if (b == null && done && type != 2) b = fromFile(c, it, type);
            keep = b != null;
            if (b == null && !done) { b = fromPartial(it, type); half = b != null; }   // অর্ধেক নামা ভিডিও থেকে; শুধু মেমরিতে
        }
        if (b == null) return old;
        b = shrink(b);
        if (keep) {
            try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 82, o); } catch (Exception ignored) { }
        }
        synchronized (busy) {
            if (half) partial.add(it.id); else partial.remove(it.id);
            if (!Vault.has(it)) mem.put(it.id, b);
        }
        android.util.Log.i("SmartDM", "THUMB id=" + it.id + " " + b.getWidth() + "x" + b.getHeight() + " status=" + it.status + " name=" + it.name);
        return b;
    }

    /** ফাইল মুছলে, আবার নামালে বা গোপন করলে ছবিও সরে যায় */
    static void drop(long id) {
        Context c = Hub.app;
        synchronized (busy) { mem.remove(id); tried.remove(id); partial.remove(id); }
        if (c != null) file(c, id).delete();
    }

    static String webUrl(Item it) {
        if (it.thumbUrl != null && it.thumbUrl.startsWith("http")) return it.thumbUrl;
        if (it.kind != Item.KIND_VIDEO || it.url == null) return null;
        Matcher m = YT.matcher(it.url);
        return m.find() ? "https://i.ytimg.com/vi/" + m.group(1) + "/mqdefault.jpg" : null;
    }

    private static Bitmap fromWeb(Item it) {
        String u = webUrl(it);
        return u == null ? null : AddActivity.loadThumb(u);
    }

    private static Bitmap fromFile(Context c, Item it, int type) {
        Uri u = Uri.parse(it.finalUri);
        try {
            if (type == 1 || type == 2) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(c, u);
                    return type == 2 ? cover(r) : frame(r);
                } finally { r.release(); }
            }
            if (type == 5) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= MAX) s *= 2;
                o.inJustDecodeBounds = false;
                o.inSampleSize = s;
                try (InputStream in = c.getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(in, null, o); }
            }
            String n = it.name.toLowerCase(java.util.Locale.ROOT);
            if (n.endsWith(".pdf")) {
                try (ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(u, "r"); PdfRenderer pdf = new PdfRenderer(fd); PdfRenderer.Page p = pdf.openPage(0)) {
                    Bitmap b = Bitmap.createBitmap(MAX, Math.max(1, Math.min(MAX * 2, MAX * p.getHeight() / Math.max(1, p.getWidth()))), Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return b;
                }
            }
            if (n.endsWith(".apk")) {
                try (ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(u, "r")) {
                    PackageManager pm = c.getPackageManager();
                    String path = "/proc/self/fd/" + fd.getFd();
                    PackageInfo pi = pm.getPackageArchiveInfo(path, 0);
                    if (pi == null || pi.applicationInfo == null) return null;
                    ApplicationInfo ai = pi.applicationInfo;
                    ai.sourceDir = path;
                    ai.publicSourceDir = path;
                    Drawable d = ai.loadIcon(pm);
                    Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(b);
                    d.setBounds(0, 0, 192, 192);
                    d.draw(cv);
                    return b;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private static Bitmap fromPartial(Item it, int type) {
        if (it.kind != Item.KIND_FILE || (type != 1 && type != 2) || it.tempPath == null) return null;
        synchronized (it) {   // শুরুর অংশ অন্তত ১.৫ MB নেমেছে কিনা
            if (it.segs.isEmpty() || it.segs.get(0).start != 0 || it.segs.get(0).pos < 1536 * 1024) return null;
        }
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(it.tempPath);
            return type == 2 ? cover(r) : r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (Throwable e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    private static Bitmap cover(MediaMetadataRetriever r) {
        byte[] a = r.getEmbeddedPicture();
        if (a == null) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(a, 0, a.length, o);
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= MAX) s *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = s;
        return BitmapFactory.decodeByteArray(a, 0, a.length, o);
    }

    /** ভিডিওর ১০% জায়গার (সর্বোচ্চ ৫ সেকেন্ড) একটা দৃশ্য */
    private static Bitmap frame(MediaMetadataRetriever r) {
        long ms = 0;
        try { ms = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)); } catch (Exception ignored) { }
        Bitmap b = r.getFrameAtTime(Math.min(5000, ms / 10) * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        return b != null ? b : r.getFrameAtTime();
    }

    private static Bitmap shrink(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        if (Math.max(w, h) <= MAX) return b;
        float k = MAX / (float) Math.max(w, h);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    private Thumbs() { }
}
