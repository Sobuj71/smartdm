package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;

/** নতুন ভার্সন: নিজের ওয়েবসাইট (Cloudflare R2) থেকে মিলিয়ে দেখা, অ্যাপের ভেতরেই APK নামানো, তারপর Android-এর ইনস্টল পাতা খোলা। GitHub নয়। */
final class UpdateCheck {
    static final String SITE = "https://smartdm.sksobuj7171.workers.dev";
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
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(SITE + path() + "?check").openConnection();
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

    static void download(Activity a, String ver) {
        try {
            DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            String name = "SmartDM-" + ver + ".apk";
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(SITE + path()))
                    .setTitle("SmartDM " + ver)
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            final long id = dm.enqueue(r);
            Ui.toast(a, T.s("app_downloading"));
            Context app = a.getApplicationContext();
            BroadcastReceiver br = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return;
                    try { app.unregisterReceiver(this); } catch (Exception ignored) { }
                    Uri u = dm.getUriForDownloadedFile(id);
                    if (u == null) { open(app, SITE + path()); return; }
                    // Android নিজে ইনস্টলের অনুমতি চায়; ব্যবহারকারী "Install" চাপলে নতুন ভার্সন বসে
                    Intent in = new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { app.startActivity(in); } catch (Exception e) { open(app, SITE + path()); }
                }
            };
            IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(br, f, Context.RECEIVER_EXPORTED); else app.registerReceiver(br, f);
        } catch (Exception e) {
            open(a, SITE + path()); // কোনো কারণে না হলে ব্রাউজারে নামানো
        }
    }

    static void open(Context c, String u) {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }
}
