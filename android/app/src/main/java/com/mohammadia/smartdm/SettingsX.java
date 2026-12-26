package com.mohammadia.smartdm;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

/** সেটিংসের নতুন অংশ: ডেটার হিসাব ও সীমা, রাতের সময়, চার্জ/ব্যাটারি, আর পিসি যুক্ত করা */
final class SettingsX {
    static void build(TabSettings s) {
        MainActivity a = s.a;

        // ডেটা ও সময়
        LinearLayout d = s.section(T.s("s_data"));
        d.addView(s.label(T.s("s_usage"), Usage.line()));
        d.addView(Ui.gap(a, 12));
        d.addView(s.label(T.s("s_cap"), T.s("s_cap_hint")));
        long[] caps = {0, 300, 500, 1024, 2048, 5120};
        String[] cn = {T.s("no_cap"), "300 MB", "500 MB", "1 GB", "2 GB", "5 GB"};
        LinearLayout cr = s.wrapRow();
        for (int i = 0; i < caps.length; i++) {
            final long v = caps[i];
            cr.addView(Ui.chip(a, cn[i], PrefsX.capMb() == v, x -> { PrefsX.capMb(v); Hub.kick(); s.build(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 8));
        }
        d.addView(s.scroll(cr), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 6));

        d.addView(s.sw(T.s("s_night"), T.s("s_night_hint"), PrefsX.night(), v -> { PrefsX.night(v); Hub.kick(); s.build(); }));
        if (PrefsX.night()) {
            LinearLayout tr = Ui.row(a);
            tr.addView(Ui.chip(a, T.f("s_night_from", PrefsX.hm(PrefsX.nightFrom())), false, x -> pick(s, true)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
            tr.addView(Ui.chip(a, T.f("s_night_to", PrefsX.hm(PrefsX.nightTo())), false, x -> pick(s, false)));
            d.addView(tr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 4));
        }
        d.addView(s.sw(T.s("s_charge"), T.s("s_charge_hint"), PrefsX.chargeOnly(), v -> { PrefsX.chargeOnly(v); Hub.kick(); }));
        d.addView(s.sw(T.s("s_battery"), null, PrefsX.lowBattery(), v -> { PrefsX.lowBattery(v); Hub.kick(); }));

        // পিসি
        LinearLayout p = s.section(T.s("s_pc"));
        boolean linked = !PcLink.addr().isEmpty();
        p.addView(Ui.text(a, linked ? T.f("pc_linked", PrefsX.pcName() + " (" + PcLink.addr() + ")") : T.s("pc_none"), 13.5f, linked ? Pal.green : Pal.sub, false));
        p.addView(Ui.button(a, Icon.LINK, T.s("pc_scan"), linked ? 2 : 0, v -> scan(s)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));
        p.addView(Ui.button(a, 0, T.s("pc_manual"), 2, v -> manual(s)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
        if (linked) p.addView(Ui.button(a, Icon.TRASH, T.s("pc_forget"), 1, v -> { PcLink.forget(); s.build(); }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        // ব্রাউজার ও গোপনীয়তা: বিজ্ঞাপন বন্ধ, লগইন দিয়ে প্রাইভেট ভিডিও, গোপন ফোল্ডার
        LinearLayout b = s.section(T.s("s_browser"));
        b.addView(s.sw(T.s("s_adblock"), T.s("s_adblock_hint"), PrefsX.adblock(), v -> PrefsX.adblock(v)));
        b.addView(s.sw(T.s("s_login"), T.s("s_login_hint"), PrefsX.useLogin(), v -> PrefsX.useLogin(v)));
        b.addView(Ui.gap(a, 10));
        b.addView(s.label(T.s("s_vault"), T.f("s_vault_hint", Vault.ids().size())));

        // মিরর
        LinearLayout m = s.section(T.s("s_mirror"));
        m.addView(Ui.text(a, T.s("s_mirror_hint"), 12.5f, Pal.sub, false));
        m.addView(Ui.button(a, Icon.LINK, PrefsX.githubMirror().isEmpty() && PrefsX.hfMirror().isEmpty() ? T.s("s_mirror_set") : T.s("s_mirror_on"), 2, v -> mirrors(s)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        // কোন ব্রাউজারের পরিচয়ে ফাইল চাওয়া হবে
        LinearLayout u = s.section(T.s("s_profile"));
        u.addView(Ui.text(a, T.s("s_profile_hint"), 12.5f, Pal.sub, false));
        LinearLayout ur = s.wrapRow();
        String[] un = {T.s("s_profile_auto"), "Chrome", "Firefox", "Safari"};
        for (int i = 0; i < un.length; i++) {
            final String v = PrefsX.PROFILES[i];
            ur.addView(Ui.chip(a, un[i], PrefsX.profile().equals(v), x -> { PrefsX.profile(v); s.build(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 8));
        }
        u.addView(s.scroll(ur), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        // চ্যানেলের নতুন ভিডিও
        LinearLayout w = s.section(T.s("s_watch"));
        java.util.ArrayList<Watch.W> ws = Watch.list();
        if (ws.isEmpty()) w.addView(Ui.text(a, T.s("wa_none"), 13.5f, Pal.sub, false));
        for (Watch.W x : ws) {
            LinearLayout r = Ui.row(a);
            LinearLayout c = Ui.col(a);
            c.addView(Ui.one(a, x.title.isEmpty() ? x.url : x.title, 14, Pal.text, true));
            c.addView(Ui.one(a, T.f("wa_line", x.q.equals("best") ? T.s("q_best") : x.q.equals("mp3") ? T.s("q_mp3") : x.q + "p", x.last > 0 ? android.text.format.DateUtils.getRelativeTimeSpanString(x.last).toString() : "—"), 12, Pal.sub, false));
            r.addView(c, Ui.lpw(1));
            r.addView(Ui.iconBtn(a, Icon.TRASH, Pal.red, 38, v -> { Watch.remove(a, x.url); s.build(); }));
            w.addView(r, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 6));
        }
        if (!ws.isEmpty()) w.addView(Ui.button(a, Icon.REFRESH, T.s("wa_check_now"), 2, v -> {
            Ui.toast(a, T.s("wa_checking"));
            new Thread(() -> { int n = Watch.checkAll(); a.runOnUiThread(() -> { Ui.toast(a, T.f("wa_found", n)); s.build(); }); }, "watch-now").start();
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
        w.addView(Ui.text(a, T.s("wa_how"), 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 8, 0, 0));
    }

    static void pick(TabSettings s, boolean from) {
        int m = from ? PrefsX.nightFrom() : PrefsX.nightTo();
        new TimePickerDialog(s.a, (v, hh, mm) -> {
            if (from) PrefsX.nightFrom(hh * 60 + mm); else PrefsX.nightTo(hh * 60 + mm);
            Hub.kick();
            s.build();
        }, m / 60, m % 60, false).show();
    }

    static void scan(TabSettings s) {
        try {
            GmsBarcodeScannerOptions o = new GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build();
            GmsBarcodeScanner sc = GmsBarcodeScanning.getClient(s.a, o);
            sc.startScan()
                    .addOnSuccessListener(b -> {
                        String[] q = PcLink.parseQr(b.getRawValue());
                        if (q == null) { Ui.toast(s.a, T.s("pc_bad_qr")); return; }
                        pair(s, q[0], q[1], q[2], q[3]);
                    })
                    .addOnFailureListener(e -> { Ui.toast(s.a, T.s("pc_scan_fail")); manual(s); });
        } catch (Throwable e) {
            Ui.toast(s.a, T.s("pc_scan_fail"));
            manual(s);
        }
    }

    static void mirrors(TabSettings s) {
        MainActivity a = s.a;
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        EditText git = field(a, "GitHub: https://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText hf = field(a, "HuggingFace: https://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        git.setText(PrefsX.githubMirror());
        hf.setText(PrefsX.hfMirror());
        box.addView(git);
        box.addView(hf, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        new AlertDialog.Builder(a)
                .setTitle(T.s("s_mirror"))
                .setView(box)
                .setPositiveButton(T.s("ok"), (dlg, w) -> {
                    String g = git.getText().toString().trim(), h = hf.getText().toString().trim();
                    PrefsX.mirrors(g.startsWith("https://") ? g : "", h.startsWith("https://") ? h : "");   // শুধু https
                    s.build();
                })
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    static void manual(TabSettings s) {
        MainActivity a = s.a;
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        EditText addr = field(a, T.s("pc_addr"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText code = field(a, T.s("pc_code"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        box.addView(addr);
        box.addView(code, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        new AlertDialog.Builder(a)
                .setTitle(T.s("pc_manual"))
                .setView(box)
                .setPositiveButton(T.s("ok"), (dlg, w) -> pair(s, addr.getText().toString(), "6801", code.getText().toString(), ""))
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    static EditText field(MainActivity a, String hint, int type) {
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setInputType(type);
        return e;
    }

    static void pair(TabSettings s, String addrs, String port, String code, String name) {
        Ui.toast(s.a, T.s("checking"));
        new Thread(() -> {
            String err = PcLink.pair(addrs, port, code, name);
            s.a.runOnUiThread(() -> { Ui.toast(s.a, err == null ? T.s("pc_ok") : err); s.build(); });
        }, "pc-pair").start();
    }

    private SettingsX() { }
}
