package com.mohammadia.smartdm;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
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

import java.util.ArrayList;
import java.util.List;

/** পাঠান / নিন ট্যাব: কাছের ফোন বা পিসির সাথে ফাইল, আর পিসিতে লিংক পাঠানোর জোড়া */
public class TabShare {
    static final int REQ = 7391;
    final MainActivity a;
    final ScrollView view;
    private final LinearLayout root;
    private int mode;   // 0 = শুরু, 1 = নিন, 2 = পাঠান, 3 = ফাইল পাতা, 4 = ডিভাইস অ্যাক্সেস
    private int builtAccess, builtAsks;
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
        mode = (Share.receiving() && !Link.on()) || Share.closed ? 1 : 0;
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
        builtLinked = Link.on();
        builtAsking = Link.asking;
        builtDocs = Media.allowed(a, Media.DOCS);
        builtAccess = Access.version;
        builtAsks = Share.pending.size();
        AccessCore.Host acc = Access.host;
        if (acc != null && acc.ask != null && Share.pending.isEmpty()) mode = 4;
        else if (!Share.pending.isEmpty() && mode == 4) mode = 1;
        if (mode == 4) {
            buildAccess();
            keepOn();
            return;
        }
        boolean idle = !builtLinked && !builtAsking && !builtReceiving && !Share.sending && Share.sessions.isEmpty();
        // শুরুতে দুই ভাগ: ফাইল পাঠানো আর ডিভাইস অ্যাক্সেস, প্রতিটার আলাদা পাতা
        if (mode == 0 && idle) {
            buildHome();
            keepOn();
            return;
        }
        root.addView(Ui.button(a, 0, T.s("acc_back"), 2, v -> back()), Ui.lp(Ui.WRAP, Ui.WRAP));
        if (mode == 3 && idle) {
            buildStart();
            keepOn();
            return;
        }
        buildAsks();
        root.addView(Ui.one(a, T.s("sh_files_title"), 22, Pal.text, true), row(10));
        root.addView(Ui.text(a, T.s("sh_sub"), 13, Pal.sub, false), row(2));

