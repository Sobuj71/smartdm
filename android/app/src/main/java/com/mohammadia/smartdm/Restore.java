package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/**
 * আগের ডাউনলোড তালিকায় ফেরানো।
 * নতুন ভার্সন পুরনোটার ওপর বসালে তালিকা আর ফাইল দুটোই থাকে। কিন্তু অ্যাপ আনইনস্টল করে আবার বসালে
 * Android অ্যাপের ভেতরের তালিকা মুছে দেয়; ফাইলগুলো ফোনের Download/SmartDM ফোল্ডারে থেকে যায়।
 * ব্যবহারকারী একবার সেই ফোল্ডারটা দেখিয়ে দিলে (Android-এর নিজের ফোল্ডার বাছার পাতা) ফাইলগুলো আবার তালিকায় আসে।
 * নতুন কোনো অনুমতি লাগে না, শুধু ওই একটা ফোল্ডার পড়া যায়।
 */
final class Restore {
    static final int REQ = 7311;
    static final String AUTH = "com.android.externalstorage.documents";

    static void strings() {
        T.p("rs_btn", "আগের ডাউনলোড ফিরিয়ে আনুন", "Bring back earlier downloads");
        T.p("rs_title", "আগের ডাউনলোড তালিকায় আনবেন?", "Bring back earlier downloads?");
        T.p("rs_body", "আগে নামানো ফাইলগুলো ফোনের Download/SmartDM ফোল্ডারে আছে। পরের পাতায় SmartDM ফোল্ডারটা খোলা থাকবে, নিচের \"এই ফোল্ডার ব্যবহার করুন\" চাপুন, তারপর \"অনুমতি দিন\"। ফাইলগুলো আবার তালিকায় চলে আসবে।",
                "Files you downloaded before are in the phone's Download/SmartDM folder. The next screen opens that folder: tap \"Use this folder\", then \"Allow\", and they come back to the list.");
        T.p("rs_go", "ফোল্ডার দেখান", "Show folder");
        T.p("rs_later", "এখন না", "Not now");
        T.p("rs_hint", "অ্যাপ আবার বসালে তালিকা খালি হয়ে যায়, কিন্তু ফাইল ফোনেই থাকে। এখান থেকে Download/SmartDM ফোল্ডার দেখিয়ে দিলে সেগুলো তালিকায় ফেরে।",
                "Reinstalling the app empties the list, but the files stay on the phone. Pick the Download/SmartDM folder here to bring them back.");
        T.p("rs_working", "ফাইল খোঁজা হচ্ছে…", "Looking for files…");
        T.p("rs_done", "%d টা ফাইল তালিকায় ফিরেছে", "%d files are back in the list");
        T.p("rs_none", "নতুন কোনো ফাইল পাওয়া যায়নি (যেগুলো তালিকায় আছে সেগুলো বাদ)", "No new files found (ones already in the list are skipped)");
        T.p("rs_fail", "ফোল্ডারটা পড়া গেল না", "Couldn't read the folder");
        T.p("rs_no_picker", "এই ফোনে ফোল্ডার বাছার পাতা খোলা গেল না", "This phone couldn't open the folder picker");
    }

