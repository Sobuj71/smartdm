package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.widget.EditText;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** ZIP-এর ভেতরের ফাইল বাছাই আর হ্যাশ যাচাইয়ের পর্দা */
final class GdUi {
    // ---------------- ZIP ----------------
    static void pickZip(AddActivity a, String url) {
        a.busy(true);
        a.msg(T.s("gd_zip_reading"), Pal.sub);
        final int my = a.job;
        new Thread(() -> {
            try {
                List<Zip.Entry> all = Zip.list(url, a.ua, a.referer, a.cookies);
                List<Zip.Entry> ok = new ArrayList<>();
                for (Zip.Entry e : all) if (e.ok && ok.size() < 1000) ok.add(e);
                a.post(my, () -> { a.busy(false); a.msg("", Pal.sub); show(a, url, ok); });
            } catch (Exception e) {
                a.post(my, () -> { a.busy(false); a.msg(Engine.friendly(e), Pal.red); });
            }
        }, "zip-list").start();
    }

    private static void show(AddActivity a, String url, List<Zip.Entry> list) {
        if (list.isEmpty()) { a.msg(T.s("gd_zip_bad"), Pal.red); return; }
        CharSequence[] names = new CharSequence[list.size()];
        boolean[] on = new boolean[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name + "  (" + Fmt.size(list.get(i).usize) + ")";
        if (a.autostart) { java.util.Arrays.fill(on, true); add(a, url, list, on); return; }
        new AlertDialog.Builder(a).setTitle(T.s("gd_zip_show"))
                .setMultiChoiceItems(names, on, (d, w, v) -> on[w] = v)
                .setPositiveButton(T.s("gd_zip_get"), (d, w) -> add(a, url, list, on))
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    private static void add(AddActivity a, String url, List<Zip.Entry> list, boolean[] on) {
        int n = 0;
        for (int i = 0; i < on.length; i++) {
            if (!on[i]) continue;
            Zip.Entry e = list.get(i);
            Item it = new Item();
            it.url = url;
            it.ua = a.ua;
            it.referer = a.referer;
            it.cookies = a.cookies;
            it.kind = Item.KIND_ZIP;
            it.format = e.spec();
            it.name = Store.clean(e.name.substring(e.name.lastIndexOf('/') + 1));
            it.total = e.csize;
            it.saveDir = a.saveDir;
            it.status = Item.QUEUED;
            Hub.add(it);
            n++;
        }
        if (n > 0) { Ui.toast(a, T.s("added_queue")); a.finish(); }
    }

    // ---------------- মেয়াদ শেষ লিংক বদলানো ----------------
    static void relink(Activity a, Item it) {
        EditText e = new EditText(a);
        e.setHint("https://…");
        e.setTextSize(13);
        try {   // ক্লিপবোর্ডে লিংক থাকলে আগে থেকেই বসানো
            android.content.ClipData cd = ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip();
            String u = cd != null && cd.getItemCount() > 0 ? Sites.extract(String.valueOf(cd.getItemAt(0).getText())) : null;
            if (u != null && u.startsWith("http") && !u.equals(it.url)) e.setText(u);
        } catch (Exception ignored) { }
        new AlertDialog.Builder(a).setTitle(T.s("gd_relink")).setMessage(T.s("gd_relink_hint")).setView(e)
                .setPositiveButton(T.s("gd_relink_ok"), (d, w) -> {
                    String url = Sites.extract(e.getText().toString().trim());
                    if (url == null) { Ui.toast(a, T.s("bad_link")); return; }
                    Ui.toast(a, T.s("gd_relink_checking"));
                    Hub.pause(it.id);
                    new Thread(() -> {
                        String err = Hub.relink(it.id, url);
                        a.runOnUiThread(() -> Ui.toast(a, err == null ? T.s("gd_relink_done") : err));
                    }, "relink").start();
                })
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    // ---------------- হ্যাশ ----------------
    static String clean(String s) {
        String m = s.trim().replaceFirst("(?i)^(md5|sha-?1|sha-?256|sha-?512)\\s*[:=]\\s*", "").split("\\s+")[0].toLowerCase(Locale.ROOT);
        return m.matches("[0-9a-f]{32}|[0-9a-f]{40}|[0-9a-f]{64}|[0-9a-f]{128}") ? m : "";
    }

    static String hash(Activity a, Item it, String algo) throws Exception {
        MessageDigest md = MessageDigest.getInstance(algo);
        try (InputStream in = a.getContentResolver().openInputStream(Uri.parse(it.finalUri))) {
            if (in == null) throw new Exception("no stream");
            byte[] b = new byte[256 * 1024];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
        }
        StringBuilder s = new StringBuilder();
        for (byte x : md.digest()) s.append(String.format(Locale.US, "%02x", x & 0xff));
        return s.toString();
    }

    static void verify(Activity a, Item it) {
        EditText e = new EditText(a);
        e.setHint(T.s("gd_hash_hint"));
        e.setTextSize(13);
        new AlertDialog.Builder(a).setTitle(T.s("gd_hash")).setView(e)
                .setPositiveButton(T.s("gd_hash_compare"), (d, w) -> {
                    String typed = e.getText().toString().trim(), want = typed.isEmpty() ? "" : clean(typed);
                    if (!typed.isEmpty() && want.isEmpty()) { Ui.toast(a, T.s("gd_hash_invalid")); return; }
                    Ui.toast(a, T.s("gd_hash_busy"));
                    String algo = want.length() == 32 ? "MD5" : want.length() == 40 ? "SHA-1" : want.length() == 128 ? "SHA-512" : "SHA-256";
                    new Thread(() -> {
                        String got = null;
                        try { got = hash(a, it, algo); } catch (Exception ex) { android.util.Log.w("SmartDM", "hash: " + ex); }
                        final String g = got;
                        a.runOnUiThread(() -> {
                            if (a.isFinishing()) return;
                            String text = g == null ? T.s("gd_hash_fail") : want.isEmpty() ? T.s("gd_hash_mine") + "\n" + g : g.equals(want) ? T.s("gd_hash_ok") : T.s("gd_hash_bad");
                            new AlertDialog.Builder(a).setTitle(T.s("gd_hash")).setMessage(text).setPositiveButton(T.s("ok"), null).show();
                        });
                    }, "hash").start();
                })
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    private GdUi() { }
}
