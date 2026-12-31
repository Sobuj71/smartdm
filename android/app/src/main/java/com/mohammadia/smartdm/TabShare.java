package com.mohammadia.smartdm;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** পাঠান / নিন ট্যাব: কাছের ফোন বা পিসির সাথে ফাইল, আর পিসিতে লিংক পাঠানোর জোড়া */
public class TabShare {
    static final int REQ = 7391;
    final MainActivity a;
    final ScrollView view;
    private final LinearLayout root;
    private int mode;   // 0 = শুরু, 1 = নিন, 2 = পাঠান
    private LinearLayout panels;
    private int seenSessions;
    private boolean builtReceiving;
    private List<Share.Peer> peers;
    private boolean searching;

    public TabShare(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        root = Ui.col(a);
        root.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(24));
        view.addView(root);
        mode = Share.receiving() || Share.closed ? 1 : 0;
        build();
    }

    private static LinearLayout.LayoutParams row(float top) { return Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, top, 0, 0); }

    private LinearLayout card(String title, String hint) {
        LinearLayout c = Ui.card(a);
        if (title != null) c.addView(Ui.text(a, title, 15.5f, Pal.text, true));
        if (hint != null) c.addView(Ui.text(a, hint, 12.5f, Pal.sub, false), row(2));
        root.addView(c, row(12));
        return c;
    }

    void build() {
        root.removeAllViews();
        panels = null;
        builtReceiving = Share.receiving();
        root.addView(Ui.one(a, T.s("sh_title"), 22, Pal.text, true));
        root.addView(Ui.text(a, T.s("sh_sub"), 13, Pal.sub, false), row(2));

        LinearLayout modes = Ui.row(a);
        modes.addView(Ui.button(a, Icon.OPEN, T.s("sh_send"), mode == 2 ? 0 : 2, v -> open(2)), Ui.lpw(1));
        modes.addView(Ui.button(a, Icon.DOWNLOAD, T.s("sh_recv"), mode == 1 ? 0 : 2, v -> open(1)), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        root.addView(modes, row(14));

        // অগ্রগতি সবার ওপরে, যাতে স্ক্রল না করেই চোখে পড়ে
        panels = Ui.col(a);
        root.addView(panels);
        seenSessions = stamp();
        drawPanels();
        // বাতিলের বোতাম আলাদা: অগ্রগতির কার্ড বারবার নতুন করে আঁকা হয়, তার ভেতরে থাকলে চাপ ফসকে যেত
        if (Share.sending) root.addView(Ui.button(a, Icon.CLOSE, T.s("sh_cancel"), 1, v -> {
            for (Share.Session x : Share.sessions) if (!x.in) x.cancel = true;
        }), row(10));

        if (mode == 1) buildReceive(); else if (mode == 2) buildSend();
        buildPc();
        keepOn();
    }

    private void open(int m) {
        mode = m;
        if (m == 1 && !Share.receiving()) {
            // বন্ধের পর "আবার নিন": আগের কোডই থাকে
            try { Share.start(a, Share.closed ? Share.code : null); } catch (Exception e) { Ui.toast(a, T.s("sh_port")); mode = 0; }
        }
        build();
    }

    private void keepOn() {
        if (Share.receiving() || Share.sending) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void buildReceive() {
        List<String> ips = Share.addresses();
        LinearLayout c = card(Share.deviceName(), Share.receiving() ? T.s("sh_recv_hint") : null);
        if (!Share.receiving() && Share.closed) {
            c.addView(Ui.text(a, T.s("sh_closed"), 14, Pal.green, true), row(8));
            c.addView(Ui.button(a, Icon.DOWNLOAD, T.s("sh_again"), 0, v -> open(1)), row(10));
            return;
        }
        if (Share.receiving()) {
            if (ips.isEmpty()) c.addView(Ui.text(a, T.s("sh_no_net"), 13.5f, Pal.red, false), row(10));
            else {
                ImageView qr = new ImageView(a);
                Bitmap b = qr(Share.pairText());
                if (b != null) qr.setImageBitmap(b);
                LinearLayout center = Ui.col(a);
                center.setGravity(Gravity.CENTER_HORIZONTAL);
                center.addView(qr, Ui.lp(Ui.dp(220), Ui.dp(220)));
                c.addView(center, row(12));
                ArrayList<String> full = new ArrayList<>();
                for (String ip : ips) full.add(ip + ":" + Share.PORT);
                c.addView(Ui.text(a, T.s("sh_addr") + ": " + String.join("  /  ", full), 14, Pal.text, true), row(10));
                c.addView(Ui.text(a, T.s("sh_code") + ": " + Share.code.substring(0, 4) + "-" + Share.code.substring(4), 20, Pal.accent, true), row(4));
            }
            c.addView(Ui.button(a, Icon.CLOSE, T.s("sh_stop"), 1, v -> { Share.stop(); mode = 0; build(); }), row(12));
        }
        c.addView(Ui.button(a, 0, T.s("sh_hotspot"), 2, v -> hotspot()), row(8));
    }

    private void buildSend() {
        LinearLayout f = card(T.s("sh_step_files"), null);
        LinearLayout r1 = Ui.row(a), r2 = Ui.row(a);
        r1.addView(Ui.button(a, 0, T.s("sh_photos"), 2, v -> pick("image/*")), Ui.lpw(1));
        r1.addView(Ui.button(a, Icon.VIDEO, T.s("sh_videos"), 2, v -> pick("video/*")), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        r1.addView(Ui.button(a, Icon.MUSIC, T.s("sh_music"), 2, v -> pick("audio/*")), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        r2.addView(Ui.button(a, Icon.FOLDER, T.s("sh_files"), 2, v -> pick("*/*")), Ui.lpw(1));
        r2.addView(Ui.button(a, 0, T.s("sh_apps"), 2, v -> apps()), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        r2.addView(Ui.button(a, 0, "SmartDM", 2, v -> downloads()), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        f.addView(r1, row(10));
        f.addView(r2, row(8));
        if (!Share.picked.isEmpty()) {
            long total = 0;
            for (Share.Xfer x : Share.picked) total += Math.max(0, x.size);
            f.addView(Ui.text(a, T.f("sh_picked", Share.picked.size(), Fmt.size(total)), 13.5f, Pal.green, true), row(10));
            f.addView(Ui.button(a, Icon.TRASH, T.s("sh_clear"), 1, v -> { if (!Share.sending) { Share.picked.clear(); build(); } }), row(8));
        }

        LinearLayout p = card(T.s("sh_step_peer"), T.s("sh_step_peer_hint"));
        p.addView(Ui.button(a, Icon.LINK, T.s("pc_scan"), 0, v -> scan()), row(10));
        p.addView(Ui.button(a, Icon.SEARCH, T.s(searching ? "sh_searching" : "sh_find"), 2, v -> search()), row(8));
        if (peers != null && !searching) {
            if (peers.isEmpty()) p.addView(Ui.text(a, T.s("sh_none_found"), 12.5f, Pal.sub, false), row(6));
            for (Share.Peer d : peers) p.addView(Ui.button(a, 0, d.name + (d.kind.equals("phone") ? "" : " (PC)"), 2, v -> manual(d.addr)), row(6));
        }
        p.addView(Ui.button(a, 0, T.s("pc_manual"), 2, v -> manual("")), row(8));
        p.addView(Ui.button(a, 0, T.s("sh_hotspot"), 2, v -> hotspot()), row(8));
    }

    /** পিসিতে লিংক পাঠানোর জোড়া (আগে সেটিংসে ছিল) */
    private void buildPc() {
        boolean linked = !PcLink.addr().isEmpty();
        LinearLayout p = card(T.s("sh_links"), linked ? null : T.s("sh_links_hint"));
        if (linked) {
            p.addView(Ui.text(a, T.f("pc_linked", PrefsX.pcName() + " (" + PcLink.addr() + ")"), 13.5f, Pal.green, false), row(4));
            p.addView(Ui.button(a, Icon.TRASH, T.s("pc_forget"), 1, v -> { PcLink.forget(); build(); }), row(8));
        } else {
            p.addView(Ui.button(a, Icon.LINK, T.s("pc_scan"), 2, v -> scanLink()), row(10));
            p.addView(Ui.button(a, 0, T.s("pc_manual"), 2, v -> linkManual()), row(8));
        }
    }

    private static int stamp() { return Share.sessions.isEmpty() ? 0 : System.identityHashCode(Share.sessions.get(0)); }

    /** চলার সময় অগ্রগতি (MainActivity-র টিকার থেকে) */
    void refresh() {
        if (panels == null) return;
        if (stamp() != seenSessions) {   // নতুন পাঠানো বা নেওয়া শুরু হলো: ওপরে নিয়ে দেখানো
            seenSessions = stamp();
            view.scrollTo(0, 0);
        }
        if (builtReceiving != Share.receiving()) { build(); return; }   // সংযোগ নিজে বন্ধ হলো
        boolean live = false;
        for (Share.Session s : Share.sessions) {
            s.expire();
            live |= s.endedAt == 0;           // শেষ অবস্থাটা একবার আঁকা হবে
            if (s.finished()) s.millis();     // পর্দায় না থাকা পুরনো দফার জন্য বারবার আঁকা বন্ধ
        }
        if (live) drawPanels();
    }

    private void drawPanels() {
        panels.removeAllViews();
        boolean in = false, out = false;
        for (Share.Session s : Share.sessions) {   // দুই দিকের সবচেয়ে নতুনটা, আর যেগুলো এখনো চলছে
            boolean newest = s.in ? !in : !out;
            if (s.in) in = true; else out = true;
            if (newest || !s.finished()) panels.addView(panel(s), row(12));
        }
    }

    private android.widget.ProgressBar bar(float frac, int color) {
        android.widget.ProgressBar p = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(1000);
        p.setProgress(Math.round(frac * 1000));
        p.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
        p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Pal.track));
        return p;
    }

    private LinearLayout panel(Share.Session s) {
        LinearLayout c = Ui.card(a);
        boolean fin = s.finished();
        int failed = s.count(3), ok = s.count(2), total = s.files.size();
        long speed = fin ? 0 : s.speed(), ms = s.millis(), bytes = s.done(), all = s.total();
        int color = fin ? (failed == 0 ? Pal.green : Pal.red) : Pal.accent;

        LinearLayout head = Ui.row(a);
        String title = T.s(fin ? (failed > 0 ? (s.cancel ? "sh_cancelled" : "sh_partial") : s.in ? "sh_got_all" : "sh_done") : s.in ? "sh_receiving" : "sh_sending");
        head.addView(Ui.text(a, title, 15.5f, Pal.text, true), Ui.lpw(1));
        head.addView(Ui.one(a, (int) (s.frac() * 100) + "%", 24, color, true), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 10, 0, 0, 0));
        c.addView(head);
        if (s.peer != null && !s.peer.isEmpty()) c.addView(Ui.one(a, T.f(s.in ? "sh_from" : "sh_to", s.peer), 12.5f, Pal.sub, false));
        c.addView(bar(s.frac(), color), row(8));
        c.addView(Ui.text(a, T.f("sh_bytes", Fmt.size(bytes), Fmt.size(all)) + "  •  " + T.f("sh_count", ok, total), 14, Pal.text, true), row(6));
        String line;
        if (fin) line = T.f("sh_took", Fmt.time(Math.max(1, ms / 1000)), Fmt.speed(ms > 0 ? bytes * 1000 / ms : bytes));
        else line = speed > 0 ? Fmt.speed(speed) + "  •  " + T.f("sh_left", Fmt.time(Math.max(1, (all - bytes) / speed))) : T.s("sh_starting");
        c.addView(Ui.text(a, line, 13, Pal.sub, false), row(2));

        int shown = 0;
        for (Share.Xfer x : s.files) {
            if (shown++ >= 40) { c.addView(Ui.text(a, T.f("sh_more", total - 40), 12.5f, Pal.sub, false), row(6)); break; }
            LinearLayout r = Ui.row(a);
            r.addView(Ui.one(a, x.name, 13.5f, Pal.text, false), Ui.lpw(1));
            String st = x.state == 2 ? "✔ " + Fmt.size(Math.max(0, x.size))
                    : x.state == 3 ? T.s("sh_failed")
                    : x.state == 1 ? (x.size > 0 && x.done >= x.size ? T.s("sh_saving") : Fmt.size(x.done) + " / " + Fmt.size(Math.max(0, x.size)))
                    : T.s("sh_waiting") + (x.size > 0 ? " • " + Fmt.size(x.size) : "");
            r.addView(Ui.one(a, st, 12.5f, x.state == 3 ? Pal.red : x.state == 2 ? Pal.green : x.state == 1 ? Pal.accent : Pal.sub, false),
                    Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 10, 0, 0, 0));
            if (x.savedUri != null && x.savedUri.startsWith("content:")) r.setOnClickListener(v -> openFile(x));
            c.addView(r, row(10));
            if (x.state == 1) c.addView(bar(x.size > 0 ? Math.min(1f, x.done / (float) x.size) : 0, Pal.accent), row(3));
        }
        return c;
    }

    private void openFile(Share.Xfer x) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse(x.savedUri), Store.mimeOf(x.name, null));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, x.name));
        } catch (Exception e) { Ui.toast(a, e.getMessage()); }
    }

    private void hotspot() {
        try { a.startActivity(new Intent("android.settings.TETHER_SETTINGS")); }
        catch (Exception e) {
            try { a.startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    // ---------- ফাইল বাছা ----------

    private void pick(String type) {
        if (Share.sending) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(type);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { a.startActivityForResult(i, REQ); } catch (Exception e) { Ui.toast(a, e.getMessage()); }
    }

    void onPicked(Intent data) {
        ArrayList<Uri> got = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) got.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) got.add(data.getData());
        dropSent();
        for (Uri u : got) Share.picked.add(Share.item(a, u, null));
        mode = 2;
        build();
    }

    /** আগের পাঠানো শেষ হওয়া ফাইল নতুন বাছাইয়ে থাকে না */
    private void dropSent() {
        for (int i = Share.picked.size() - 1; i >= 0; i--) if (Share.picked.get(i).state == 2) Share.picked.remove(i);
    }

    private void choose(String title, List<String> names, java.util.function.Consumer<List<Integer>> done) {
        if (names.isEmpty()) { Ui.toast(a, T.s("sh_nothing")); return; }
        boolean[] on = new boolean[names.size()];
        new AlertDialog.Builder(a).setTitle(title)
                .setMultiChoiceItems(names.toArray(new String[0]), on, (d, i, v) -> on[i] = v)
                .setPositiveButton(T.s("ok"), (d, w) -> {
                    ArrayList<Integer> sel = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) sel.add(i);
                    dropSent();
                    done.accept(sel);
                    build();
                })
                .setNegativeButton(T.s("cancel"), null).show();
    }

    /** বসানো অ্যাপের APK; কয়েক টুকরোয় (split) বসানো অ্যাপ এভাবে পাঠানো যায় না, তাই তালিকায় নেই */
    private void apps() {
        if (Share.sending) return;
        ArrayList<String> names = new ArrayList<>();
        ArrayList<File> files = new ArrayList<>();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all = a.getPackageManager().queryIntentActivities(main, 0);
        java.util.Collections.sort(all, new ResolveInfo.DisplayNameComparator(a.getPackageManager()));
        for (ResolveInfo r : all) {
            android.content.pm.ApplicationInfo ai = r.activityInfo.applicationInfo;
            if (ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0) continue;
            if ((ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            File f = new File(ai.sourceDir);
            if (files.contains(f) || !f.canRead()) continue;
            names.add(String.valueOf(ai.loadLabel(a.getPackageManager())));
            files.add(f);
        }
        choose(T.s("sh_apps"), names, sel -> { for (int i : sel) Share.picked.add(Share.item(files.get(i), names.get(i) + ".apk")); });
    }

    /** SmartDM-এ নামানো ফাইল */
    private void downloads() {
        if (Share.sending) return;
        ArrayList<String> names = new ArrayList<>();
        ArrayList<Uri> uris = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE || it.finalUri == null || !it.finalUri.startsWith("content:")) continue;
            names.add(it.name);
            uris.add(Uri.parse(it.finalUri));
        }
        choose("SmartDM", names, sel -> { for (int i : sel) Share.picked.add(Share.item(a, uris.get(i), names.get(i))); });
    }

    // ---------- যন্ত্রের সাথে জোড়া ----------

    private void search() {
        if (searching) return;
        searching = true;
        build();
        new Thread(() -> {
            List<Share.Peer> found = Share.find();
            a.runOnUiThread(() -> { searching = false; peers = found; build(); });
        }, "share-search").start();
    }

    static final int REQ_QR = 7392;
    private static boolean qrForLink;   // স্ক্যানটা কীসের জন্য: লিংকের জোড়া, নাকি ফাইল পাঠানো

    private void scanQr(boolean forLink) {
        qrForLink = forLink;
        a.startActivityForResult(new Intent(a, ScanActivity.class), REQ_QR);
    }

    void onQr(int result, Intent data) {
        if (result == android.app.Activity.RESULT_CANCELED) return;   // ব্যবহারকারী ফিরে এসেছেন
        if (result != android.app.Activity.RESULT_OK || data == null) {
            Ui.toast(a, T.s(result == ScanActivity.RESULT_DENIED ? "sh_cam_denied" : "pc_scan_fail"));
            if (qrForLink) linkManual(); else manual("");
            return;
        }
        String[] q = PcLink.parseQr(data.getStringExtra("qr"));
        if (q == null) { Ui.toast(a, T.s("pc_bad_qr")); return; }
        if (qrForLink) link(q[0], q[1], q[2], q[3]); else sendTo(q);
    }

    /** QR-এর কয়েকটা ঠিকানার যেটায় সাড়া মেলে সেটায় পাঠানো */
    private void scan() {
        if (ready()) scanQr(false);
    }

    private void sendTo(String[] q) {
        new Thread(() -> {
            String[] addrs = q[0].split(",");
            String hit = addrs[0];
            for (String s : addrs) {
                try {
                    java.net.HttpURLConnection c = PcLink.open(PcLink.hostPort(s, q[1]), "/hello", q[2], "GET");
                    int st = c.getResponseCode();
                    c.disconnect();
                    if (st == 200) { hit = s; break; }
                } catch (Exception ignored) { }
            }
            String to = PcLink.hostPort(hit, q[1]);
            a.runOnUiThread(() -> send(to, q[2]));
        }, "share-qr").start();
    }

    private void scanLink() {
        scanQr(true);
    }

    private void link(String addrs, String port, String code, String name) {
        Ui.toast(a, T.s("checking"));
        new Thread(() -> {
            String err = PcLink.pair(addrs, port, code, name);
            a.runOnUiThread(() -> { Ui.toast(a, err == null ? T.s("pc_ok") : err); build(); });
        }, "pc-pair").start();
    }

    private void addrDialog(String title, String preset, java.util.function.BiConsumer<String, String> then) {
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        EditText addr = SettingsX.field(a, T.s("pc_addr"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText code = SettingsX.field(a, T.s("pc_code"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addr.setText(preset);
        box.addView(addr);
        box.addView(code, row(10));
        new AlertDialog.Builder(a).setTitle(title).setView(box)
                .setPositiveButton(T.s("ok"), (d, w) -> then.accept(addr.getText().toString().trim(), code.getText().toString()))
                .setNegativeButton(T.s("cancel"), null).show();
        (preset.isEmpty() ? addr : code).requestFocus();
    }

    private void manual(String preset) {
        if (!ready()) return;
        addrDialog(T.s("sh_send"), preset, this::send);
    }

    private void linkManual() {
        addrDialog(T.s("pc_manual"), "", (addr, code) -> link(addr, "6801", code, ""));
    }

    private boolean ready() {
        if (Share.sending) return false;
        dropSent();
        if (Share.picked.isEmpty()) { Ui.toast(a, T.s("sh_pick_first")); return false; }
        return true;
    }

    void send(String addr, String code) {
        if (!ready()) return;
        Share.sending = true;
        mode = 2;
        build();
        ArrayList<Share.Xfer> files = new ArrayList<>(Share.picked);
        new Thread(() -> {
            String err = Share.send(a.getApplicationContext(), addr, code, files);
            Log(err);
            a.runOnUiThread(() -> { Share.sending = false; Ui.toast(a, err == null ? T.s("sh_done") : err); build(); });
        }, "share-send").start();
    }

    private static void Log(String err) { android.util.Log.i("SmartDM", "SHARE send finished " + (err == null ? "ok" : err)); }

    private static Bitmap qr(String text) {
        try {
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 440, 440);
            int w = m.getWidth(), h = m.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        } catch (Exception e) {
            return null;
        }
    }
}
