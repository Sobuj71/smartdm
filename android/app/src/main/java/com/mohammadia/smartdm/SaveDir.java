package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * কোথায় সেভ হবে। ডিফল্ট Download/SmartDM; চাইলে Android-এর ফোল্ডার বাছার পাতা দিয়ে অন্য ফোল্ডার (মেমরি কার্ডও)।
 * ফোল্ডারের ঠিকানা "" মানে ডিফল্ট। বাছা ফোল্ডারে লেখা না গেলে (কার্ড খুলে নেওয়া, ফোল্ডার মোছা) ডিফল্টে রাখা হয়, ফাইল হারায় না।
 */
final class SaveDir {
    static final int REQ = 7312;
    static String testStart;   // ইমুলেটর পরীক্ষায় বাছার পাতা কোন ফোল্ডারে খুলবে

    static void strings() {
        T.p("sv_default", "Download/SmartDM (ডিফল্ট)", "Download/SmartDM (default)");
        T.p("sv_to", "সেভ হবে: %s", "Save to: %s");
        T.p("sv_at", "সেভ হয়েছে: %s", "Saved in: %s");
        T.p("sv_change", "বদলান", "Change");
        T.p("sv_pick", "অন্য ফোল্ডার বাছুন…", "Choose another folder…");
        T.p("sv_title", "কোথায় সেভ হবে?", "Where to save?");
        T.p("sv_setting", "নামানো ফাইল কোথায় থাকবে", "Where downloads are saved");
        T.p("sv_setting_hint", "নতুন ডাউনলোডগুলো এই ফোল্ডারে যাবে। নামানোর সময়ও আলাদা ফোল্ডার বাছা যায়।", "New downloads go to this folder. You can also pick one per download.");
        T.p("sv_reset", "ডিফল্টে ফিরুন", "Back to default");
        T.p("sv_note", "Android মূল মেমরি বা Download ফোল্ডারটা সরাসরি বাছতে দেয় না; তার ভেতরের বা অন্য কোনো ফোল্ডার বাছুন।", "Android doesn't allow picking the storage root or Download itself; pick a folder inside it or another one.");
    }

    static String label(String tree) {
        if (tree == null || tree.isEmpty()) return T.s("sv_default");
        try {
            String id = DocumentsContract.getTreeDocumentId(Uri.parse(tree));
            int i = id.indexOf(':');
            String vol = i > 0 ? id.substring(0, i) : "", path = i >= 0 ? id.substring(i + 1) : id;
            if ("primary".equals(vol)) return path.isEmpty() ? "/" : path;
            if (vol.matches("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) return "SD: " + path;
            return path.isEmpty() ? id : path;
        } catch (Exception e) { return tree; }
    }

    static void pick(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= 26) i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, testStart == null ? Restore.folderDoc()
                : DocumentsContract.buildDocumentUri(Restore.AUTH, "primary:" + testStart));
        try { a.startActivityForResult(i, REQ); } catch (Exception e) { Ui.toast(a, T.s("rs_no_picker")); }
    }

    /** বাছা ফোল্ডারের অনুমতি রেখে ঠিকানা ফেরত দেয়; না পারলে null */
    static String accept(Context c, Intent data) {
        Uri tree = data == null ? null : data.getData();
        if (tree == null) return null;
        try {
            c.getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception e) { return null; }
        return tree.toString();
    }

    interface Chosen { void on(String tree); }

    /** ডিফল্ট, সেটিংসের ফোল্ডার, বা নতুন ফোল্ডার বাছার ছোট তালিকা (নতুন বাছলে ফল onActivityResult-এ আসে) */
    static void choose(Activity a, String current, Chosen then) {
        List<String> trees = new ArrayList<>();
        trees.add("");
        if (!Prefs.saveDir().isEmpty()) trees.add(Prefs.saveDir());
        if (current != null && !current.isEmpty() && !trees.contains(current)) trees.add(current);
        String[] names = new String[trees.size() + 1];
        for (int i = 0; i < trees.size(); i++) names[i] = label(trees.get(i));
        names[trees.size()] = T.s("sv_pick");
        new AlertDialog.Builder(a).setTitle(T.s("sv_title"))
                .setItems(names, (d, w) -> { if (w < trees.size()) then.on(trees.get(w)); else pick(a); })
                .show();
    }

    /** temp ফাইলটা বাছা ফোল্ডারে কপি করে document ঠিকানা ফেরত দেয় */
    static String write(Context c, String tree, File src, String name, String mime) throws IOException {
        ContentResolver cr = c.getContentResolver();
        Uri t = Uri.parse(tree);
        Uri dir = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t));
        // নামের শেষ অংশের সঙ্গে না মিললে Android আরেকটা এক্সটেনশন জুড়ে দেয়, তাই mime নাম থেকেই
        int dot = name.lastIndexOf('.');
        String byExt = dot > 0 ? android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT)) : null;
        Uri doc = null;
        try {
            doc = DocumentsContract.createDocument(cr, dir, byExt != null ? byExt : "application/octet-stream", name);
            if (doc == null) throw new IOException("createDocument failed");
            try (InputStream in = new FileInputStream(src); OutputStream out = cr.openOutputStream(doc)) {
                if (out == null) throw new IOException("no output stream");
                Store.copy(in, out);
            }
        } catch (Exception e) {
            try { if (doc != null) DocumentsContract.deleteDocument(cr, doc); } catch (Exception ignored) { }
            throw e instanceof IOException ? (IOException) e : new IOException(e.getMessage());
        }
        src.delete();
        return doc.toString();
    }

    private SaveDir() { }
}
