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
        dl.addView(Ui.gap(a, 14));
        dl.addView(label(T.s("sv_setting"), T.s("sv_setting_hint")));
        dl.addView(Ui.text(a, SaveDir.label(Prefs.saveDir()), 13.5f, Pal.accent, true), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 8));
        dl.addView(Ui.button(a, Icon.FOLDER, T.s("sv_pick"), 2, v -> SaveDir.pick(a)), Ui.lp(Ui.MATCH, Ui.WRAP));
        if (!Prefs.saveDir().isEmpty()) dl.addView(Ui.button(a, 0, T.s("sv_reset"), 2, v -> { Prefs.saveDir(""); build(); }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
        dl.addView(Ui.text(a, T.s("sv_note"), 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 8, 0, 0));
        SettingsX.build(this);   // ডেটা ও সময়, পিসি (SettingsX.java)

        // শেষ হলে
        LinearLayout done = section(T.s("s_done"));
        done.addView(sw(T.s("s_notify"), null, Prefs.notifyWhenDone(), Prefs::notifyWhenDone));
        done.addView(sw(T.s("s_open"), null, Prefs.openWhenDone(), Prefs::openWhenDone));
        done.addView(sw(T.s("zip_set"), T.s("zip_set_hint"), PrefsX.autoUnzip(), PrefsX::autoUnzip));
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

        // ব্রাউজার ও মিউজিক
        LinearLayout bm = section(T.s("s_brmu"));
        bm.addView(sw(T.s("s_bar_bottom"), T.s("s_bar_bottom_hint"), PrefsX.barBottom(), v -> { PrefsX.barBottom(v); a.tBr = null; }));
        bm.addView(sw(T.s("s_bar_compact"), T.s("s_bar_compact_hint"), PrefsX.barCompact(), v -> { PrefsX.barCompact(v); a.tBr = null; }));
        bm.addView(sw(T.s("s_autohide"), T.s("s_autohide_hint"), PrefsX.autoHide(), PrefsX::autoHide));
        bm.addView(sw(T.s("s_appmode"), T.s("s_appmode_hint"), PrefsX.appMode(), v -> { PrefsX.appMode(v); a.tBr = null; }));
        bm.addView(sw(T.s("s_pip"), T.s("s_pip_hint"), PrefsX.pip(), PrefsX::pip));
        bm.addView(sw(T.s("s_yt_premium"), T.s("s_yt_premium_hint"), PrefsX.ytPremium(), PrefsX::ytPremium));
        bm.addView(sw(T.s("s_data_saver"), T.s("s_data_saver_hint"), PrefsX.dataSaver(), PrefsX::dataSaver));
        bm.addView(sw(T.s("s_history"), T.s("s_history_hint"), PrefsX.keepHistory(), PrefsX::keepHistory));
        bm.addView(Ui.button(a, Icon.HISTORY, T.s("s_history_open"), 2, v -> a.startActivity(new Intent(a, HistoryActivity.class))), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));

        // অ্যাপ
        LinearLayout ab = section(T.s("s_about"));
        String ver = "1.0";
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        ab.addView(Ui.text(a, "SmartDM " + ver + " • Mohammadia Digital", 13.5f, Pal.text, false));
        ab.addView(Ui.gap(a, 10));
        ab.addView(Ui.button(a, Icon.GLOBE, T.s("check_update"), 2, v -> UpdateCheck.check(a, true)), Ui.lp(Ui.MATCH, Ui.WRAP));
        ab.addView(Ui.text(a, T.s("rs_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 8));
        ab.addView(Ui.button(a, Icon.FOLDER, T.s("rs_btn"), 2, v -> Restore.pick(a)), Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    String ytText() {
        if (!Hub.ytDone) return T.s("yt_loading");
        if (!Hub.ytReady) return T.s("err_yt_init") + (Hub.ytError != null ? ": " + Hub.ytError : "");
        String v = "";
        try { v = YoutubeDL.getInstance().versionName(a); } catch (Throwable ignored) { }
        return T.s("yt_engine") + " " + (v == null ? "" : v);
    }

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
