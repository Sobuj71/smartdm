package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** নতুন ভার্সন: নিজের ওয়েবসাইট (Cloudflare R2) থেকে মিলিয়ে দেখা, অ্যাপের ভেতরেই APK নামানো, তারপর Android-এর ইনস্টল পাতা খোলা। GitHub নয়। */
final class UpdateCheck {
    static final String SITE = "https://smartdm.sksobuj7171.workers.dev";
    static String site = SITE;   // শুধু টেস্ট বিল্ডে বদলানো যায়
    static final long DAY = 24L * 3600 * 1000;

    static String path() { return Build.SUPPORTED_64_BIT_ABIS.length > 0 ? "/api/android" : "/api/android32"; }

    static boolean newer(String x, String y) {
        String[] p = x.replaceFirst("^v", "").split("\\."), q = (y == null ? "0" : y).replaceFirst("^v", "").split("\\.");
        for (int k = 0; k < 3; k++) {
            long m = k < p.length ? num(p[k]) : 0, n = k < q.length ? num(q[k]) : 0;
            if (m != n) return m > n;
        }
        return false;
    }

    static long num(String s) { try { return Long.parseLong(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; } }

    static String mine(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return "0"; }
    }

    /** সাইটে রাখা APK-র ভার্সন; না পেলে "" */
    static String latest() {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(site + path() + "?check").openConnection();
            c.setConnectTimeout(10000); c.setReadTimeout(10000);
            try {
                if (c.getResponseCode() != 200) return "";
                java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096]; int r; while ((r = in.read(buf)) > 0) bo.write(buf, 0, r); in.close();
                org.json.JSONObject j = new org.json.JSONObject(bo.toString("UTF-8"));
                return j.optBoolean("ok") ? j.optString("version", "") : "";
            } finally { c.disconnect(); }
        } catch (Exception e) { return ""; }
    }

    /** অ্যাপ খুললে দিনে একবার নিজে থেকে দেখা (manual=false), আর সেটিংসের বাটনে চাপলে সাথে সাথে (manual=true) */
    static void check(Activity a, boolean manual) {
        android.content.SharedPreferences sp = a.getSharedPreferences("smartdm", Context.MODE_PRIVATE);
        if (!manual && System.currentTimeMillis() - sp.getLong("app_upd_checked", 0) < DAY) return;
        if (manual) Ui.toast(a, T.s("app_checking"));
        new Thread(() -> {
            String l = latest(), me = mine(a);
            if (!l.isEmpty()) sp.edit().putLong("app_upd_checked", System.currentTimeMillis()).apply();
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (l.isEmpty()) { if (manual) Ui.toast(a, T.s("app_check_fail")); return; }
                if (!newer(l, me)) { if (manual) Ui.toast(a, T.s("app_latest")); return; }
                new AlertDialog.Builder(a)
                        .setTitle(T.f("app_new_title", l))
                        .setMessage(T.f("app_new_body", me))
                        .setPositiveButton(T.s("app_download"), (d, w) -> download(a, l))
                        .setNegativeButton(T.s("app_later"), null)
                        .show();
            });
        }).start();
    }

    /** ডাউনলোড Android-এর DownloadManager দিয়ে নয়: কিছু ফোনে তার নোটিফিকেশন দেখাই যায় না, ভুল হলেও কিছু জানা যায় না। */
    private static volatile boolean busy;
    private static File ready;          // নামানো ও যাচাই করা APK, ইনস্টলের অপেক্ষায়
    private static boolean askedAllow;  // "Install unknown apps" সেটিংসে পাঠানো হয়েছে

    static void download(Activity a, String ver) {
        if (busy) return;
        busy = true;
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(24), Ui.dp(8), Ui.dp(24), 0);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setIndeterminate(true);
        TextView t = new TextView(a);
        t.setText(T.s("app_connecting"));
        box.addView(bar, Ui.lp(Ui.MATCH, Ui.WRAP));
        box.addView(t, Ui.lp(Ui.MATCH, Ui.WRAP));
        final boolean[] stop = {false};
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(T.f("app_downloading", ver))
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(T.s("app_cancel"), (x, w) -> stop[0] = true)
                .show();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            String error = null;
            File out = null;
            try {
                out = fetch(a.getApplicationContext(), ver, stop, (got, all) -> a.runOnUiThread(() -> {
                    if (all > 0) {
                        bar.setIndeterminate(false);
                        bar.setProgress((int) (got * 1000 / all));
                        t.setText(String.format(Locale.US, "%d%%  (%.1f / %.1f MB)", got * 100 / all, got / 1048576.0, all / 1048576.0));
                    } else t.setText(String.format(Locale.US, "%.1f MB", got / 1048576.0));
                }));
            } catch (Exception e) {
                Log.i("SmartDM", "UPDATE download failed " + e);
                error = e instanceof Fail ? e.getMessage() : T.s("app_err_net") + "\n" + e.getClass().getSimpleName();
            }
            final String err = error;
            final File apk = out;
            a.runOnUiThread(() -> {
                busy = false;
                if (a.isFinishing() || a.isDestroyed()) return;
                try { d.dismiss(); } catch (Exception ignored) { }
                if (stop[0]) return;
                if (err != null) { failed(a, ver, err); return; }
                ready = apk;
                if (!(a instanceof MainActivity) || ((MainActivity) a).running) install(a);  // পেছনে থাকলে ফিরে এলে
            });
        }).start();
    }

    private interface Progress { void at(long got, long all); }

    private static final class Fail extends Exception { Fail(String m) { super(m); } }

    private static File fetch(Context c, String ver, boolean[] stop, Progress p) throws Exception {
        File dir = new File(c.getCacheDir(), "update");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        File part = new File(dir, "SmartDM-" + ver + ".apk");
        java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(site + path()).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(30000);
        h.setRequestProperty("Accept-Encoding", "identity");
        try {
            int code = h.getResponseCode();
            if (code != 200) throw new Fail(T.f("app_err_server", code));
            long all = h.getContentLength(), got = 0, shown = 0;
            if (all > 0 && c.getCacheDir().getUsableSpace() < all * 2 + 20_000_000L) throw new Fail(T.s("app_err_space"));
            try (InputStream in = h.getInputStream(); OutputStream o = new FileOutputStream(part)) {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) {
                    if (stop[0]) return null;
                    o.write(buf, 0, r);
                    got += r;
                    long now = System.currentTimeMillis();
                    if (now - shown > 250 || got == all) { shown = now; p.at(got, all); }
                }
            }
            if (all > 0 && got != all) throw new Fail(T.s("app_err_net"));
        } finally { h.disconnect(); }
        PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(part.getPath(), 0);
        if (pi == null || !c.getPackageName().equals(pi.packageName)) throw new Fail(T.s("app_err_file"));
        return part;
    }

    /** অ্যাপে ফিরে এলে: অনুমতি চালু করে এসেছে, বা পেছনে থাকা অবস্থায় নামা শেষ হয়েছে */
    static void resume(Activity a) {
        if (ready == null || busy) return;
        if (askedAllow && !allowed(a)) return;   // অনুমতি দেয়নি: বারবার জিজ্ঞেস নয়
        install(a);
    }

    private static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls(); }

    private static void install(Activity a) {
        File apk = ready;
        if (apk == null || !apk.exists()) { ready = null; return; }
        if (!allowed(a)) {
            askedAllow = true;
            new AlertDialog.Builder(a)
                    .setTitle(T.s("app_allow_title"))
                    .setMessage(T.s("app_allow_body"))
                    .setPositiveButton(T.s("app_open_settings"), (d, w) -> {
                        try { a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()))); }
                        catch (Exception e) { ready = null; failed(a, null, T.s("app_err_install")); }
                    })
                    .setNegativeButton(T.s("app_later"), (d, w) -> ready = null)
                    .show();
            return;
        }
        ready = null;
        askedAllow = false;
        Context app = a.getApplicationContext();
        Ui.toast(a, T.s("app_installing"));
        new Thread(() -> {
            PackageInstaller pi = app.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                sp.setAppPackageName(app.getPackageName());
                id = pi.createSession(sp);
                try (PackageInstaller.Session s = pi.openSession(id)) {
                    try (InputStream in = new FileInputStream(apk); OutputStream o = s.openWrite("apk", 0, apk.length())) {
                        byte[] buf = new byte[65536];
                        int r;
                        while ((r = in.read(buf)) > 0) o.write(buf, 0, r);
                        s.fsync(o);
                    }
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    s.commit(PendingIntent.getBroadcast(app, id, new Intent(app, UpdateReceiver.class), flags).getIntentSender());
                }
            } catch (Exception e) {
                Log.i("SmartDM", "UPDATE install failed " + e);
                if (id >= 0) try { pi.abandonSession(id); } catch (Exception ignored) { }
                a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) failed(a, null, T.s("app_err_install")); });
            }
        }).start();
    }

    /** সহজ ভাষায় ভুল, আর আবার চেষ্টা বা ব্রাউজারে নামানোর উপায় */
    private static void failed(Activity a, String ver, String why) {
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(T.s("app_fail_title"))
                .setMessage(why)
                .setNeutralButton(T.s("app_browser"), (d, w) -> open(a, site + path()))
                .setNegativeButton(T.s("app_later"), null);
        if (ver != null) b.setPositiveButton(T.s("app_retry"), (d, w) -> download(a, ver));
        b.show();
    }

    static void open(Context c, String u) {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }
}
