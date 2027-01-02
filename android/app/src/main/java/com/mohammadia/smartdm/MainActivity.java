package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import java.util.ArrayList;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** মূল স্ক্রিন: নিচে চারটা ট্যাব — ডাউনলোড, ব্রাউজার, পাঠান / নিন, সেটিংস (ক্রমিক নম্বর পুরনোই: ০, ১, ৫, ৩; ২ মানে ডাউনলোডের "কিউ") */
public class MainActivity extends Activity {
    FrameLayout content;
    TabDownloads tDl;
    TabBrowser tBr;
    TabSettings tSet;
    TabShare tSh;
    MiniPlayer mini;
    DoneBanner banner;
    View navBar;
    long selfStart;   // নিজের পাতা খোলার সময় (তখন ভাসমান ভিডিও নয়)
    static final int NAV_OFF = 0xFF5E5B72;
    static final int[] ORDER = {0, 1, 5, 3};   // নিচের সারিতে ট্যাবের ক্রম
    int tab;
    final LinearLayout[] navItems = new LinearLayout[6];
    final Handler h = new Handler(Looper.getMainLooper());
    boolean running;

    static boolean debuggable(Context c) { return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        testHooks(getIntent());
        h.post(() -> Access.restore(getApplicationContext()));
        Pal.apply(this);
        Pal.window(this);
        tab = b != null ? b.getInt("tab", 0) : getIntent().getIntExtra("tab", 0);
        build();
        select(tab);
        askPermissions();
        String ou = getIntent().getStringExtra("open_url");
        if (ou != null) h.post(() -> openUrl(ou));
        if (b == null) h.post(() -> shareIn(getIntent()));
        if (!debuggable(this)) UpdateCheck.check(this, false); // দিনে একবার সাইট থেকে নতুন ভার্সন দেখা
        if (!debuggable(this) || getIntent().getBooleanExtra("test_restore_offer", false)) h.postDelayed(() -> Restore.offerOnce(this), 1200);   // আবার বসানোর পর আগের ফাইল ফেরানোর প্রস্তাব, একবারই
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == SaveDir.REQ && res == RESULT_OK) {
            String t = SaveDir.accept(this, data);
            if (t != null) { Prefs.saveDir(t); if (tSet != null) tSet.build(); }
            return;
        }
        if (req == TabShare.REQ_QR) { if (tSh == null) select(5); tSh.onQr(res, data); return; }
        if (req == TabShare.REQ) { if (res == RESULT_OK) { if (tSh == null) select(5); tSh.onPicked(data); } return; }
        if (req == Restore.REQ && res == RESULT_OK) Restore.onResult(this, data, () -> { if (tDl != null) tDl.rebuild(); });
    }

    /** শুধু টেস্ট বিল্ডে: ইমুলেটরে স্ক্রিনশট নেওয়ার জন্য থিম/ভাষা/ট্যাব বদলানো */
    void testHooks(Intent i) {
        if (i == null || !debuggable(this)) return;
        if (i.hasExtra("test_update_url")) {   // আপডেট পরীক্ষা: নিজের পরীক্ষার সার্ভার থেকে
            UpdateCheck.site = i.getStringExtra("test_update_url");
            h.postDelayed(() -> UpdateCheck.check(this, true), 1500);
        }
        String th = i.getStringExtra("test_theme"), ln = i.getStringExtra("test_lang");
        if (th != null) Prefs.theme(th);
        if (ln != null) { Prefs.lang(ln); T.bn = !"en".equals(ln); }
        if (i.hasExtra("test_tab")) i.putExtra("tab", i.getIntExtra("test_tab", 0));
        if (i.getBooleanExtra("test_pause_all", false)) Hub.pauseAll();
        if (i.getBooleanExtra("test_resume_all", false)) Hub.resumeAll();
        if (i.getBooleanExtra("test_scan", false)) h.postDelayed(() -> startActivity(new Intent(this, ScanActivity.class)), 800);
        if (i.getBooleanExtra("test_qr_selftest", false)) {   // আঁকা QR, পাশ ফেরানো অবস্থায় (ক্যামেরার মতো), স্ক্যানার পড়তে পারে কিনা
            try {
                String want = "smartdm://pc?a=192.168.0.5,10.0.0.2&p=6801&t=ABCD2345&n=Test%20PC";
                com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter().encode(want, com.google.zxing.BarcodeFormat.QR_CODE, 400, 400);
                byte[] yuv = new byte[1280 * 720 * 3 / 2];
                java.util.Arrays.fill(yuv, (byte) 200);
                for (int y = 0; y < 400; y++) for (int x = 0; x < 400; x++) yuv[(160 + x) * 1280 + 800 - y] = (byte) (m.get(x, y) ? 20 : 235);
                android.util.Log.i("SmartDM", "SCAN selftest " + (want.equals(ScanActivity.decode(yuv, 1280, 720)) ? "ok" : "failed"));
            } catch (Exception e) { android.util.Log.i("SmartDM", "SCAN selftest failed " + e); }
        }
        if (i.hasExtra("test_share_receive")) {   // ঠিক করা কোডে "নিন" চালু
            Share.autoTake = debuggable(this) && !i.getBooleanExtra("test_share_ask", false);
            try { Share.start(this, i.getStringExtra("test_share_receive")); } catch (Exception e) { android.util.Log.i("SmartDM", "SHARE start failed " + e); }
        }
        if (i.getBooleanExtra("test_access_on", false)) h.postDelayed(() -> { select(5); tSh.accessOn(); }, 800);
        if (i.hasExtra("test_access_open")) { String to = i.getStringExtra("test_access_open"); h.postDelayed(() -> startActivity(new Intent(this, AccessActivity.class).putExtra("addr", to)), 800); }
        if (i.hasExtra("test_share_mode")) { int m = i.getIntExtra("test_share_mode", 0); h.postDelayed(() -> { select(5); tSh.open(m); }, 800); }
        if (i.hasExtra("test_link")) {   // "ঠিকানা|কোড": পিসির সাথে যুক্ত হওয়া
            String[] q = i.getStringExtra("test_link").split("\\|");
            h.postDelayed(() -> { select(5); tSh.testConnect(q[0], q[1]); }, 800);
        }
        if (i.hasExtra("test_picker")) {   // বাছার পাতা, প্রথম কয়েকটা বাছা
            String k = i.getStringExtra("test_picker");
            h.postDelayed(() -> startActivity(new Intent(this, PickActivity.class).putExtra("kind", k)), 600);
        }
        if (i.getBooleanExtra("test_apks", false)) new Thread(() -> {   // টুকরো অ্যাপের .apks বানানো ঠিক হয় কিনা
            try {
                java.io.File x = new java.io.File(getApplicationInfo().sourceDir), y = new java.io.File(getCacheDir(), "split.apk");
                try (java.io.OutputStream o = new java.io.FileOutputStream(y)) { o.write(new byte[5000]); }
                java.io.File z = Media.bundle(this, new java.io.File[]{x, y});
                try (java.util.zip.ZipFile f = new java.util.zip.ZipFile(z)) {
                    boolean ok = f.size() == 2 && f.getEntry(x.getName()).getSize() == x.length() && f.getEntry("split.apk").getSize() == 5000;
                    android.util.Log.i("SmartDM", "APKS selftest " + (ok ? "ok" : "failed"));
                }
                z.delete();
            } catch (Exception e) { android.util.Log.i("SmartDM", "APKS selftest failed " + e); }
        }).start();
        if (i.hasExtra("test_share_send")) {   // "ঠিকানা|কোড": নিজের বানানো দুটো ফাইল পাঠানো
            String[] q = i.getStringExtra("test_share_send").split("\\|");
            h.postDelayed(() -> {
                try {
                    Share.picked.clear();
                    for (String n : new String[]{"phone one.bin", "ছবি দুই.bin"}) {
                        java.io.File f = new java.io.File(getCacheDir(), n);
                        try (java.io.OutputStream o = new java.io.FileOutputStream(f)) { byte[] b = new byte[3 * 1024 * 1024]; for (int k = 0; k < b.length; k++) b[k] = (byte) (k * 31 + n.length()); o.write(b); }
                        Share.picked.add(Share.item(f, n));
                    }
                    select(5);
                    tSh.send(q[0], q[1]);
                } catch (Exception e) { android.util.Log.i("SmartDM", "SHARE test failed " + e); }
            }, 800);
        }
        if (i.hasExtra("test_pc_pair")) {   // "ঠিকানা১,ঠিকানা২|কোড": পিসির সাথে জোড়া দিয়ে একটা লিংক পাঠানো
            String[] q = i.getStringExtra("test_pc_pair").split("\\|");
            new Thread(() -> {
                String err = PcLink.pair(q[0], "6801", q[1], "");
                android.util.Log.i("SmartDM", "PCPAIR " + (err == null ? "ok " + PcLink.addr() : "failed: " + err));
                if (err == null) android.util.Log.i("SmartDM", "PCSEND " + PcLink.send("https://example.com/file.zip", "test", false));
            }, "test-pc").start();
        }
        if (i.hasExtra("test_search")) h.postDelayed(() -> SearchActivity.open(this, i.getStringExtra("test_search")), 400);
        if (i.getBooleanExtra("test_vault", false)) {   // গোপন ফোল্ডার পরীক্ষা: PIN 1234, শেষ হওয়া প্রথম ফাইলটা ভেতরে
            if (!Vault.hasPin()) Vault.setPin("1234");
            Vault.unlocked = true;
            for (Item x : Hub.snapshot()) if (x.status == Item.DONE && !Vault.has(x)) { Vault.moveIn(this, x, null); break; }
            h.postDelayed(() -> { if (tDl != null) tDl.types.pick(ListFilter.VAULT); }, 2500);
        }
        // মিউজিক আর ব্রাউজারের নতুন অংশের পরীক্ষা
        if (i.hasExtra("test_bar_bottom")) { PrefsX.barBottom(i.getBooleanExtra("test_bar_bottom", false)); tBr = null; }
        if (i.hasExtra("test_bar_compact")) { PrefsX.barCompact(i.getBooleanExtra("test_bar_compact", false)); tBr = null; }
        if (i.hasExtra("test_music_play")) { String u = i.getStringExtra("test_music_play"); h.postDelayed(() -> Music.playLink(this, u, ""), 600); }
        if (i.hasExtra("test_music_queue")) {   // কয়েকটা লিংক পরপর: পরের গান আগে থেকে তৈরি হয় কিনা দেখা
            ArrayList<Music.Track> l = new ArrayList<>();
            for (String u : i.getStringExtra("test_music_queue").split(",")) if (!u.trim().isEmpty()) l.add(Music.linkTrack(u.trim(), ""));
            h.postDelayed(() -> Music.play(this, l, 0), 600);
        }
        if (i.getBooleanExtra("test_music_video", false)) {   // এখন-চলছে পাতায় ভিডিও, তারপর হোম চাপলে ভাসমান জানালা
            String u = i.getStringExtra("test_video_url");
            PlayerService.videoMode = true;
            h.postDelayed(() -> Music.playLink(this, u, ""), 600);
        }
        if (i.getBooleanExtra("test_browser_pip", false)) h.postDelayed(() -> { if (tBr != null) tBr.enterPip(); }, 9000);
        if (i.getBooleanExtra("test_full", false)) h.postDelayed(() -> { if (tBr != null) tBr.full(true); }, 6000);
        if ("history".equals(i.getStringExtra("test_open"))) h.postDelayed(() -> startActivity(new Intent(this, HistoryActivity.class).putExtra("kind", i.getIntExtra("test_kind", 0))), 500);
        if ("nowplaying".equals(i.getStringExtra("test_open"))) h.postDelayed(() -> NowPlayingActivity.open(this), 500);
        if (i.hasExtra("test_pick_savedir")) { SaveDir.testStart = i.getStringExtra("test_pick_savedir"); h.postDelayed(() -> SaveDir.pick(this), 800); }
        if (i.getBooleanExtra("test_restore_pick", false)) h.postDelayed(() -> Restore.pick(this), 800);
        if (i.getBooleanExtra("test_read_done", false)) new Thread(() -> {   // সম্পন্ন ফাইলগুলো সত্যিই পড়া যায় কিনা
            for (Item it : Hub.snapshot()) {
                if (it.status != Item.DONE || it.finalUri == null) continue;
                long n = 0;
                try (java.io.InputStream in = getContentResolver().openInputStream(android.net.Uri.parse(it.finalUri))) {
                    byte[] b = new byte[65536]; int r;
                    while ((r = in.read(b)) > 0) n += r;
                } catch (Exception e) { n = -1; }
                android.util.Log.i("SmartDM", "READ name=" + it.name + " bytes=" + n + " size=" + it.total);
            }
        }).start();
        if (i.hasExtra("test_rename")) {   // "পুরনো নাম|নতুন নাম"
            String[] r = i.getStringExtra("test_rename").split("\\|");
            h.postDelayed(() -> { for (Item x : Hub.snapshot()) if (r.length == 2 && x.name.equals(r[0])) { Rename.run(this, x, r[1], () -> { if (tDl != null) tDl.rebuild(); }); break; } }, 600);
        }
        if (i.getBooleanExtra("test_open_detail", false)) {
            java.util.List<Item> all = Hub.snapshot();
            if (!all.isEmpty()) h.postDelayed(() -> startActivity(new Intent(this, DetailActivity.class).putExtra("id", all.get(0).id)), 400);
        }
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (debuggable(this) && (i.hasExtra("test_theme") || i.hasExtra("test_lang"))) {
            setIntent(i);
            testHooks(i);
            restartUi(i.getIntExtra("tab", 0));
            if (i.getStringExtra("open_url") != null) openUrl(i.getStringExtra("open_url"));
            return;
        }
        if (debuggable(this)) testHooks(i);
        if (shareIn(i)) return;
        if (i.getStringExtra("open_url") != null) { openUrl(i.getStringExtra("open_url")); return; }
        if (i.hasExtra("tab")) select(i.getIntExtra("tab", 0));
    }

    /** অন্য অ্যাপ থেকে "Share → SmartDM দিয়ে পাঠান": ফাইলগুলো শেয়ার ট্যাবে বাছা অবস্থায় */
    private boolean shareIn(Intent i) {
        String act = i.getAction();
        if (!Intent.ACTION_SEND.equals(act) && !Intent.ACTION_SEND_MULTIPLE.equals(act)) return false;
        if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        java.util.ArrayList<android.net.Uri> uris = new java.util.ArrayList<>();
        if (Intent.ACTION_SEND.equals(act)) {
            android.net.Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else {
            java.util.ArrayList<android.net.Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null) uris.addAll(l);
        }
        i.setAction(null);   // একবারই
        java.util.ArrayList<Share.Xfer> items = new java.util.ArrayList<>();
        // শুধু content: — file: দিয়ে কেউ যেন এই অ্যাপের নিজের ফাইল পাঠাতে না পারে
        for (android.net.Uri u : uris) if (u != null && "content".equals(u.getScheme()) && items.size() < 2000) items.add(Share.item(this, u, null));
        if (items.isEmpty()) return false;
        select(5);
        tSh.shareIn(items);
        return true;
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putInt("tab", tab); }

    void build() {
        LinearLayout root = Ui.col(this);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        if (banner == null) banner = new DoneBanner(this);
        else banner.detach();
        root.addView(banner.view);
        mini = new MiniPlayer(this);
        root.addView(mini.view);
        LinearLayout nav = Ui.row(this);
        navBar = nav;
        nav.setBackground(Ui.round(Pal.dark ? 0xFFF1F0F6 : 0xFFFFFFFF, 34));
        nav.setElevation(Ui.dp(8));
        nav.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        int[] icons = {Icon.DOWNLOAD, Icon.GLOBE, 0, Icon.GEAR, 0, Icon.SHARE};
        String[] names = {T.s("tab_downloads"), T.s("tab_browser"), null, T.s("tab_settings"), null, T.s("tab_share")};
        for (int i : ORDER) {
            final int k = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.dp(7), 0, Ui.dp(6));
            ImageView iv = new ImageView(this);
            iv.setTag("icon");
            it.addView(iv, Ui.lp(Ui.dp(21), Ui.dp(21)));
            TextView tv = Ui.one(this, names[i], 11.5f, NAV_OFF, false);
            tv.setTag("label");
            it.addView(tv, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 2, 0, 0));
            it.setTag(icons[i]);
            Ui.press(it, 28);
            it.setOnClickListener(v -> select(k));
            navItems[i] = it;
            nav.addView(it, Ui.lpw(1));
        }
        root.addView(nav, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 14, 4, 14, 10));
        setContentView(root);
    }

    void select(int k) {
        boolean queue = k == 2;
        if (k != 1 && k != 3 && k != 5) k = 0;
        boolean changed = k != tab || content.getChildCount() == 0;
        tab = k;
        content.removeAllViews();
        View v;
        switch (k) {
            case 1: if (tBr == null) tBr = new TabBrowser(this); v = tBr.view; break;
            case 3: if (tSet == null) tSet = new TabSettings(this); v = tSet.view; break;
            case 5: if (tSh == null) tSh = new TabShare(this); else tSh.build(); v = tSh.view; break;
            default:
                if (tDl == null) tDl = new TabDownloads(this);
                v = tDl.view;
                if (queue) tDl.setFilter(TabDownloads.QUEUE); else tDl.rebuild();
                tDl.refresh();
                break;
        }
        content.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        for (int i : ORDER) {
            boolean on = i == k;
            LinearLayout it = navItems[i];
            ImageView iv = it.findViewWithTag("icon");
            TextView tv = it.findViewWithTag("label");
            it.setBackground(on ? Ui.round(0xFF191726, 28) : null);
            Ui.press(it, 28);
            iv.setImageDrawable(new Icon((Integer) it.getTag(), on ? 0xFFFFFFFF : NAV_OFF));
            tv.setTextColor(on ? 0xFFFFFFFF : NAV_OFF);
            tv.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
        if (changed && k != 1) Glass.enter(v);
        if (mini != null) mini.refresh();
        if (k == 1 && tBr != null) tBr.onShown();
        else { chrome(true); Pal.window(this); }
    }

    /** ব্রাউজারে স্ক্রল করলে নিচের সারি আর ছোট প্লেয়ার লুকানো/দেখানো */
    void chrome(boolean show) {
        if (navBar == null) return;
        int v = show ? View.VISIBLE : View.GONE;
        navBar.setVisibility(v);
        if (mini != null) { mini.suppressed = !show; mini.refresh(); }
    }

    // ---------------- ভাসমান ছোট ভিডিও ----------------

    @Override public void startActivity(Intent i, Bundle o) {
        selfStart = android.os.SystemClock.uptimeMillis();
        super.startActivity(i, o);
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (android.os.SystemClock.uptimeMillis() - selfStart < 1500) return;   // নিজের অন্য পাতা খুলছে
        if (tab == 1 && tBr != null && tBr.wantsPip()) tBr.enterPip();
    }

    @Override public void onPictureInPictureModeChanged(boolean on, android.content.res.Configuration c) {
        super.onPictureInPictureModeChanged(on, c);
        if (tBr != null) tBr.onPip(on);
        chrome(!on && (tBr == null || !tBr.barsHidden));
        if (!on && !started && tBr != null) tBr.stopVideos();   // ছোট জানালাটা বন্ধ করা হলো
        android.util.Log.i("SmartDM", "PIP " + on);
    }

    boolean started;

    @Override protected void onStart() { super.onStart(); started = true; }

    @Override protected void onStop() {
        super.onStop();
        started = false;
        if (Pip.inPip(this) && tBr != null) tBr.stopVideos();
    }

    /** কোনো ঠিকানা ভেতরের ব্রাউজারে খোলা (হিস্টরি বা মিউজিক থেকে) */
    void openUrl(String url) {
        select(1);
        if (tBr != null) tBr.open(url);
    }

    /** থিম বা ভাষা বদলালে পুরো স্ক্রিন নতুন করে আঁকে */
    void restartUi(int toTab) {
        Pal.apply(this);
        Pal.window(this);
        banner = null;
        tDl = null; tBr = null; tSet = null; tSh = null;
        build();
        select(toTab);
    }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                if (tab == 0 && tDl != null) tDl.refresh();
                // কেউ ফাইল পাঠাতে বা ঢুকতে চাইলে শেয়ার পাতা সামনে আসে
                AccessCore.Host acc = Access.host;
                if (tab != 5 && (!Share.pending.isEmpty() || (acc != null && acc.ask != null))) select(5);
                if (tab == 5 && tSh != null) tSh.refresh();
                if (mini != null) mini.refresh();
                if (banner != null) banner.refresh();
            } catch (Exception ignored) { }
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        running = true;
        h.post(tick);
        UpdateCheck.resume(this);
    }

    @Override protected void onPause() { super.onPause(); running = false; }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f && tab == 1 && tBr != null) tBr.keepImmersive();
        if (f) checkClipboard();
    }

    void checkClipboard() {
        if (!Prefs.clipboard() || tDl == null) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            ClipData cd = cm.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) return;
            CharSequence t = cd.getItemAt(0).getText();
            String u = Sites.extract(t == null ? null : t.toString());
            if (u == null || u.equals(Prefs.lastClip()) || Hub.duplicate(u)) return;
            tDl.showClip(u);
        } catch (Exception ignored) { }
    }

    void askPermissions() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !Prefs.askedNotif()) {
            Prefs.askedNotif(true);
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 8);
        }
    }

    @Override public void onBackPressed() {
        if (tab == 0 && tDl != null && tDl.selecting) { tDl.stopSelect(); return; }
        if (tab == 1 && tBr != null && tBr.back()) return;
        if (tab != 0) { select(0); return; }
        super.onBackPressed();
    }
}