        LinearLayout modes = Ui.row(a);
        modes.addView(Ui.button(a, Icon.OPEN, T.s("sh_send"), mode == 2 ? 0 : 2, v -> open(2)), Ui.lpw(1));
        modes.addView(Ui.button(a, Icon.DOWNLOAD, T.s("sh_recv"), mode == 1 ? 0 : 2, v -> open(1)), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        root.addView(modes, row(14));
        if (mode != 0 && !Share.sending && Share.sessions.isEmpty() && !Share.closed)
            root.addView(new Glass.Radar(a, mode == 2 ? Icon.SEARCH : Icon.DOWNLOAD), Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(150)), 0, 12, 0, 0));
        buildLink();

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
        batteryButton();
        keepOn();
    }

    /** চলমান কিছু থাকলে বন্ধ না করেই শুরুর পাতায় */
    private void back() {
        mode = 0;
        boolean busy = Share.receiving() || Share.sending || Link.on() || Link.asking;
        if (!busy) { Share.sessions.clear(); Share.closed = false; build(); return; }
        buildHome();
    }

    private void buildHome() {
        root.removeAllViews();
        panels = null;
        TextView title = Ui.one(a, T.s("sh_title"), 28, Pal.text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, row(24));
        LinearLayout f = card(T.s("sh_files_title"), T.s("sh_files_hint"));
        f.addView(Ui.button(a, Icon.OPEN, T.s("sh_files_title"), 0, v -> { mode = 3; build(); }), row(10));
        LinearLayout d = card(T.s("dev_title"), T.s("acc_hint"));
        d.addView(Ui.button(a, Icon.LINK, T.s("dev_title"), 0, v -> { mode = 4; build(); }), row(10));
        buildPc();
        Glass.enter(root);
    }

    /** কেউ ফাইল পাঠাতে চাইলে: নেব / নেব না */
    private void buildAsks() {
        for (Share.Ask k : Share.pending) {
            LinearLayout c = card(T.f("sh_take_title", k.from), k.count + " × " + Fmt.size(k.size) + "  •  " + k.first);
            c.addView(Ui.button(a, Icon.DOWNLOAD, T.s("sh_take_yes"), 0, v -> { Share.answer(k, true); build(); }), row(10));
            c.addView(Ui.button(a, Icon.CLOSE, T.s("sh_take_no"), 1, v -> { Share.answer(k, false); build(); }), row(8));
            break;
        }
    }

    // ---------- ডিভাইস অ্যাক্সেস ----------

    private List<Share.Peer> accPeers;
    private boolean accSearching;

    void accessOn() {
        mode = 4;
        if (!Access.allowed(a)) { Ui.toast(a, T.s("acc_need_files")); allowFiles(); build(); return; }
        try { Access.start(a); } catch (Exception e) { Ui.toast(a, T.s("sh_port")); }
        build();
    }

    private void allowFiles() {
        if (android.os.Build.VERSION.SDK_INT < 30) { a.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE}, 9); return; }
        allowDocs();
    }

    private boolean builtFiles;

    private void buildAccess() {
        root.addView(Ui.button(a, 0, T.s("acc_back"), 2, v -> { mode = 0; build(); }), Ui.lp(Ui.WRAP, Ui.WRAP));
        root.addView(Ui.one(a, T.s("dev_title"), 22, Pal.text, true), row(10));
        root.addView(Ui.text(a, T.s("acc_hint"), 13, Pal.sub, false), row(2));
        builtFiles = Access.allowed(a);
        AccessCore.Host h = Access.host;
        AccessCore.Ask ask = h == null ? null : h.ask;
        if (ask != null) {
            LinearLayout c = card(T.f("acc_ask", ask.name), T.f("acc_ask_code", Access.spaced(ask.sas)));
            c.addView(Ui.text(a, Access.spaced(ask.sas), 36, Pal.accent, true), row(8));
            c.addView(Ui.button(a, Icon.OPEN, T.s("acc_allow"), 0, v -> { h.answer(ask.id, true); build(); }), row(10));
            c.addView(Ui.button(a, Icon.CLOSE, T.s("acc_deny"), 1, v -> { h.answer(ask.id, false); build(); }), row(8));
        }
        if (h != null) for (AccessCore.Session s : h.sessions.values()) {
            LinearLayout c = card(T.s("acc_live"), T.f("acc_sees", s.name));
            c.addView(Ui.button(a, Icon.CLOSE, T.f("acc_cut", s.name), 1, v -> { h.end(s.id); build(); }), row(10));
        }

        LinearLayout me = card(T.s("acc_this"), T.s("acc_this_hint"));
        if (!builtFiles) {
            me.addView(Ui.text(a, T.s("acc_need_files"), 13, Pal.red, false), row(8));
            me.addView(Ui.button(a, Icon.FOLDER, T.s("acc_allow_files"), 0, v -> allowFiles()), row(8));
        } else if (h == null) me.addView(Ui.button(a, Icon.LINK, T.s("acc_on"), 0, v -> accessOn()), row(10));
        else {
            me.addView(Ui.text(a, T.f("acc_me", Share.deviceName() + "  •  " + String.join("  /  ", Share.addresses())), 14, Pal.text, true), row(8));
            me.addView(Ui.button(a, Icon.CLOSE, T.s("acc_off"), 1, v -> { Access.stop(); build(); }), row(10));
        }
        passwordCard();

        LinearLayout clip = card(T.s("acc_clip"), T.s("acc_clip_about"));
        android.widget.CheckBox on = new android.widget.CheckBox(a);
        on.setText(T.s("acc_clip_on"));
        on.setTextColor(Pal.text);
        on.setChecked(AccessStore.clipOn());
        on.setOnCheckedChangeListener((v, x) -> AccessStore.clipOn(x));
        clip.addView(on, row(6));
        clip.addView(Ui.button(a, Icon.OPEN, T.s("acc_clip_send"), 2, v -> Access.sendClip(a)), row(6));

        screenCard();
        cameraCard();
        phoneCard();

        LinearLayout other = card(T.s("acc_other"), T.s("acc_other_hint"));
        for (AccessCore.Client open : Access.clients) {
            other.addView(Ui.button(a, Icon.FOLDER, T.f("acc_open_now", open.name), 0, v -> a.startActivity(new Intent(a, AccessActivity.class).putExtra("link", Access.keyOf(open)))), row(10));
            other.addView(Ui.button(a, Icon.CLOSE, T.f("acc_close_one", open.name), 1, v -> { Access.disconnect(open); build(); }), row(6));
        }
        for (AccessStore.Saved s : AccessStore.saved()) {
            LinearLayout b = Ui.button(a, 0, s.name + " (" + s.addr + ")" + (s.password.isEmpty() ? "" : " 🔑"), 2, v -> openRemote(s.addr));
            b.setOnLongClickListener(v -> {
                new AlertDialog.Builder(a).setTitle(s.name).setPositiveButton(T.s("sh_forget"), (d, w) -> { AccessStore.forget(s.addr); build(); })
                        .setNegativeButton(T.s("cancel"), null).show();
                return true;
            });
            other.addView(b, row(6));
        }
        other.addView(Ui.button(a, Icon.SEARCH, T.s(accSearching ? "sh_searching" : "sh_find"), 2, v -> accessSearch()), row(8));
        if (accPeers != null && !accSearching) {
            if (accPeers.isEmpty()) other.addView(Ui.text(a, T.s("sh_none_found"), 12.5f, Pal.sub, false), row(6));
            for (Share.Peer p : accPeers) other.addView(Ui.button(a, 0, p.name + (p.kind.equals("phone") ? "" : " (PC)"), 2, v -> openRemote(p.addr)), row(6));
        }
        other.addView(Ui.button(a, 0, T.s("acc_manual"), 2, v -> {
            EditText e = SettingsX.field(a, T.s("acc_addr"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            LinearLayout box = Ui.col(a);
            box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
            box.addView(e);
            EditText pw = secretField(box, "");
            android.widget.CheckBox keep = new android.widget.CheckBox(a);
            keep.setText(T.s("acc_keep"));
            box.addView(keep);
            box.addView(Ui.text(a, T.s("acc_outside"), 12, Pal.sub, false));
            new AlertDialog.Builder(a).setTitle(T.s("acc_manual")).setView(box)
                    .setPositiveButton(T.s("ok"), (d, w) -> {
                        String to = e.getText().toString().trim();
                        if (!to.isEmpty()) a.startActivity(new Intent(a, AccessActivity.class).putExtra("addr", to).putExtra("pw", pw.getText().toString()).putExtra("keep", keep.isChecked()));
                    })
                    .setNegativeButton(T.s("cancel"), null).show();
        }), row(8));
        other.addView(Ui.button(a, 0, T.s("sh_hotspot"), 2, v -> hotspot()), row(8));
        batteryButton();
    }

    /** পাসওয়ার্ডের ঘর, "দেখান" টিকসহ */
    private EditText secretField(LinearLayout box, String text) {
        EditText e = SettingsX.field(a, T.s("acc_pw_hint"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setText(text);
        box.addView(e, row(10));
        android.widget.CheckBox show = new android.widget.CheckBox(a);
        show.setText(T.s("acc_show"));
        show.setOnCheckedChangeListener((v, on) -> e.setInputType(InputType.TYPE_CLASS_TEXT | (on ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD)));
        box.addView(show);
        return e;
    }

    private void passwordCard() {
        boolean set = !AccessStore.password().isEmpty();
        LinearLayout c = card(T.s("acc_pw"), set ? T.s("acc_pw_on") : T.s("acc_pw_off"));
        c.addView(Ui.text(a, T.s("acc_pw_about"), 12, Pal.sub, false), row(4));
        c.addView(Ui.button(a, Icon.LINK, T.s(set ? "acc_pw_change" : "acc_pw_set"), 2, v -> {
            LinearLayout box = Ui.col(a);
            box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
            EditText pw = secretField(box, AccessStore.password());
            new AlertDialog.Builder(a).setTitle(T.s("acc_pw")).setView(box)
                    .setPositiveButton(T.s("ok"), (d, w) -> setPassword(pw.getText().toString()))
                    .setNegativeButton(T.s("cancel"), null).show();
        }), row(8));
        if (set) c.addView(Ui.button(a, Icon.TRASH, T.s("acc_revoke_all"), 1, v -> {
            AccessStore.password("");
            if (Access.host != null) Access.host.revokeAll(null);
            build();
        }), row(8));
        org.json.JSONArray log = AccessStore.log();
        java.text.SimpleDateFormat when = new java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.US);
        for (int i = 0; i < log.length() && i < 5; i++) {
            org.json.JSONObject o = log.optJSONObject(i);
            c.addView(Ui.text(a, when.format(new java.util.Date(o.optLong("t"))) + " • " + o.optString("name") + " • " + T.s("acc_how_" + o.optString("how")), 12, Pal.sub, false), row(i == 0 ? 10 : 2));
        }
    }

    /** ফাঁকা দিলে পাসওয়ার্ড বন্ধ */
    private void setPassword(String p) {
        if (!p.isEmpty() && p.codePointCount(0, p.length()) < AccessCore.MIN_PASSWORD) { Ui.toast(a, T.s("acc_pw_weak")); return; }
        AccessStore.password(p);
        AccessCore.Host h = Access.host;
        if (h != null) new Thread(() -> {
            try { h.setPassword(p); } catch (Exception e) { Log.w("SmartDM", "ACCESS password " + e); }
        }).start();
        build();
    }

    /** এই ফোনের পর্দা দেখাতে আর চালাতে দেওয়া: দুটোই ব্যবহারকারী নিজে চালু করেন */
    private void screenCard() {
        LinearLayout c = card(T.s("scr_title"), T.s("scr_about"));
        if (Build.VERSION.SDK_INT >= 29) c.addView(Ui.text(a, T.s("scr_audio"), 12, Pal.sub, false), row(4));
        if (ScreenService.on()) c.addView(Ui.button(a, Icon.CLOSE, T.s("scr_stop"), 1, v -> { ScreenService.finish(); }), row(8));
        else c.addView(Ui.button(a, Icon.OPEN, T.s("scr_start"), 2, v -> {
            if (Access.host == null) Ui.toast(a, T.s("scr_need_access"));
            else a.startActivity(new Intent(a, ScreenAskActivity.class));
        }), row(8));
        if (ControlService.on != null) c.addView(Ui.text(a, T.s("scr_control_on"), 13, Pal.green, true), row(8));
        else {
            c.addView(Ui.button(a, Icon.LINK, T.s("scr_control"), 2, v -> {
                try { a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception e) { Ui.toast(a, e.getMessage()); }
            }), row(8));
            c.addView(Ui.text(a, T.s("scr_restricted"), 12, Pal.sub, false), row(4));
        }
    }

    private void cameraCard() {
        LinearLayout c = card(T.s("cam_title"), T.s("cam_about"));
        if (CameraService.on()) c.addView(Ui.button(a, Icon.CLOSE, T.s("cam_stop"), 1, v -> CameraService.finish()), row(8));
        else c.addView(Ui.button(a, Icon.OPEN, T.s("cam_start"), 2, v -> {
            if (Access.host == null) Ui.toast(a, T.s("scr_need_access"));
            else if (a.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 9);
                Ui.toast(a, T.s("cam_again"));
            } else CameraService.start(a);
        }), row(8));
    }

    private void phoneCard() {
        LinearLayout c = card(T.s("ph_title"), T.s("ph_about"));
        if (!AccessStore.phoneOn()) {
            c.addView(Ui.button(a, Icon.OPEN, T.s("ph_start"), 2, v -> { AccessStore.phoneOn(true); a.requestPermissions(PhoneBridge.PERMS, 10); build(); }), row(8));
            return;
        }
        c.addView(Ui.button(a, Icon.CLOSE, T.s("ph_stop"), 1, v -> { AccessStore.phoneOn(false); build(); }), row(8));
        for (String p : PhoneBridge.PERMS)
            if (!PhoneBridge.has(a, p)) {
                c.addView(Ui.button(a, Icon.LINK, T.s("ph_perms"), 2, v -> a.requestPermissions(PhoneBridge.PERMS, 10)), row(8));
                break;
            }
        if (PhoneBridge.notesAllowed(a)) c.addView(Ui.text(a, T.s("ph_notes_on"), 13, Pal.green, true), row(8));
        else c.addView(Ui.button(a, Icon.LINK, T.s("ph_notes"), 2, v -> {
            try { a.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { Ui.toast(a, e.getMessage()); }
        }), row(8));
        c.addView(Ui.text(a, T.s("scr_restricted"), 12, Pal.sub, false), row(4));
    }

    private void openRemote(String addr) {
        a.startActivity(new Intent(a, AccessActivity.class).putExtra("addr", addr));
    }

    private void accessSearch() {
        if (accSearching) return;
        accSearching = true;
        build();
        new Thread(() -> {
            List<Share.Peer> found = Share.find("SMARTDMA", AccessCore.FIND_PORT);
            a.runOnUiThread(() -> { accSearching = false; accPeers = found; build(); });
        }, "access-search").start();
    }

    private void buildStart() {
        TextView title = Ui.one(a, T.s("sh_files_title"), 28, Pal.text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, row(56));
        TextView sub = Ui.text(a, T.s("sh_sub"), 13.5f, Pal.sub, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, row(8));
        LinearLayout two = Ui.row(a);
        two.addView(new Glass.Round(a, Icon.OPEN, T.s("sh_send"), 120, v -> open(2)).view, Ui.lpw(1));
        two.addView(new Glass.Round(a, Icon.DOWNLOAD, T.s("sh_recv"), 120, v -> open(1)).view, Ui.lpw(1));
        root.addView(two, row(72));
        Glass.enter(root);
    }

    private boolean builtLinked, builtAsking;

    /** পিসির সাথে দুই দিকের সংযোগ */
    private void buildLink() {
        builtLinked = Link.on();
        builtAsking = Link.asking;
        builtDocs = Media.allowed(a, Media.DOCS);
        Link.Pc pc = Link.pc;
        if (Link.asking) card(T.s("sh_asking"), T.s("sh_asking_hint"));
        else if (pc != null) {
            LinearLayout c = card(T.f("sh_linked", pc.name), T.s("sh_link_sees"));
            c.addView(Ui.button(a, Icon.OPEN, T.s("sh_send_files"), 0, v -> { thenSend = true; pick(Media.PHOTOS); }), row(10));
            if (!Media.allowed(a, Media.DOCS)) c.addView(Ui.button(a, Icon.FOLDER, T.s("sh_allow_docs"), 2, v -> allowDocs()), row(8));
            c.addView(Ui.button(a, Icon.CLOSE, T.s("sh_unlink"), 1, v -> { Link.disconnect(); build(); }), row(8));
        }
    }

    /** পিসিকে ডকুমেন্ট দেখাতে Android-এর "সব ফাইল" অনুমতি; চালু করবেন ব্যবহারকারী নিজে */
    private void allowDocs() {
        if (android.os.Build.VERSION.SDK_INT < 30) { a.requestPermissions(Media.permissions(Media.DOCS), 9); return; }
        try { a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName()))); }
        catch (Exception e) {
            try { a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception x) { Ui.toast(a, x.getMessage()); }
        }
    }

    private boolean connectOnly, thenSend, builtDocs;

    /** পিসিতে অনুমতি চেয়ে যুক্ত হওয়া; বাছা ফাইল থাকলে তারপর পাঠানো */
    private void connect(String addr, String code, boolean sendAfter) {
        if (Link.asking) return;
        Link.asking = true;
        build();
        new Thread(() -> {
            String err = Link.connect(a.getApplicationContext(), addr, code);
            Log.i("SmartDM", "LINK result " + (err == null ? "ok" : err));
            a.runOnUiThread(() -> {
                build();
                if ("old".equals(err)) { if (sendAfter) send(addr, code); else Ui.toast(a, T.s("sh_old")); return; }
                if (err != null) { Ui.toast(a, err); return; }
                // ফোনের ছবি পিসিতে দেখাতে অনুমতি লাগে
                java.util.LinkedHashSet<String> need = new java.util.LinkedHashSet<>();
                for (String k : new String[]{Media.PHOTOS, Media.VIDEOS, Media.MUSIC})
                    if (!Media.allowed(a, k)) java.util.Collections.addAll(need, Media.permissions(k));
                if (!need.isEmpty()) a.requestPermissions(need.toArray(new String[0]), 9);
                if (sendAfter && !Share.picked.isEmpty()) send(addr, code);
            });
        }, "link-connect").start();
    }

    void testConnect(String addr, String code) { connect(addr, code, false); }

    void open(int m) {
        mode = m;
        if (m == 1 && !Share.receiving()) {
            // বন্ধের পর "আবার নিন": আগের কোডই থাকে
            try { Share.start(a, Share.closed ? Share.code : null); } catch (Exception e) { Ui.toast(a, T.s("sh_port")); mode = 0; }
        }
        build();
        if (m == 2 && !Share.sending) search();   // "পাঠান" চাপলেই কাছের যন্ত্র খোঁজা শুরু
    }

    private void keepOn() {
        if (Share.receiving() || Share.sending || Link.on()) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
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
            c.addView(Ui.button(a, 0, T.s("sh_new_code"), 2, v -> { Share.changeCode(); build(); }), row(8));
            c.addView(Ui.button(a, Icon.CLOSE, T.s("sh_stop"), 1, v -> { Link.disconnect(); Share.stop(); mode = 0; build(); }), row(12));
        }
        c.addView(Ui.button(a, 0, T.s("sh_hotspot"), 2, v -> hotspot()), row(8));
    }

    /** যাদের সাথে যুক্ত (পাঠানোর জন্য বেছে নেওয়া) */
    private final ArrayList<ShareLog.Dev> target = new ArrayList<>();
    private boolean checking;

    private void buildSend() {
        if (target.isEmpty()) buildConnect(); else buildFiles();
    }

    /** ধাপ ১: কার সাথে যুক্ত হবেন */
    private void buildConnect() {
        if (!Share.picked.isEmpty()) card(pickedLine(), null);
        buildSaved();
        LinearLayout p = card(T.s("sh_step_peer"), T.s("sh_step_peer_hint"));
        if (checking) p.addView(Ui.text(a, T.s("acc_connecting"), 14, Pal.accent, true), row(8));
        p.addView(Ui.button(a, Icon.LINK, T.s("sh_scan_connect"), 0, v -> scanQr(false)), row(10));
        p.addView(Ui.button(a, Icon.SEARCH, T.s(searching ? "sh_searching" : "sh_find"), 2, v -> search()), row(8));
        if (peers != null && !searching) {
            if (peers.isEmpty()) p.addView(Ui.text(a, T.s("sh_none_found"), 12.5f, Pal.sub, false), row(6));
            for (Share.Peer d : peers) p.addView(Ui.button(a, 0, d.name + (d.kind.equals("phone") ? "" : " (PC)"), 2, v -> manual(d.addr)), row(6));
        }
        p.addView(Ui.button(a, 0, T.s("pc_manual"), 2, v -> manual("")), row(8));
        p.addView(Ui.button(a, 0, T.s("sh_hotspot"), 2, v -> hotspot()), row(8));
    }

    private String pickedLine() {
        long total = 0;
        for (Share.Xfer x : Share.picked) total += Math.max(0, x.size);
        return T.f("sh_picked", Share.picked.size(), Fmt.size(total));
    }

    /** ধাপ ২ আর ৩: ফাইল বেছে পাঠান */
    private void buildFiles() {
        ArrayList<String> names = new ArrayList<>();
        for (ShareLog.Dev d : target) names.add(d.name.isEmpty() ? d.addr : d.name);
        LinearLayout who = card(T.f("sh_connected", String.join(", ", names)), null);
        if (!Share.sending) who.addView(Ui.button(a, Icon.CLOSE, T.s("sh_change"), 2, v -> { target.clear(); build(); }), row(8));

        LinearLayout f = card(T.s("sh_step_files"), null);
        f.addView(Ui.button(a, Icon.FOLDER, T.s("sh_pick_title"), 2, v -> pick(Media.PHOTOS)), row(10));
        LinearLayout r1 = Ui.row(a);
        r1.addView(Ui.button(a, 0, T.s("sh_photos"), 2, v -> pick(Media.PHOTOS)), Ui.lpw(1));
        r1.addView(Ui.button(a, Icon.VIDEO, T.s("sh_videos"), 2, v -> pick(Media.VIDEOS)), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        r1.addView(Ui.button(a, 0, T.s("sh_apps"), 2, v -> pick(Media.APPS)), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        f.addView(r1, row(8));
        if (!Share.picked.isEmpty()) {
            f.addView(Ui.text(a, pickedLine(), 13.5f, Pal.green, true), row(10));
            if (!Share.sending) {
                f.addView(Ui.button(a, Icon.OPEN, T.s("sh_send"), 0, v -> sendTo(target)), row(10));
                f.addView(Ui.button(a, Icon.TRASH, T.s("sh_clear"), 1, v -> { Share.picked.clear(); build(); }), row(8));
            }
        }
        buildMessage();
    }

    /** ঠিকানা আর কোড ঠিক আছে কিনা দেখে যুক্ত হওয়া */
    private void join(String addr, String code) {
        if (checking) return;
        checking = true;
        build();
        new Thread(() -> {
            Share.Target t = Share.reach(addr, code, null);
            a.runOnUiThread(() -> {
                checking = false;
                if (t.error != null) Ui.toast(a, t.error);
                else {
                    target.clear();
                    target.add(new ShareLog.Dev(t.hello.optString("pc", ""), t.hp, t.code));
                    mode = 2;
                }
                build();
            });
        }, "share-join").start();
    }

    private final java.util.LinkedHashSet<String> ticked = new java.util.LinkedHashSet<>();
    private String draft = "";

    /** আগের যন্ত্র: চাপলে বাছা হয় (একাধিকও), চেপে ধরলে ভুলে যায় */
    private void buildSaved() {
        ArrayList<ShareLog.Dev> devs = ShareLog.devices();
        if (devs.isEmpty()) return;
        LinearLayout c = card(T.s("sh_saved"), T.s("sh_saved_hint"));
        for (ShareLog.Dev d : devs) {
            boolean on = ticked.contains(d.name);
            LinearLayout b = Ui.button(a, 0, (on ? "✔ " : "") + d.name, on ? 0 : 2, v -> { if (!ticked.remove(d.name)) ticked.add(d.name); build(); });
            b.setOnLongClickListener(v -> {
                new AlertDialog.Builder(a).setTitle(d.name)
                        .setPositiveButton(T.s("sh_forget"), (x, w) -> { ShareLog.forget(d.name); ticked.remove(d.name); build(); })
                        .setNegativeButton(T.s("cancel"), null).show();
                return true;
            });
            c.addView(b, row(6));
        }
        if (ticked.isEmpty()) return;
        // ফাইল আগে থেকে বাছা থাকলে (অন্য অ্যাপ থেকে শেয়ার) সোজা পাঠানো
        if (!Share.picked.isEmpty()) c.addView(Ui.button(a, Icon.OPEN, T.f("sh_send_to", ticked.size()), 0, v -> sendTo(tickedDevs())), row(10));
        else c.addView(Ui.button(a, Icon.OPEN, T.s("sh_next"), 0, v -> { target.clear(); target.addAll(tickedDevs()); ticked.clear(); build(); }), row(10));
    }

    private ArrayList<ShareLog.Dev> tickedDevs() {
        ArrayList<ShareLog.Dev> out = new ArrayList<>();
        for (ShareLog.Dev d : ShareLog.devices()) if (ticked.contains(d.name)) out.add(d);
        return out;
    }

    /** বাছা সব যন্ত্রে একসাথে */
    private void sendTo(List<ShareLog.Dev> devs) {
        if (!ready()) return;
        ArrayList<ShareLog.Dev> to = new ArrayList<>(devs);
        target.clear();
        target.addAll(to);
        ticked.clear();
        Share.sending = true;
        build();
        ArrayList<Share.Xfer> files = new ArrayList<>(Share.picked);
        android.content.Context app = a.getApplicationContext();
        new Thread(() -> {
            String[] err = new String[to.size()];
            Thread[] t = new Thread[to.size()];
            for (int i = 0; i < t.length; i++) {
                int at = i;
                ShareLog.Dev d = to.get(i);
                ArrayList<Share.Xfer> mine = to.size() == 1 ? files : new ArrayList<>();   // প্রতিটা যন্ত্রের নিজের অগ্রগতি
                if (to.size() > 1) for (Share.Xfer x : files) mine.add(x.copy());
                t[i] = new Thread(() -> {
                    String e = Share.send(app, d.name.isEmpty() ? d.addr : Share.addressOf(d), d.code, mine);
                    err[at] = e == null ? null : to.size() == 1 ? e : d.name + ": " + e;
                }, "share-send-many");
                t[i].start();
            }
            String first = null;
            for (int i = 0; i < t.length; i++) {
                try { t[i].join(); } catch (InterruptedException ignored) { }
                if (first == null) first = err[i];
            }
            String msg = first;
            Log.i("SmartDM", "SHARE send finished " + (msg == null ? "ok" : msg));
            a.runOnUiThread(() -> {
                Share.sending = false;
                if (msg == null) for (Share.Xfer x : files) x.state = 2;
                Ui.toast(a, msg == null ? T.s("sh_done") : msg);
                build();
            });
        }, "share-many").start();
    }

    private void buildMessage() {
        LinearLayout c = card(T.s("sh_msg"), null);
        EditText e = SettingsX.field(a, T.s("sh_msg_hint"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setText(draft);
        e.setTextColor(Pal.text);   // কার্ডের ওপর, তাই থিমের রঙ নিজে দেওয়া
        e.setHintTextColor(Pal.sub);
        e.setSingleLine(false);
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int n, int f) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int n) { draft = s.toString(); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
        c.addView(e, row(8));
        c.addView(Ui.button(a, Icon.OPEN, T.s("sh_msg_send"), 2, v -> sendMessage()), row(8));
    }

    /** টিক দেওয়া যন্ত্রে, নইলে যুক্ত পিসিতে, নইলে ঠিকানা-কোড চেয়ে */
    private void sendMessage() {
        String text = draft.trim();
        if (text.isEmpty()) return;
        ArrayList<ShareLog.Dev> to = new ArrayList<>(target);
        Link.Pc pc = Link.pc;
        if (to.isEmpty() && pc != null) to.add(new ShareLog.Dev(pc.name, pc.addr, pc.code));
        if (to.isEmpty()) {
            addrDialog(T.s("sh_msg_send"), "", (addr, code) -> message(java.util.Collections.singletonList(new ShareLog.Dev("", addr, code)), text));
            return;
        }
        message(to, text);
    }

    private void message(List<ShareLog.Dev> to, String text) {
        android.content.Context app = a.getApplicationContext();
        new Thread(() -> {
            String first = null;
            for (ShareLog.Dev d : to) {
                String err = Share.sendText(app, d.name.isEmpty() ? d.addr : Share.addressOf(d), d.code, text);
                if (first == null) first = err;
            }
            String err = first;
            a.runOnUiThread(() -> {
                if (err == null) draft = "";
                Ui.toast(a, err == null ? T.s("sh_msg_sent") : err);
                build();
            });
        }, "share-message").start();
    }

    /** কিছু ফোন (iQOO, vivo) পেছনের অ্যাপ থামিয়ে দেয়; ব্যবহারকারী নিজে অনুমতি দিতে পারেন */
    private void batteryButton() {
        android.os.PowerManager pm = (android.os.PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(a.getPackageName())) return;
        root.addView(Ui.button(a, 0, T.s("keep_allow"), 2, v -> {
            try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); }
            catch (Exception e) { Ui.toast(a, e.getMessage()); }
        }), row(12));
    }

    /** আগের দেওয়া-নেওয়া: যন্ত্র বাছলে শুধু তার সাথে কথাবার্তার মতো */
    private void history(String only) {
        ArrayList<org.json.JSONObject> all = ShareLog.all(a);
        java.util.LinkedHashSet<String> peers = new java.util.LinkedHashSet<>();
        for (org.json.JSONObject o : all) if (!o.optString("peer").isEmpty()) peers.add(o.optString("peer"));
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(8));
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        AlertDialog dlg = new AlertDialog.Builder(a).setTitle(only.isEmpty() ? T.s("sh_msg") : only).setView(sv)
                .setPositiveButton(T.s("ok"), null)
                .setNegativeButton(T.s("sh_history_clear"), (d, w) -> { ShareLog.clear(a); build(); }).create();
        if (peers.size() > 1 || !only.isEmpty()) {
            if (!only.isEmpty()) box.addView(Ui.button(a, 0, T.s("sh_all"), 2, v -> { dlg.dismiss(); history(""); }), row(4));
            else for (String p : peers) box.addView(Ui.button(a, 0, p, 2, v -> { dlg.dismiss(); history(p); }), row(4));
        }
        java.text.SimpleDateFormat when = new java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.US);
        int shown = 0;
        for (int i = all.size() - 1; i >= 0 && shown < 60; i--) {   // নতুনটা ওপরে
            org.json.JSONObject o = all.get(i);
            if (o.optString("text").isEmpty() || !only.isEmpty() && !only.equals(o.optString("peer"))) continue;   // শুধু মেসেজ; ফাইল থাকে ডাউনলোড পাতায়
            shown++;
            boolean in = o.optBoolean("in");
            String text = o.optString("text"), name = o.optString("name"), uri = o.optString("uri");
            LinearLayout m = Ui.card(a);
            m.addView(Ui.text(a, (in ? "⬇ " : "⬆ ") + o.optString("peer") + " • " + when.format(new java.util.Date(o.optLong("t"))) + (o.optBoolean("ok") ? "" : " • " + T.s("sh_failed")), 11.5f, Pal.sub, false));
            m.addView(Ui.text(a, text.isEmpty() ? "📄 " + name + " • " + Fmt.size(o.optLong("size")) : text, 14, Pal.text, false), row(3));
            if (!text.isEmpty()) m.setOnClickListener(v -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SmartDM", text));
                Ui.toast(a, T.s("sh_copied"));
            });
            else if (in && uri.startsWith("content:")) {
                Share.Xfer x = new Share.Xfer(name.substring(name.lastIndexOf('/') + 1), o.optLong("size"));
                x.savedUri = uri;
                m.setOnClickListener(v -> openFile(x));
            }
            LinearLayout.LayoutParams lp = row(8);
            lp.leftMargin = Ui.dp(in ? 0 : 32);
            lp.rightMargin = Ui.dp(in ? 32 : 0);
            box.addView(m, lp);
        }
        if (shown == 0) box.addView(Ui.text(a, T.s("sh_history_none"), 13.5f, Pal.sub, false), row(8));
        dlg.show();
    }

    private int seenLog = ShareLog.version;

    /** অন্য অ্যাপ থেকে "Share" করা ফাইল */
    void shareIn(List<Share.Xfer> items) {
        if (Share.sending) { Ui.toast(a, T.s("sh_busy")); return; }
        Share.picked.clear();
        Share.picked.addAll(items);
        mode = 2;
        build();
        search();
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
        if (builtAsks != Share.pending.size() || builtAccess != Access.version || (mode == 4 && builtFiles != Access.allowed(a))) { build(); return; }
        if (panels == null) return;
        if (stamp() != seenSessions) {   // নতুন পাঠানো বা নেওয়া শুরু হলো: ওপরে নিয়ে দেখানো
            seenSessions = stamp();
            view.scrollTo(0, 0);
        }
        if (builtReceiving != Share.receiving() || builtLinked != Link.on() || builtAsking != Link.asking || (builtLinked && builtDocs != Media.allowed(a, Media.DOCS))) { build(); return; }   // সংযোগ নিজে বন্ধ হলো
        boolean live = false;
        for (Share.Session s : Share.sessions) {
            s.expire();
            live |= s.endedAt == 0;           // শেষ অবস্থাটা একবার আঁকা হবে
            if (s.finished()) s.millis();     // পর্দায় না থাকা পুরনো দফার জন্য বারবার আঁকা বন্ধ
        }
        if (live) drawPanels();
        if (seenLog != ShareLog.version) {   // নতুন মেসেজ এলে ইতিহাস খুলে দেখার জন্য
            seenLog = ShareLog.version;
            ArrayList<org.json.JSONObject> all = ShareLog.all(a);
            if (!all.isEmpty()) {
                org.json.JSONObject last = all.get(all.size() - 1);
                if (last.optBoolean("in") && !last.optString("text").isEmpty()) history(last.optString("peer"));
            }
        }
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

    private void pick(String kind) {
        if (Share.sending) return;
        dropSent();
        a.startActivityForResult(new Intent(a, PickActivity.class).putExtra("kind", kind), REQ);
    }

    void onPicked(Intent data) {
        boolean go = thenSend;
        thenSend = false;
        mode = 2;
        build();
        Link.Pc pc = Link.pc;
        if (go && pc != null && !Share.picked.isEmpty()) send(pc.addr, pc.code);
    }

    /** আগের পাঠানো শেষ হওয়া ফাইল নতুন বাছাইয়ে থাকে না */
    private void dropSent() {
        for (int i = Share.picked.size() - 1; i >= 0; i--) if (Share.picked.get(i).state == 2) Share.picked.remove(i);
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
        if (qrForLink) link(q[0], q[1], q[2], q[3]); else joinQr(q);
    }

    /** QR-এর কয়েকটা ঠিকানার যেটায় সাড়া মেলে সেটায় যুক্ত হওয়া */
    private void joinQr(String[] q) {
        new Thread(() -> {
            String[] addrs = q[0].split(",");
            String hit = addrs[0];
            for (String s : addrs) {
                if (Share.reach(PcLink.hostPort(s, q[1]), q[2], null).error == null) { hit = s; break; }
            }
            String to = PcLink.hostPort(hit, q[1]);
            a.runOnUiThread(() -> join(to, q[2]));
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
        addrDialog(T.s("sh_send"), preset, this::join);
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
            Log.i("SmartDM", "SHARE send finished " + (err == null ? "ok" : err));
            a.runOnUiThread(() -> { Share.sending = false; Ui.toast(a, err == null ? T.s("sh_done") : err); build(); });
        }, "share-send").start();
    }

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
