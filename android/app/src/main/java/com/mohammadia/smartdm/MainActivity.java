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
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** মূল স্ক্রিন: নিচে চারটা ট্যাব — ডাউনলোড, ব্রাউজার, কিউ, সেটিংস */
public class MainActivity extends Activity {
    FrameLayout content;
    TabDownloads tDl;
    TabBrowser tBr;
    TabQueue tQ;
    TabSettings tSet;
    int tab;
    final LinearLayout[] navItems = new LinearLayout[4];
    final Handler h = new Handler(Looper.getMainLooper());
    boolean running;

    static boolean debuggable(Context c) { return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        testHooks(getIntent());
        Pal.apply(this);
        Pal.window(this);
        tab = b != null ? b.getInt("tab", 0) : getIntent().getIntExtra("tab", 0);
        build();
        select(tab);
        askPermissions();
        if (!debuggable(this)) UpdateCheck.check(this, false); // দিনে একবার সাইট থেকে নতুন ভার্সন দেখা
    }

    /** শুধু টেস্ট বিল্ডে: ইমুলেটরে স্ক্রিনশট নেওয়ার জন্য থিম/ভাষা/ট্যাব বদলানো */
    void testHooks(Intent i) {
        if (i == null || !debuggable(this)) return;
        String th = i.getStringExtra("test_theme"), ln = i.getStringExtra("test_lang");
        if (th != null) Prefs.theme(th);
        if (ln != null) { Prefs.lang(ln); T.bn = !"en".equals(ln); }
        if (i.hasExtra("test_tab")) i.putExtra("tab", i.getIntExtra("test_tab", 0));
        if (i.getBooleanExtra("test_pause_all", false)) Hub.pauseAll();
        if (i.getBooleanExtra("test_resume_all", false)) Hub.resumeAll();
        if (i.hasExtra("test_search")) h.postDelayed(() -> SearchActivity.open(this, i.getStringExtra("test_search")), 400);
        if (i.getBooleanExtra("test_vault", false)) {   // গোপন ফোল্ডার পরীক্ষা: PIN 1234, শেষ হওয়া প্রথম ফাইলটা ভেতরে
            if (!Vault.hasPin()) Vault.setPin("1234");
            Vault.unlocked = true;
            for (Item x : Hub.snapshot()) if (x.status == Item.DONE && !Vault.has(x)) { Vault.moveIn(this, x, null); break; }
            h.postDelayed(() -> { if (tDl != null) tDl.types.pick(ListFilter.VAULT); }, 2500);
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
            return;
        }
        if (debuggable(this)) testHooks(i);
        if (i.hasExtra("tab")) select(i.getIntExtra("tab", 0));
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putInt("tab", tab); }

    void build() {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Pal.bg);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        root.addView(Ui.hline(this));
        LinearLayout nav = Ui.row(this);
        nav.setBackgroundColor(Pal.dark ? Pal.bg2 : Pal.card);
        nav.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        int[] icons = {Icon.DOWNLOAD, Icon.GLOBE, Icon.QUEUE, Icon.GEAR};
        String[] names = {T.s("tab_downloads"), T.s("tab_browser"), T.s("tab_queue"), T.s("tab_settings")};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
            ImageView iv = new ImageView(this);
            iv.setTag("icon");
            it.addView(iv, Ui.lp(Ui.dp(26), Ui.dp(26)));
            TextView tv = Ui.one(this, names[i], 12, Pal.sub, false);
            tv.setTag("label");
            it.addView(tv, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 3, 0, 0));
            it.setTag(icons[i]);
            Ui.press(it, 14);
            it.setOnClickListener(v -> select(k));
            navItems[i] = it;
            nav.addView(it, Ui.lpw(1));
        }
        root.addView(nav);
        setContentView(root);
    }

    void select(int k) {
        tab = k;
        content.removeAllViews();
        View v;
        switch (k) {
            case 1: if (tBr == null) tBr = new TabBrowser(this); v = tBr.view; break;
            case 2: if (tQ == null) tQ = new TabQueue(this); v = tQ.view; tQ.refresh(); break;
            case 3: if (tSet == null) tSet = new TabSettings(this); v = tSet.view; break;
            default: if (tDl == null) tDl = new TabDownloads(this); v = tDl.view; tDl.rebuild(); tDl.refresh(); break;
        }
        content.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        for (int i = 0; i < 4; i++) {
            boolean on = i == k;
            LinearLayout it = navItems[i];
            ImageView iv = it.findViewWithTag("icon");
            TextView tv = it.findViewWithTag("label");
            iv.setImageDrawable(new Icon((Integer) it.getTag(), on ? Pal.accent : Pal.sub, on && i == 0));
            tv.setTextColor(on ? Pal.accent : Pal.sub);
        }
    }

    /** থিম বা ভাষা বদলালে পুরো স্ক্রিন নতুন করে আঁকে */
    void restartUi(int toTab) {
        Pal.apply(this);
        Pal.window(this);
        tDl = null; tBr = null; tQ = null; tSet = null;
        build();
        select(toTab);
    }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                if (tab == 0 && tDl != null) tDl.refresh();
                if (tab == 2 && tQ != null) tQ.refresh();
            } catch (Exception ignored) { }
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        running = true;
        h.post(tick);
    }

    @Override protected void onPause() { super.onPause(); running = false; }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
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
        if (tab == 1 && tBr != null && tBr.back()) return;
        if (tab != 0) { select(0); return; }
        super.onBackPressed();
    }
}
