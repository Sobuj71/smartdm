package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

/**
 * PIN দিয়ে তালাবদ্ধ গোপন ফোল্ডার: ফাইলটা ফোনের Download/গ্যালারি থেকে সরিয়ে অ্যাপের নিজের জায়গায় রাখে,
 * তাই অন্য অ্যাপ দেখে না। শুধু SmartDM-এর ভেতরে চলে। PIN-এর আসল সংখ্যা কোথাও রাখা হয় না, শুধু তার হ্যাশ।
 */
final class Vault {
    static volatile boolean unlocked;

    static File dir(Context c) { File d = new File(c.getFilesDir(), "vault"); d.mkdirs(); return d; }
    static Set<String> ids() { return new HashSet<>(PrefsX.sp().getStringSet("vault_ids", new HashSet<>())); }
    static boolean has(Item it) { return it != null && ids().contains(String.valueOf(it.id)); }
    static boolean hasPin() { return !PrefsX.sp().getString("vault_pin", "").isEmpty(); }

    static String hash(String pin, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((salt + ":" + pin).getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) { return ""; }
    }

    static boolean check(String pin) {
        String salt = PrefsX.sp().getString("vault_salt", "");
        return !salt.isEmpty() && hash(pin, salt).equals(PrefsX.sp().getString("vault_pin", ""));
    }

    static void setPin(String pin) {
        byte[] r = new byte[16];
        new SecureRandom().nextBytes(r);
        StringBuilder salt = new StringBuilder();
        for (byte x : r) salt.append(String.format("%02x", x));
        PrefsX.sp().edit().putString("vault_salt", salt.toString()).putString("vault_pin", hash(pin, salt.toString())).apply();
    }

    static EditText pinBox(Activity a, String hint) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setHint(hint);
        e.setTextColor(Pal.text);
        e.setHintTextColor(Pal.muted);
        return e;
    }

    /** তালা খোলা (প্রথমবার নতুন PIN বানানো), খুললে then চলে */
    static void unlock(Activity a, Runnable then) {
        if (unlocked) { then.run(); return; }
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        boolean first = !hasPin();
        EditText p1 = pinBox(a, T.s(first ? "vault_new_pin" : "vault_pin"));
        box.addView(p1);
        EditText p2 = first ? pinBox(a, T.s("vault_pin_again")) : null;
        if (p2 != null) box.addView(p2);
        if (first) box.addView(Ui.text(a, T.s("vault_warn"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 8, 0, 0));
        new AlertDialog.Builder(a).setTitle(T.s(first ? "vault_setup" : "vault_title")).setView(box)
                .setNegativeButton(T.s("cancel"), null)
                .setPositiveButton(T.s("vault_open"), (d, w) -> {
                    String pin = p1.getText().toString().trim();
                    if (first) {
                        if (pin.length() < 4 || pin.length() > 8) { Ui.toast(a, T.s("vault_pin_len")); return; }
                        if (!pin.equals(p2.getText().toString().trim())) { Ui.toast(a, T.s("vault_pin_mismatch")); return; }
                        setPin(pin);
                    } else if (!check(pin)) { Ui.toast(a, T.s("vault_wrong")); return; }
                    unlocked = true;
                    then.run();
                }).show();
    }

    /** ফাইলটা গোপন ফোল্ডারে সরানো (Download থেকে সরে যায়) */
    static void moveIn(Activity a, Item it, Runnable done) {
        if (it == null || it.finalUri == null || it.status != Item.DONE) return;
        unlock(a, () -> new Thread(() -> {
            String err = null;
            try {
                Uri src = Uri.parse(it.finalUri);
                File out = new File(dir(a), it.id + "_" + Store.clean(it.name));
                try (InputStream in = a.getContentResolver().openInputStream(src); OutputStream o = new FileOutputStream(out)) {
                    if (in == null) throw new Exception("no input");
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                }
                Store.deleteFinal(a, it);   // Download/গ্যালারি থেকে সরানো
                it.finalUri = Uri.fromFile(out).toString();
                Hub.save(it);
                Set<String> s = ids(); s.add(String.valueOf(it.id));
                PrefsX.sp().edit().putStringSet("vault_ids", s).apply();
                Thumbs.drop(it.id);
            } catch (Exception e) { err = e.getMessage(); }
            final String e2 = err;
            a.runOnUiThread(() -> { Ui.toast(a, e2 == null ? T.s("vault_moved_in") : T.s("vault_fail") + ": " + e2); if (done != null) done.run(); });
        }, "vault-in").start());
    }

    /** গোপন ফোল্ডার থেকে আবার Download-এ ফেরানো */
    static void moveOut(Activity a, Item it, Runnable done) {
        if (!has(it)) return;
        new Thread(() -> {
            String err = null;
            try {
                File f = new File(Uri.parse(it.finalUri).getPath());
                File tmp = new File(Store.tempDir(a), "out_" + it.id);
                try (InputStream in = new java.io.FileInputStream(f); OutputStream o = new FileOutputStream(tmp)) {
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                }
                it.finalUri = Store.publish(a, tmp, it);
                f.delete();
                Hub.save(it);
                Set<String> s = ids(); s.remove(String.valueOf(it.id));
                PrefsX.sp().edit().putStringSet("vault_ids", s).apply();
            } catch (Exception e) { err = e.getMessage(); }
            final String e2 = err;
            a.runOnUiThread(() -> { Ui.toast(a, e2 == null ? T.s("vault_moved_out") : T.s("vault_fail") + ": " + e2); if (done != null) done.run(); });
        }, "vault-out").start();
    }
}
