package com.mohammadia.smartdm;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** নামানো শেষ হওয়া .zip পাশের নতুন ফোল্ডারে নিজে খোলা */
final class ZipOpen {
    static final AtomicInteger busy = new AtomicInteger();
    private static final ExecutorService one = Executors.newSingleThreadExecutor();   // একটা একটা করে
    private static final java.util.Set<Long> running = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    static boolean isZip(Item it) {
        return it.status == Item.DONE && it.finalUri != null && it.name != null && it.name.toLowerCase(Locale.ROOT).endsWith(".zip")
                && !(it.format != null && it.format.startsWith("uris:")) && !Vault.has(it);
    }

    /** সারিতে দেখানোর লেখা; কিছু না হলে "" */
    static String line(long id) {
        String v = PrefsX.sp().getString("zip_" + id, "");
        if (v.isEmpty()) return "";
        if (v.equals("busy")) return T.s(running.contains(id) ? "zip_busy" : "zip_cut");
        if (v.startsWith("ok|")) return T.f("zip_ok", v.substring(3));
        return T.s("zip_why" + v.substring(5));
    }

    static void forget(long id) { PrefsX.sp().edit().remove("zip_" + id).apply(); }

    static void start(Context c, Item it) {
        if (!isZip(it) || !running.add(it.id)) return;
        Context app = c.getApplicationContext();
        PrefsX.sp().edit().putString("zip_" + it.id, "busy").apply();
        busy.incrementAndGet();
        one.execute(() -> {
            String result;
            try {
                result = "ok|" + extract(app, it);
                android.util.Log.i("SmartDM", "UNZIP ok id=" + it.id + " " + result);
            } catch (Unzip.Fail e) {
                result = "fail|" + e.why;
                android.util.Log.w("SmartDM", "UNZIP failed id=" + it.id + " why=" + e.why);
            } catch (Throwable e) {
                result = "fail|" + Unzip.BAD;
                android.util.Log.w("SmartDM", "UNZIP failed id=" + it.id + " " + e);
            }
            if (Hub.get(it.id) != null) PrefsX.sp().edit().putString("zip_" + it.id, result).apply();
            running.remove(it.id);
            busy.decrementAndGet();
        });
    }

    private static String extract(Context c, Item it) throws IOException {
        File copy = new File(Store.tempDir(c), "unz_" + it.id + ".zip");
        ContentResolver cr = c.getContentResolver();
        long keep = 200L * 1024 * 1024;
        try {
            if (new StatFs(copy.getParent()).getAvailableBytes() < it.total + keep) throw new Unzip.Fail(Unzip.NO_SPACE);
            try (InputStream in = cr.openInputStream(Uri.parse(it.finalUri)); OutputStream out = new FileOutputStream(copy)) {
                if (in == null) throw new IOException("no input");
                Store.copy(in, out);
            }
            long free = new StatFs(Environment.getExternalStorageDirectory().getPath()).getAvailableBytes() - keep;
            String base = Unzip.safeName(Store.clean(it.name).replaceAll("(?i)\\.zip$", ""));
            Target t = it.saveDir != null && !it.saveDir.isEmpty() && it.finalUri.contains("/document/") ? new Tree(c, it.saveDir, base)
                    : Build.VERSION.SDK_INT >= 29 ? new Media(c, base) : new Plain(c, base);
            boolean ok = false;
            try {
                Unzip.extract(copy, t, free);
                t.commit();
                ok = true;
                return t.label();
            } finally {
                if (!ok) t.discard();
            }
        } finally { copy.delete(); }
    }

    private interface Target extends Unzip.Sink {
        void commit() throws IOException;
        void discard();
        String label();
    }

