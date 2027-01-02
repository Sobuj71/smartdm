package com.mohammadia.smartdm;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Size;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * ফোনের ছবি, ভিডিও, গান, অ্যাপ আর SmartDM-এর ফাইলের তালিকা: বাছার পাতা আর যুক্ত পিসি দুজনেই এখান থেকে পড়ে।
 * বাইরে থেকে শুধু ধরন আর id আসে, কখনো ফাইলের পথ নয়।
 */
final class Media {
    static final String FILES = "files", VIDEOS = "videos", APPS = "apps", PHOTOS = "photos", MUSIC = "music", DOCS = "docs";
    /** ডকুমেন্ট হিসেবে যেগুলো দেখানো হয় */
    private static final String[] DOC_TYPES = {"pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "rtf", "csv", "epub", "zip", "rar", "7z", "apk"};
    static final int LIMIT = 5000;

    static final class Entry {
        final String id, name;
        final long size;
        Uri uri;
        File file;
        File[] splits;   // কয়েক টুকরোয় বসানো অ্যাপ: সব টুকরো
        Entry(String id, String name, long size) { this.id = id; this.name = name; this.size = size; }
        String key() { return uri != null ? uri.toString() : file.getPath(); }
    }

    /** এই ধরনটা পড়তে যে অনুমতি লাগে; লাগে না হলে ফাঁকা */
    static String[] permissions(String kind) {
        // Android 11 থেকে ডকুমেন্টের জন্য আলাদা "সব ফাইল" অনুমতি, সেটিংসে গিয়ে দিতে হয়
        if (kind.equals(DOCS) && Build.VERSION.SDK_INT >= 30) return new String[0];
        if (Build.VERSION.SDK_INT < 23 || kind.equals(FILES) || kind.equals(APPS)) return new String[0];
        if (Build.VERSION.SDK_INT < 33) return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
        if (kind.equals(MUSIC)) return new String[]{Manifest.permission.READ_MEDIA_AUDIO};
        String p = kind.equals(VIDEOS) ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_IMAGES;
        // Android 14-এ "কয়েকটা বাছা ছবি" দিলেও চলে
        return Build.VERSION.SDK_INT >= 34 ? new String[]{p, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"} : new String[]{p};
    }

    static boolean allowed(Context c, String kind) {
        if (kind.equals(DOCS) && Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        String[] p = permissions(kind);
        if (p.length == 0) return true;
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) return true;   // "সব ফাইল" অনুমতিতেই চলে
        for (String x : p) if (c.checkSelfPermission(x) == PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }

    private static Uri collection(String kind) {
        if (kind.equals(PHOTOS)) return MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        if (kind.equals(VIDEOS)) return MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        if (kind.equals(MUSIC)) return MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        return null;
    }

    static List<Entry> list(Context c, String kind) {
        if (kind.equals(APPS)) return apps(c);
        if (kind.equals(FILES)) return downloads(c);
        if (kind.equals(DOCS)) return docs(c);
        ArrayList<Entry> out = new ArrayList<>();
        Uri col = collection(kind);
        if (col == null || !allowed(c, kind)) return out;
        try (Cursor q = c.getContentResolver().query(col, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE},
                null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (q != null && q.moveToNext() && out.size() < LIMIT) {
                long id = q.getLong(0), size = q.getLong(2);
                String name = q.getString(1);
                if (size <= 0) continue;
                Entry e = new Entry(String.valueOf(id), name == null ? kind + "-" + id : name, size);
                e.uri = ContentUris.withAppendedId(col, id);
                out.add(e);
            }
        } catch (Exception e) {
            Log.w("SmartDM", "MEDIA list " + kind + " " + e);
        }
        return out;
    }

    /** ফোনের ডকুমেন্ট (অনুমতি থাকলে): নতুনটা আগে */
    private static List<Entry> docs(Context c) {
        ArrayList<Entry> out = new ArrayList<>();
        if (!allowed(c, DOCS)) return out;
        Uri col = MediaStore.Files.getContentUri("external");
        StringBuilder where = new StringBuilder();
        String[] args = new String[DOC_TYPES.length];
        for (int i = 0; i < DOC_TYPES.length; i++) {
            where.append(i == 0 ? "" : " OR ").append(MediaStore.MediaColumns.DISPLAY_NAME).append(" LIKE ?");
            args[i] = "%." + DOC_TYPES[i];
        }
        try (Cursor q = c.getContentResolver().query(col, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE},
                where.toString(), args, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (q != null && q.moveToNext() && out.size() < LIMIT) {
                long id = q.getLong(0), size = q.getLong(2);
                if (size <= 0 || q.getString(1) == null) continue;
                Entry e = new Entry(String.valueOf(id), q.getString(1), size);
                e.uri = ContentUris.withAppendedId(col, id);
                out.add(e);
            }
        } catch (Exception e) {
            Log.w("SmartDM", "MEDIA list docs " + e);
        }
        return out;
    }

    /** বসানো অ্যাপ। কয়েক টুকরোয় (split) বসানো অ্যাপের সব টুকরো একটা .apks ফাইলে যায়। */
    private static List<Entry> apps(Context c) {
        ArrayList<Entry> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> all = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(all, new ResolveInfo.DisplayNameComparator(pm));
        HashSet<String> seen = new HashSet<>();
        for (ResolveInfo r : all) {
            ApplicationInfo ai = r.activityInfo.applicationInfo;
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 || !seen.add(ai.packageName)) continue;
            File f = new File(ai.sourceDir);
            if (!f.canRead()) continue;
            boolean split = ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0;
            long size = f.length();
            File[] parts = null;
            if (split) {
                parts = new File[ai.splitSourceDirs.length + 1];
                parts[0] = f;
                for (int i = 0; i < ai.splitSourceDirs.length; i++) {
                    parts[i + 1] = new File(ai.splitSourceDirs[i]);
                    size += parts[i + 1].length();
                }
            }
            Entry e = new Entry(ai.packageName, ai.loadLabel(pm) + (split ? ".apks" : ".apk"), size);
            e.file = f;
            e.splits = parts;
            out.add(e);
        }
        return out;
    }

    /** টুকরোগুলো চাপ না দিয়ে (APK আগেই চাপা) একটা zip-এ */
    static File bundle(Context c, File[] parts) throws IOException {
        long need = 50L * 1048576;
        for (File p : parts) need += p.length();
        File tmp = new File(Store.tempDir(c), "apks-" + System.nanoTime() + ".part");
        if (tmp.getParentFile().getUsableSpace() < need) throw new IOException("disk full");
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(tmp))) {
            z.setLevel(Deflater.NO_COMPRESSION);
            for (File p : parts) {
                z.putNextEntry(new ZipEntry(p.getName()));
                try (InputStream in = new FileInputStream(p)) { Store.copy(in, z); }
                z.closeEntry();
            }
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        return tmp;
    }

    /** SmartDM-এ নামানো বা নেওয়া ফাইল (গোপন ফোল্ডার বাদ) */
    private static List<Entry> downloads(Context c) {
        ArrayList<Entry> out = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE || it.finalUri == null || !it.finalUri.startsWith("content:") || Vault.has(it)) continue;
            Entry e = new Entry(String.valueOf(it.id), it.name, Math.max(it.total, it.done));
            e.uri = Uri.parse(it.finalUri);
            out.add(e);
        }
        return out;
    }

    static Entry find(Context c, String kind, String id) {
        for (Entry e : list(c, kind)) if (e.id.equals(id)) return e;
        return null;
    }

    /** ফাইলের আসল আকার আর পড়ার পথ */
    static final class Source {
        final InputStream in;
        final long size;
        Source(InputStream in, long size) { this.in = in; this.size = size; }
    }

    static Source open(Context c, Entry e) throws IOException {
        if (e.splits != null) {
            File tmp = bundle(c, e.splits);
            Source s = new Source(new FileInputStream(tmp), tmp.length());
            tmp.delete();   // খোলা থাকা অবস্থায় পড়া যায়, পড়া শেষে জায়গা নিজে ফাঁকা হয়
            return s;
        }
        if (e.file != null) return new Source(new FileInputStream(e.file), e.file.length());
        AssetFileDescriptor f = c.getContentResolver().openAssetFileDescriptor(e.uri, "r");
        if (f == null) throw new IOException("gone");
        long size = f.getLength() >= 0 ? f.getLength() : e.size;
        return new Source(f.createInputStream(), size);
    }

    /** ছোট ছবি; না পেলে null। UI থ্রেডে ডাকা যাবে না। */
    static Bitmap thumb(Context c, String kind, Entry e, int px) {
        try {
            if (kind.equals(APPS)) return draw(c.getPackageManager().getApplicationIcon(e.id), px);
            String mime = e.uri == null ? "" : Store.mimeOf(e.name, null);
            boolean media = kind.equals(PHOTOS) || kind.equals(VIDEOS) || kind.equals(MUSIC) || mime.startsWith("image/") || mime.startsWith("video/");
            if (!media || e.uri == null) return null;
            if (Build.VERSION.SDK_INT >= 29) return c.getContentResolver().loadThumbnail(e.uri, new Size(px, px), null);
            long id = ContentUris.parseId(e.uri);
            if (kind.equals(PHOTOS)) return MediaStore.Images.Thumbnails.getThumbnail(c.getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
            if (kind.equals(VIDEOS)) return MediaStore.Video.Thumbnails.getThumbnail(c.getContentResolver(), id, MediaStore.Video.Thumbnails.MINI_KIND, null);
        } catch (Throwable t) {
            // ছবি না পেলে ধরনের আইকন দেখায়
        }
        return null;
    }

    private static Bitmap draw(Drawable d, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, px, px);
        d.draw(new Canvas(b));
        return b;
    }

    static Share.Xfer xfer(Context c, Entry e) {
        return e.file != null ? Share.item(e.file, e.name) : Share.item(c, e.uri, e.name);
    }

    private Media() { }
}
