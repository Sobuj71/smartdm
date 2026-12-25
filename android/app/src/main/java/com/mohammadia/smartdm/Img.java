package com.mohammadia.smartdm;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ইন্টারনেট থেকে ছোট ছবি (গানের কভার, ভিডিওর থাম্বনেইল) এনে দেখানো, মনে রেখে */
final class Img {
    static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    static final ExecutorService pool = Executors.newFixedThreadPool(4);
    static final Handler h = new Handler(Looper.getMainLooper());

    interface Got { void on(Bitmap b); }

    static void load(ImageView iv, String url) {
        iv.setTag(url);
        if (url == null || url.isEmpty()) { iv.setImageDrawable(null); return; }
        Bitmap c = cache.get(url);
        if (c != null) { iv.setImageBitmap(c); return; }
        iv.setImageDrawable(null);
        get(url, b -> { if (url.equals(iv.getTag())) iv.setImageBitmap(b); });
    }

    /** ছবি এলে মূল থ্রেডে জানায় */
    static void get(String url, Got g) {
        if (url == null || url.isEmpty()) return;
        Bitmap c = cache.get(url);
        if (c != null) { g.on(c); return; }
        pool.execute(() -> {
            Bitmap b = fetch(url);
            if (b != null) h.post(() -> g.on(b));
        });
    }

    static Bitmap fetch(String url) {
        Bitmap c = cache.get(url);
        if (c != null) return c;
        if (url.startsWith(LocalMeta.EMBED)) {   // ফোনের গানের ফাইলের ভেতরের কভার
            Bitmap b = LocalMeta.picture(url.substring(LocalMeta.EMBED.length()));
            if (b != null) cache.put(url, b);
            return b;
        }
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) SmartDM");
            try (InputStream in = con.getInputStream()) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) cache.put(url, b);
                return b;
            }
        } catch (Exception e) {
            return null;
        } finally { if (con != null) con.disconnect(); }
    }

    /** কোণ গোল করা ছবির ঘর */
    static ImageView round(android.content.Context c, float radiusDp) {
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Pal.card2, radiusDp));
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(radiusDp)); }
        });
        iv.setClipToOutline(true);
        return iv;
    }

    /** ছবির গড় রং (প্লেয়ারের পেছনের রঙের জন্য) */
    static int average(Bitmap b, int fallback) {
        try {
            Bitmap one = Bitmap.createScaledBitmap(b, 1, 1, true);
            int c = one.getPixel(0, 0);
            return 0xFF000000 | (c & 0xFFFFFF);
        } catch (Exception e) { return fallback; }
    }
}
