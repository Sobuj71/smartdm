package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.yausername.youtubedl_android.YoutubeDL;

/** সেটিংস ট্যাব */
public class TabSettings {
    final MainActivity a;
    final ScrollView view;
    final LinearLayout root;
    TextView ytInfo;

    public TabSettings(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        root = Ui.col(a);
        root.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(30));
        view.addView(root);
        build();
    }

    void build() {
        root.removeAllViews();
        root.addView(Ui.one(a, T.s("tab_settings"), 22, Pal.text, true), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));

        // চেহারা
        LinearLayout look = section(T.s("s_look"));
        look.addView(label(T.s("s_theme"), T.s("s_theme_hint")));
        look.addView(choices(new String[]{"dark", "light", "system"}, new String[]{T.s("dark"), T.s("light"), T.s("system")}, Prefs.theme(), v -> {
            Prefs.theme(v);
            a.restartUi(3);
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 14));
        look.addView(label(T.s("s_lang"), null));
        look.addView(choices(new String[]{"bn", "en"}, new String[]{"বাংলা", "English"}, Prefs.lang(), v -> {
            Prefs.lang(v);
            T.bn = !"en".equals(v);
            DownloadService.channels(a);
            a.restartUi(3);
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        // ডাউনলোড
        LinearLayout dl = section(T.s("s_download"));
        dl.addView(label(T.s("s_conns"), T.s("s_conns_hint")));
        dl.addView(numbers(new int[]{1, 2, 4, 8, 12, 16}, Prefs.conns(), v -> { Prefs.conns(v); build(); }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 14));
        dl.addView(label(T.s("s_limit"), T.s("s_limit_hint")));
        long[] lims = {0, 128 * 1024, 512 * 1024, 1024 * 1024, 2 * 1024 * 1024, 5 * 1024 * 1024};
        String[] ln = {T.s("no_limit"), "128 KB/s", "512 KB/s", "1 MB/s", "2 MB/s", "5 MB/s"};
        LinearLayout lr = wrapRow();
        for (int i = 0; i < lims.length; i++) {
            final long v = lims[i];
            lr.addView(Ui.chip(a, ln[i], Prefs.limit() == v, x -> { Prefs.limit(v); build(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 8));
        }
        dl.addView(scroll(lr), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 6));
        dl.addView(sw(T.s("s_wifi"), T.s("s_wifi_hint"), Prefs.wifiOnly(), v -> { Prefs.wifiOnly(v); Hub.kick(); }));
        dl.addView(sw(T.s("s_bg"), T.s("s_bg_hint"), Prefs.background(), Prefs::background));
        dl.addView(sw(T.s("s_clip"), T.s("s_clip_hint"), Prefs.clipboard(), Prefs::clipboard));

        // শেষ হলে
        LinearLayout done = section(T.s("s_done"));
        done.addView(sw(T.s("s_notify"), null, Prefs.notifyWhenDone(), Prefs::notifyWhenDone));
        done.addView(sw(T.s("s_open"), null, Prefs.openWhenDone(), Prefs::openWhenDone));
        done.addView(sw(T.s("s_vibrate"), null, Prefs.vibrate(), Prefs::vibrate));
        done.addView(sw(T.s("s_stats"), T.s("s_stats_hint"), Prefs.stats(), Prefs::stats));

        // ভিডিও
        LinearLayout vid = section(T.s("s_video"));
        vid.addView(label(T.s("s_quality"), T.s("s_quality_hint")));
        LinearLayout qr = wrapRow();
        String[] qk = {"ask", "best", "1080", "720", "480", "audio"};
        String[] qn = {T.s("q_ask"), T.s("q_best"), "1080p", "720p", "480p", T.s("q_audio")};
        for (int i = 0; i < qk.length; i++) {
            final String k = qk[i];
            qr.addView(Ui.chip(a, qn[i], k.equals(Prefs.quality()), x -> { Prefs.quality(k); build(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 8));
        }
        vid.addView(scroll(qr), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 10));
        vid.addView(Ui.text(a, T.s("s_sites"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        LinearLayout yr = Ui.row(a);
        ytInfo = Ui.text(a, ytText(), 12.5f, Pal.sub, false);
        yr.addView(ytInfo, Ui.lpw(1));
        yr.addView(Ui.button(a, Icon.REFRESH, T.s("update"), 2, v -> updateYt()), Ui.lp(Ui.WRAP, Ui.WRAP));
        vid.addView(yr);

        // অ্যাপ
        LinearLayout ab = section(T.s("s_about"));
        String ver = "1.0";
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        ab.addView(Ui.text(a, "SmartDM " + ver + " • Mohammadia Digital", 13.5f, Pal.text, false));
        ab.addView(Ui.text(a, T.s("s_folder"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 10));
        ab.addView(Ui.button(a, Icon.GLOBE, T.s("check_update"), 2, v -> checkApp()), Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    String ytText() {
        if (!Hub.ytDone) return T.s("yt_loading");
        if (!Hub.ytReady) return T.s("err_yt_init") + (Hub.ytError != null ? ": " + Hub.ytError : "");
        String v = "";
        try { v = YoutubeDL.getInstance().versionName(a); } catch (Throwable ignored) { }
        return T.s("yt_engine") + " " + (v == null ? "" : v);
    }

    // নতুন ভার্সন: নিজের ওয়েবসাইট (Cloudflare R2) থেকে দেখা ও নামানো, GitHub নয়
    static final String SITE = "https://smartdm.sksobuj7171.workers.dev";

    static boolean newer(String x, String y) {
        String[] p = x.replaceFirst("^v", "").split("\\."), q = (y == null ? "0" : y).replaceFirst("^v", "").split("\\.");
        for (int k = 0; k < 3; k++) {
            long m = k < p.length ? num(p[k]) : 0, n = k < q.length ? num(q[k]) : 0;
            if (m != n) return m > n;
        }
        return false;
    }

    static long num(String s) { try { return Long.parseLong(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; } }

    void checkApp() {
        Ui.toast(a, T.s("app_checking"));
        final String path = android.os.Build.SUPPORTED_64_BIT_ABIS.length > 0 ? "/api/android" : "/api/android32";
        new Thread(() -> {
            String latest = "";
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(SITE + path + "?check").openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(10000);
                if (c.getResponseCode() == 200) {
                    java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096]; int r; while ((r = in.read(buf)) > 0) bo.write(buf, 0, r); in.close();
                    org.json.JSONObject j = new org.json.JSONObject(bo.toString("UTF-8"));
                    if (j.optBoolean("ok")) latest = j.optString("version", "");
                }
                c.disconnect();
            } catch (Exception ignored) { }
            String mine = "0";
            try { mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) { }
            final String l = latest, me = mine;
            a.runOnUiThread(() -> {
                if (l.isEmpty()) { open(SITE); return; }
                if (!newer(l, me)) { Ui.toast(a, T.s("app_latest")); return; }
                Ui.toast(a, T.s("app_new") + " " + l);
                open(SITE + path);
            });
        }).start();
    }

    void open(String u) { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception ignored) { } }

    void updateYt() {
        ytInfo.setText(T.s("yt_updating"));
        new Thread(() -> {
            String msg;
            try {
                if (!Hub.waitYt(60000)) throw new Exception(T.s("err_yt_init"));
                YoutubeDL.UpdateStatus s = YoutubeDL.getInstance().updateYoutubeDL(a, YoutubeDL.UpdateChannel._STABLE);
                Prefs.ytUpdated(System.currentTimeMillis());
                msg = s == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ? T.s("yt_latest") : T.s("yt_updated");
            } catch (Throwable e) {
                msg = T.s("yt_update_fail") + ": " + e.getMessage();
            }
            final String m = msg;
            a.runOnUiThread(() -> { ytInfo.setText(ytText()); Ui.toast(a, m); });
        }).start();
    }

    LinearLayout section(String title) {
        TextView t = Ui.one(a, title.toUpperCase(), 12, Pal.accent, true);
        t.setLetterSpacing(0.06f);
        root.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 6, 0, 8));
        LinearLayout c = Ui.card(a);
        root.addView(c, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));
        return c;
    }

    View label(String title, String hint) {
        LinearLayout l = Ui.col(a);
        l.addView(Ui.text(a, title, 14.5f, Pal.text, true));
        if (hint != null) l.addView(Ui.text(a, hint, 12.5f, Pal.sub, false));
        return l;
    }

    interface Pick<T2> { void on(T2 v); }

    LinearLayout wrapRow() { return Ui.row(a); }

    View scroll(View inner) {
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        inner.setPadding(0, Ui.dp(4), 0, Ui.dp(2));
        h.addView(inner);
        return h;
    }

    View choices(String[] keys, String[] names, String cur, Pick<String> p) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.card2, 14, Pal.stroke, 1));
        r.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        for (int i = 0; i < keys.length; i++) {
            final String k = keys[i];
            boolean on = k.equals(cur);
            LinearLayout b = Ui.row(a);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(6), Ui.dp(9), Ui.dp(6), Ui.dp(9));
            if (k.equals("dark") || k.equals("light")) {
                b.addView(Ui.icon(a, k.equals("dark") ? Icon.MOON : Icon.SUN, on ? Pal.onAccent : Pal.sub, 17), Ui.margins(Ui.lp(Ui.dp(17), Ui.dp(17)), 0, 0, 6, 0));
            }
            b.addView(Ui.one(a, names[i], 14, on ? Pal.onAccent : Pal.text, on));
            b.setBackground(on ? Ui.round(Pal.accent, 11) : Ui.round(0x00000000, 11));
            Ui.press(b, 11);
            b.setOnClickListener(v -> { if (!k.equals(cur)) p.on(k); });
            r.addView(b, Ui.lpw(1));
        }
        return r;
    }

    View numbers(int[] vals, int cur, Pick<Integer> p) {
        LinearLayout r = Ui.row(a);
        for (int v : vals) {
            r.addView(Ui.chip(a, String.valueOf(v), v == cur, x -> p.on(v)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        return scroll(r);
    }

    View sw(String title, String hint, boolean on, Pick<Boolean> p) {
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(10), 0, Ui.dp(4));
        r.addView(label(title, hint), Ui.lpw(1));
        r.addView(Ui.toggle(a, on, (b, v) -> p.on(v)));
        return r;
    }
}