    /** তালিকায় একটাও সম্পন্ন ফাইল নেই, অথচ Download/SmartDM ফোল্ডার আছে: সম্ভবত অ্যাপ আবার বসানো হয়েছে */
    static boolean likelyLost() {
        for (Item it : Hub.snapshot()) if (it.status == Item.DONE) return false;
        try {
            File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), Store.FOLDER);
            return d.isDirectory();
        } catch (Exception e) { return false; }
    }

    static boolean noneDone() {
        for (Item it : Hub.snapshot()) if (it.status == Item.DONE) return false;
        return true;
    }

    /** নতুন করে বসানোর পর প্রথমবার খুললে একবার জিজ্ঞেস করে */
    static void offerOnce(Activity a) {
        android.content.SharedPreferences sp = PrefsX.sp();
        if (sp.getBoolean("restore_checked", false)) return;
        sp.edit().putBoolean("restore_checked", true).apply();
        boolean lost = likelyLost();
        android.util.Log.i("SmartDM", "RESTORE offer lost=" + lost);
        if (!lost) return;
        ask(a);
    }

    static void ask(Activity a) {
        if (a.isFinishing()) return;
        new AlertDialog.Builder(a)
                .setTitle(T.s("rs_title"))
                .setMessage(T.s("rs_body"))
                .setPositiveButton(T.s("rs_go"), (d, w) -> pick(a))
                .setNegativeButton(T.s("rs_later"), null)
                .show();
    }

    static Uri folderDoc() {
        return DocumentsContract.buildDocumentUri(AUTH, "primary:" + Environment.DIRECTORY_DOWNLOADS + "/" + Store.FOLDER);
    }

    /** Android-এর ফোল্ডার বাছার পাতা, Download/SmartDM খোলা অবস্থায় */
    static void pick(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        if (Build.VERSION.SDK_INT >= 26) i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, folderDoc());
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { a.startActivityForResult(i, REQ); } catch (Exception e) { Ui.toast(a, T.s("rs_no_picker")); }
    }

    /** ফোল্ডার বাছার পর: অনুমতি রেখে ফাইলগুলো তালিকায় যোগ */
    static void onResult(Activity a, Intent data, Runnable after) {
        Uri tree = data == null ? null : data.getData();
        if (tree == null) return;
        try {
            a.getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception e) {
            try { a.getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        }
        Ui.toast(a, T.s("rs_working"));
        new Thread(() -> {
            int n;
            try { n = scan(a, tree); } catch (Exception e) { n = -1; android.util.Log.w("SmartDM", "RESTORE failed " + e); }
            final int got = n;
            android.util.Log.i("SmartDM", "RESTORE added=" + got);
            a.runOnUiThread(() -> {
                Ui.toast(a, got < 0 ? T.s("rs_fail") : got == 0 ? T.s("rs_none") : T.f("rs_done", got));
                if (after != null) after.run();
            });
        }, "restore").start();
    }

    static String key(String name, long size) { return (name == null ? "" : name.toLowerCase(Locale.ROOT)) + "|" + size; }

    /** বাছা ফোল্ডারের ফাইলগুলো তালিকায় যোগ করে; যেগুলো আগে থেকেই আছে সেগুলো বাদ। কয়টা যোগ হলো ফেরত দেয়। */
    static int scan(Context c, Uri tree) {
        HashSet<String> have = new HashSet<>();
        for (Item it : Hub.snapshot()) {
            have.add(key(it.name, it.total));
            if (it.finalUri != null) have.add(it.finalUri);
        }
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED};
        ArrayList<Item> found = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(kids, cols, null, null, null)) {
            if (cur == null) throw new IllegalStateException("no cursor");
            while (cur.moveToNext()) {
                String id = cur.getString(0), name = cur.getString(1), mime = cur.getString(2);
                long size = cur.isNull(3) ? 0 : cur.getLong(3), mod = cur.isNull(4) ? 0 : cur.getLong(4);
                if (id == null || name == null || name.startsWith(".") || DocumentsContract.Document.MIME_TYPE_DIR.equals(mime) || size <= 0) continue;
                String low = name.toLowerCase(Locale.ROOT);
                // সাবটাইটেল আগেও তালিকায় আলাদা দেখাত না; অর্ধেক নামা ফাইল বাদ
                if (low.endsWith(".srt") || low.endsWith(".vtt") || low.endsWith(".part") || low.endsWith(".ytdl") || low.endsWith(".tmp")) continue;
                Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                if (have.contains(key(name, size)) || have.contains(doc.toString())) continue;
                have.add(key(name, size));
                Item it = new Item();
                it.name = name;
                it.mime = Store.mimeOf(name, mime);
                it.total = size;
                it.done = size;
                it.status = Item.DONE;
                it.finished = mod > 0 ? mod : System.currentTimeMillis();
                it.created = it.finished;
                it.finalUri = doc.toString();
                it.url = "";
                it.saveDir = tree.toString();
                it.notifyWhenDone = false;
                found.add(it);
            }
        }
        // পুরনোটা আগে যোগ, যাতে সবচেয়ে নতুনটা তালিকার ওপরে থাকে
        java.util.Collections.sort(found, (x, y) -> Long.compare(x.finished, y.finished));
        for (Item it : found) Hub.addDone(it);
        return found.size();
    }
}
