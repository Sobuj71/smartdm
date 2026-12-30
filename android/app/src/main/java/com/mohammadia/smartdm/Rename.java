package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.io.File;

/** নামানো ফাইলের নাম অ্যাপ থেকেই বদলানো। আগে থেকে থাকা কোনো ফাইলের ওপর কখনো লেখা হয় না। */
final class Rename {
    static boolean can(Item it) {
        return it != null && it.status == Item.DONE && it.finalUri != null && !(it.format != null && it.format.startsWith("uris:"));
    }

    /** নতুন নাম গোছানো; এক্সটেনশন না লিখলে আগেরটা থাকে */
    static String target(String typed, String old) {
        String n = typed == null ? "" : typed.trim();
        if (n.isEmpty() || n.replace(".", "").trim().isEmpty()) return "";
        n = Store.clean(n);
        int dot = old.lastIndexOf('.');
        if (dot > 0 && old.length() - dot <= 8 && n.lastIndexOf('.') <= 0) n = n + old.substring(dot);
        return n;
    }

    static void ask(Activity a, Item it, Runnable done) {
        if (!can(it)) return;
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setText(it.name);
        int dot = it.name.lastIndexOf('.');
        e.setSelection(0, dot > 0 ? dot : it.name.length());
        FrameLayout box = new FrameLayout(a);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        box.addView(e);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(T.s("rn_title")).setView(box)
                .setNegativeButton(T.s("cancel"), null)
                .setPositiveButton(T.s("ok"), (x, w) -> run(a, it, e.getText().toString(), done))
                .create();
        d.setOnShowListener(x -> e.requestFocus());
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    static void run(Activity a, Item it, String typed, Runnable done) {
        String want = target(typed, it.name);
        if (want.isEmpty() || want.equals(it.name)) return;
        Context app = a.getApplicationContext();
        new Thread(() -> {
            int msg;
            try { msg = apply(app, it, want) ? R_OK : R_TAKEN; }
            catch (Exception e) {
                android.util.Log.w("SmartDM", "RENAME failed " + e);
                msg = R_FAIL;
            }
            final int m = msg;
            if (m == R_TAKEN) android.util.Log.i("SmartDM", "RENAME refused, name taken id=" + it.id);
            a.runOnUiThread(() -> {
                if (m != R_OK) Ui.toast(a, T.s(m == R_TAKEN ? "rn_taken" : "rn_fail"));
                if (done != null) done.run();
            });
        }, "rename").start();
    }

    private static final int R_OK = 0, R_TAKEN = 1, R_FAIL = 2;

    private static String column(ContentResolver cr, Uri u, String col) {
        try (Cursor q = cr.query(u, new String[]{col}, null, null, null)) {
            return q != null && q.moveToFirst() ? q.getString(0) : null;
        } catch (Exception e) { return null; }
    }

    /** false = এই নামে ফাইল আগে থেকেই আছে */
    private static boolean apply(Context c, Item it, String want) throws Exception {
        ContentResolver cr = c.getContentResolver();
        Uri u = Uri.parse(it.finalUri);
        String now = want;
        if ("file".equals(u.getScheme())) {
            File f = new File(u.getPath());
            // গোপন ফোল্ডারে নামের আগে আইডি থাকে
            File to = new File(f.getParentFile(), Vault.has(it) ? it.id + "_" + want : want);
            if (!move(f, to)) return false;
            it.finalUri = Uri.fromFile(to).toString();
            if (!Vault.has(it)) MediaScannerConnection.scanFile(c, new String[]{f.getAbsolutePath(), to.getAbsolutePath()}, null, null);
        } else if (DocumentsContract.isDocumentUri(c, u)) {
            // একই নাম থাকলে Android নিজেই নতুন নাম ("(1)") দেয়, ওপরে লেখে না
            Uri n = DocumentsContract.renameDocument(cr, u, want);
            if (n != null) { it.finalUri = n.toString(); u = n; }
            String got = column(cr, u, OpenableColumns.DISPLAY_NAME);
            if (got != null) now = got;
        } else {
            String path = column(cr, u, MediaStore.MediaColumns.DATA);
            if (path != null) {
                File to = new File(new File(path).getParentFile(), want);
                if (to.exists() && !want.equalsIgnoreCase(new File(path).getName())) return false;
                if (Build.VERSION.SDK_INT < 29) {   // পুরনো Android-এ তালিকার নাম বদলালে ফাইলের নাম বদলায় না
                    if (!move(new File(path), to)) return false;
                    MediaScannerConnection.scanFile(c, new String[]{path, to.getAbsolutePath()}, null, null);
                    it.finalUri = Uri.fromFile(to).toString();
                    it.name = want;
                    Hub.save(it);
                    return true;
                }
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, want);
            if (cr.update(u, v, null, null) < 1) throw new Exception("not updated");
            String got = column(cr, u, MediaStore.MediaColumns.DISPLAY_NAME);
            if (got != null) now = got;
        }
        it.name = now;
        it.mime = Store.mimeOf(now, null);
        Hub.save(it);
        android.util.Log.i("SmartDM", "RENAMED id=" + it.id + " name=" + now);
        return true;
    }

    private static boolean move(File from, File to) throws Exception {
        boolean onlyCase = from.getName().equalsIgnoreCase(to.getName());
        if (to.exists() && !onlyCase) return false;
        if (!from.renameTo(to)) throw new Exception("rename failed");
        return true;
    }

    private Rename() { }
}
