package com.mohammadia.smartdm;

import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** শেষ হওয়া ফাইল ফোনের Download/SmartDM ফোল্ডারে রাখে আর খোলে। */
public final class Store {
    public static final String FOLDER = "SmartDM";

    public static File tempDir(Context c) {
        File d = c.getExternalFilesDir("partial");
        if (d == null) d = new File(c.getFilesDir(), "partial");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String mimeOf(String name, String given) {
        if (given != null && !given.isEmpty() && !given.startsWith("application/octet-stream") && !given.startsWith("text/html")) {
            int i = given.indexOf(';');
            return i > 0 ? given.substring(0, i).trim() : given.trim();
        }
        String ext = "";
        int i = name == null ? -1 : name.lastIndexOf('.');
        if (i > 0) ext = name.substring(i + 1).toLowerCase(Locale.ROOT);
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m != null ? m : "application/octet-stream";
    }

    /** ফাইলের নামে যেসব অক্ষর চলে না সেগুলো বাদ দেয় */
    public static String clean(String n) {
        if (n == null) n = "";
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.isEmpty()) n = "download";
        if (n.length() > 150) {
            int dot = n.lastIndexOf('.');
            String ext = dot > 0 && n.length() - dot <= 8 ? n.substring(dot) : "";
            n = n.substring(0, 150 - ext.length()) + ext;
        }
        return n;
    }

    /** ডাউনলোডের জন্য বাছা ফোল্ডারে রাখে; সেখানে লেখা না গেলে Download/SmartDM-এ (ফাইল হারায় না) */
    static String publish(Context c, File src, Item it) throws IOException {
        if (it.saveDir != null && !it.saveDir.isEmpty()) {
            try {
                return SaveDir.write(c, it.saveDir, src, clean(it.name), mimeOf(it.name, it.mime));
            } catch (Exception e) {
                if (!src.exists()) throw new IOException(e.getMessage());
                android.util.Log.w("SmartDM", "SAVEDIR failed, using default: " + e);
                it.saveDir = "";
            }
        }
        return publish(c, src, it.name, it.mime);
    }

    /** temp ফাইলটা Download/SmartDM-এ সরায়, আর খোলার জন্য content:// ঠিকানা ফেরত দেয়। */
    public static String publish(Context c, File src, String name, String mime) throws IOException {
        return publish(c, src, name, mime, "");
    }

    /** sub: Download/SmartDM-এর ভেতরের ফোল্ডার (আগেই নিরাপদ করা) */
    static String publish(Context c, File src, String name, String mime, String sub) throws IOException {
        name = clean(name);
        mime = mimeOf(name, mime);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + (sub.isEmpty() ? "" : "/" + sub));
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("MediaStore insert failed");
            try (InputStream in = new FileInputStream(src); OutputStream out = cr.openOutputStream(uri)) {
                if (out == null) throw new IOException("no output stream");
                copy(in, out);
            } catch (IOException e) {
                cr.delete(uri, null, null);
                throw e;
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, v, null, null);
            src.delete();
            return uri.toString();
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER + (sub.isEmpty() ? "" : "/" + sub));
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        File dst = unique(dir, name);
        if (!src.renameTo(dst)) {
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) { copy(in, out); }
            src.delete();
        }
        final String[] got = {null};
        final CountDownLatch latch = new CountDownLatch(1);
        MediaScannerConnection.scanFile(c, new String[]{dst.getAbsolutePath()}, new String[]{mime}, (p, u) -> {
            if (u != null) got[0] = u.toString();
            latch.countDown();
        });
        try { latch.await(10, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return got[0] != null ? got[0] : Uri.fromFile(dst).toString();
    }

    static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            f = new File(dir, base + " (" + i + ")" + ext);
            if (!f.exists()) return f;
        }
        return new File(dir, base + " " + System.currentTimeMillis() + ext);
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[256 * 1024];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
        out.flush();
    }

    public static Intent openIntent(Item it) {
        if (it.finalUri == null) return null;
        Uri u = Uri.parse(it.finalUri);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(u, mimeOf(it.name, it.mime));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return Intent.createChooser(i, it.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** অন্য অ্যাপে পাঠানো; পাঠানো না গেলে (পুরনো file:// ঠিকানা) null */
    static Intent shareIntent(Item it) {
        if (it.finalUri == null || !it.finalUri.startsWith("content:")) return null;
        Uri u = Uri.parse(it.finalUri);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mimeOf(it.name, it.mime));
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.setClipData(android.content.ClipData.newRawUri(it.name, u));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(i, it.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    /** বাছা ফোল্ডারে রাখা ফাইলের জন্য সেই ফোল্ডার, নাহলে ফোনের Downloads */
    static Intent folderIntent(Item it) {
        if (it == null || it.saveDir == null || it.saveDir.isEmpty()) return folderIntent();
        Uri t = Uri.parse(it.saveDir);
        Uri dir = android.provider.DocumentsContract.buildDocumentUriUsingTree(t, android.provider.DocumentsContract.getTreeDocumentId(t));
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(dir, android.provider.DocumentsContract.Document.MIME_TYPE_DIR);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static Intent folderIntent() {
        Intent i = new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** ফাইলটা ফোন থেকে মুছে দেয় (শুধু SmartDM-এর নিজের রাখা ফাইল) */
    public static void deleteFinal(Context c, Item it) {
        // কয়েক ফাইলের টরেন্ট: সবগুলো মোছা
        if (it.kind == Item.KIND_TORRENT && it.format != null && it.format.startsWith("uris:")) {
            for (String one : it.format.substring(5).split("\n")) if (!one.isEmpty() && !one.equals(it.finalUri)) {
                Item x = new Item();
                x.finalUri = one;
                deleteFinal(c, x);
            }
        }
        if (it.finalUri == null) return;
        try {
            Uri u = Uri.parse(it.finalUri);
            if ("file".equals(u.getScheme())) { new File(u.getPath()).delete(); return; }
            // তালিকায় ফেরানো ফাইল (Restore.java) ফোল্ডার-অনুমতির ঠিকানায় থাকে, সেটা অন্যভাবে মোছে
            if (android.provider.DocumentsContract.isDocumentUri(c, u)) { android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), u); return; }
            c.getContentResolver().delete(u, null, null);
        } catch (Exception ignored) { }
    }

    public static void deleteTemp(Item it) {
        if (it.tempPath == null) return;
        File f = new File(it.tempPath);
        rm(f);
    }

    static void rm(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) rm(k);
        }
        f.delete();
    }
}