    private static File downloads() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), Store.FOLDER); }

    /** Android 10+: Download/SmartDM/<নাম>/ (MediaStore; একই নাম থাকলে Android নিজে "(1)" দেয়, ওপরে লেখে না) */
    private static final class Media implements Target {
        final ContentResolver cr;
        final String folder;
        final ArrayList<Uri> made = new ArrayList<>();

        Media(Context c, String base) {
            cr = c.getContentResolver();
            String n = base;
            for (int i = 1; taken(n); i++) n = base + " (" + i + ")";
            folder = n;
        }

        private boolean taken(String n) {
            if (new File(downloads(), n).exists()) return true;
            String path = Environment.DIRECTORY_DOWNLOADS + "/" + Store.FOLDER + "/" + n + "/";
            // LIKE-এ "_" যেকোনো অক্ষর ধরে, তাই ফল আবার মিলিয়ে দেখা
            try (Cursor q = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, new String[]{MediaStore.MediaColumns.RELATIVE_PATH},
                    MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[]{path + "%"}, null)) {
                while (q != null && q.moveToNext()) if (q.getString(0) != null && q.getString(0).startsWith(path)) return true;
            }
            return false;
        }

        @Override public OutputStream create(String[] parts) throws IOException {
            StringBuilder rel = new StringBuilder(Environment.DIRECTORY_DOWNLOADS + "/" + Store.FOLDER + "/" + folder);
            for (int i = 0; i < parts.length - 1; i++) rel.append('/').append(parts[i]);
            String name = parts[parts.length - 1];
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, Store.mimeOf(name, null));
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel.toString());
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);   // সব খোলা শেষ না হওয়া পর্যন্ত অন্য অ্যাপ দেখে না
            Uri u;
            try { u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); } catch (RuntimeException e) { throw new IOException(e.getMessage()); }
            if (u == null) throw new IOException("insert failed");
            made.add(u);
            OutputStream o = cr.openOutputStream(u);
            if (o == null) throw new IOException("no output stream");
            return o;
        }

        @Override public void commit() {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            for (Uri u : made) cr.update(u, v, null, null);
        }

        @Override public void discard() {
            for (Uri u : made) try { cr.delete(u, null, null); } catch (Exception ignored) { }
            removeEmpty(new File(downloads(), folder));
        }

        @Override public String label() { return Environment.DIRECTORY_DOWNLOADS + "/" + Store.FOLDER + "/" + folder; }
    }

    private static void removeEmpty(File d) {
        File[] kids = d.listFiles();
        if (kids != null) for (File k : kids) if (k.isDirectory()) removeEmpty(k);
        d.delete();   // ফাঁকা না হলে মোছে না
    }

    /** Android 7–9: সরাসরি ফাইল */
    private static final class Plain implements Target {
        final Context c;
        final File root;
        final ArrayList<String> made = new ArrayList<>();

        Plain(Context c, String base) throws IOException {
            this.c = c;
            File d = new File(downloads(), base);
            for (int i = 1; d.exists(); i++) d = new File(downloads(), base + " (" + i + ")");
            if (!d.mkdirs()) throw new IOException("cannot create " + d);
            root = d;
        }

        @Override public OutputStream create(String[] parts) throws IOException {
            File dir = root;
            for (int i = 0; i < parts.length - 1; i++) dir = new File(dir, parts[i]);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
            File f = Store.unique(dir, parts[parts.length - 1]);
            made.add(f.getAbsolutePath());
            return new FileOutputStream(f);
        }

        @Override public void commit() {
            if (!made.isEmpty()) android.media.MediaScannerConnection.scanFile(c, made.toArray(new String[0]), null, null);
        }

        @Override public void discard() { Store.rm(root); }   // ফোল্ডারটা এইমাত্র আমরাই বানিয়েছি
        @Override public String label() { return Environment.DIRECTORY_DOWNLOADS + "/" + Store.FOLDER + "/" + root.getName(); }
    }

    /** বাছা ফোল্ডার (মেমরি কার্ডও) */
    private static final class Tree implements Target {
        final ContentResolver cr;
        final String tree;
        final Uri root;
        final HashMap<String, Uri> dirs = new HashMap<>();
        final String name;

        Tree(Context c, String tree, String base) throws IOException {
            cr = c.getContentResolver();
            this.tree = tree;
            Uri t = Uri.parse(tree);
            root = folder(DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t)), base);   // একই নাম থাকলে Android নতুন নাম দেয়
            name = base;
        }

        private Uri folder(Uri parent, String n) throws IOException {
            Uri u = DocumentsContract.createDocument(cr, parent, DocumentsContract.Document.MIME_TYPE_DIR, n);
            if (u == null) throw new IOException("createDocument failed");
            return u;
        }

        @Override public OutputStream create(String[] parts) throws IOException {
            Uri dir = root;
            StringBuilder path = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                path.append('/').append(parts[i]);
                Uri d = dirs.get(path.toString());
                if (d == null) { d = folder(dir, parts[i]); dirs.put(path.toString(), d); }
                dir = d;
            }
            String n = parts[parts.length - 1];
            int dot = n.lastIndexOf('.');
            String byExt = dot > 0 ? android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(dot + 1).toLowerCase(Locale.ROOT)) : null;
            Uri doc = DocumentsContract.createDocument(cr, dir, byExt != null ? byExt : "application/octet-stream", n);
            if (doc == null) throw new IOException("createDocument failed");
            OutputStream o = cr.openOutputStream(doc);
            if (o == null) throw new IOException("no output stream");
            return o;
        }

        @Override public void commit() { }
        @Override public void discard() { try { DocumentsContract.deleteDocument(cr, root); } catch (Exception ignored) { } }
        @Override public String label() { return SaveDir.label(tree) + "/" + name; }
    }

    private ZipOpen() { }
}
