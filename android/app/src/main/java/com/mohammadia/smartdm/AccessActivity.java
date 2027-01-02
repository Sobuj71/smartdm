package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** অন্য ফোন বা PC-র ফাইল: ফোল্ডারে ঢোকা, বেছে নামানো, এই ফোন থেকে তোলা */
public class AccessActivity extends Activity {
    private static final int REQ_UP = 31;

    /** এক যন্ত্রের চলমান কাজ; পাতা বন্ধ করলেও চলে, আলাদা যন্ত্রে পাশাপাশি */
    private static final class Job {
        Thread thread;
        volatile boolean cancel;
        volatile String progress = "…";
    }
    private static final java.util.concurrent.ConcurrentHashMap<Integer, Job> jobs = new java.util.concurrent.ConcurrentHashMap<>();
    private AccessCore.Client client;

    private final Handler h = new Handler(Looper.getMainLooper());
    private String path = "";
    private final ArrayList<String> names = new ArrayList<>();
    private List<AccessCore.Entry> items = new ArrayList<>();
    private final LinkedHashMap<String, AccessCore.Entry> chosen = new LinkedHashMap<>();
    private TextView title, where, status;
    private LinearLayout foot, stopRow;
    private boolean visible, wasBusy, browsing;
    /** "" = ফোল্ডার দেখা; নইলে ধরন (photos, videos…) */
    private String kind = "";
    private String lastKind = AccessCore.KINDS[0];
    private LinearLayout tabs;
    private final java.util.concurrent.ExecutorService thumbs = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String, android.graphics.Bitmap> cache = new android.util.LruCache<>(200);
    private int turn;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        String addr = getIntent().getStringExtra("addr");
        if (addr != null && b == null) { connecting(addr); return; }
        client = Access.byKey(b != null && b.containsKey("link") ? b.getInt("link") : getIntent().getIntExtra("link", 0));
        if (client != null) browser();
        else finish();
    }

    private void connecting(String addr) {
        LinearLayout root = Ui.col(this);
        root.setGravity(Gravity.CENTER);
        root.setPadding(Ui.dp(24), Ui.dp(24), Ui.dp(24), Ui.dp(24));
        TextView hint = Ui.text(this, T.s("acc_connecting"), 15, Pal.text, false);
        hint.setGravity(Gravity.CENTER);
        TextView code = Ui.text(this, "", 40, Pal.accent, true);
        code.setGravity(Gravity.CENTER);
        root.addView(hint);
        root.addView(code, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 16, 0, 16));
        root.addView(Ui.button(this, Icon.CLOSE, T.s("cancel"), 2, v -> finish()));
        setContentView(root);
        Context app = getApplicationContext();
        String typed = getIntent().getStringExtra("pw");
        boolean keep = getIntent().getBooleanExtra("keep", false);
        new Thread(() -> {
            try {
                String pw = typed == null || typed.isEmpty() ? AccessStore.passwordFor(addr) : typed;
                AccessCore.Client c = Access.connect(addr, sas -> h.post(() -> { code.setText(Access.spaced(sas)); hint.setText(T.s("acc_match")); }), pw);
                // ঠিকানা মনে রাখা; পাসওয়ার্ড শুধু "সেভ রাখুন" দিলে
                AccessStore.remember(addr, c.name, keep || typed == null || typed.isEmpty() ? pw : "");
                h.post(() -> {
                    if (isFinishing() || isDestroyed()) { new Thread(c::close).start(); return; }
                    Access.add(c);
                    client = c;
                    Log.i("SmartDM", "ACCESS connected " + c.name);
                    browser();
                });
            } catch (Exception e) {
                Log.w("SmartDM", "ACCESS connect " + e);
                h.post(() -> { Ui.toast(app, Access.error(e)); finish(); });
            }
        }, "access-connect").start();
    }

    @Override protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        if (client != null) o.putInt("link", Access.keyOf(client));
    }

    private void browser() {
        browsing = true;
        LinearLayout root = Ui.col(this);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(12), Ui.dp(4));
        bar.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 40, v -> onBackPressed()));
        title = Ui.one(this, client.name, 19, Pal.text, true);
        bar.addView(title, Ui.margins(Ui.lpw(1), 6, 0, 0, 0));
        bar.addView(Ui.chip(this, T.s("acc_revoke_there"), false, v -> new android.app.AlertDialog.Builder(this).setMessage(T.s("acc_revoke_there_ask"))
                .setPositiveButton(T.s("ok"), (d, w) -> { AccessCore.Client c = client; new Thread(() -> { try { c.revoke(); } catch (Exception e) { Log.w("SmartDM", "ACCESS revoke " + e); } h.post(() -> { Access.forget(c); finish(); }); }).start(); })
                .setNegativeButton(T.s("cancel"), null).show()));
        bar.addView(Ui.chip(this, T.s("acc_close"), false, v -> { stopJob(); Access.disconnect(client); finish(); }));
        root.addView(bar);
        LinearLayout clip = Ui.row(this);
        clip.setPadding(Ui.dp(12), 0, Ui.dp(12), Ui.dp(6));
        clip.addView(Ui.chip(this, T.s("acc_clip_send"), false, v -> Access.sendClip(this)));
        clip.addView(Ui.chip(this, T.s("scr_view"), false, v -> startActivity(new Intent(this, ScreenActivity.class).putExtra("link", Access.keyOf(client)))), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 8, 0, 0, 0));
        root.addView(clip);
        tabs = Ui.col(this);
        tabs.setPadding(Ui.dp(12), 0, Ui.dp(12), Ui.dp(6));
        root.addView(tabs);
        tabs();
        where = Ui.one(this, "", 12.5f, Pal.sub, false);
        where.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(6));
        root.addView(where);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> {
            AccessCore.Entry e = items.get(i);
            if (e.dir && chosen.isEmpty()) { open(e); return; }
            if (path.isEmpty()) { open(e); return; }
            toggle(e);
        });
        // ফোল্ডার চেপে ধরলে বাছা হয় (পুরো ফোল্ডার নামাতে)
        list.setOnItemLongClickListener((p, v, i, id) -> { if (!path.isEmpty()) toggle(items.get(i)); return true; });
        root.addView(list, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        stopRow = Ui.col(this);
        stopRow.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), 0);
        status = Ui.text(this, "", 13, Pal.accent, true);
        stopRow.addView(status);
        stopRow.addView(Ui.button(this, Icon.CLOSE, T.s("cancel"), 1, v -> stopJob()), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 0));
        root.addView(stopRow);

        foot = Ui.row(this);
        foot.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(12));
        root.addView(foot);
        setContentView(root);
        buttons();
        load();
        h.post(tick);
    }

    /** ওপরের দুই ট্যাব: ফোল্ডার, আর ধরন অনুযায়ী */
    private void tabs() {
        tabs.removeAllViews();
        LinearLayout two = Ui.row(this);
        two.addView(Ui.button(this, Icon.FOLDER, T.s("acc_tab_folder"), kind.isEmpty() ? 0 : 2, v -> show("")), Ui.lpw(1));
        two.addView(Ui.button(this, Icon.VIDEO, T.s("acc_tab_media"), kind.isEmpty() ? 2 : 0, v -> show(lastKind)), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        tabs.addView(two);
        if (kind.isEmpty()) return;
        LinearLayout row = Ui.row(this);
        for (String k : AccessCore.KINDS) row.addView(Ui.chip(this, T.s("acc_kind_" + k), k.equals(kind), v -> show(k)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        android.widget.HorizontalScrollView sv = new android.widget.HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        sv.addView(row);
        tabs.addView(sv, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
    }

    private void show(String k) {
        kind = k;
        if (!k.isEmpty()) lastKind = k;
        path = k.isEmpty() ? "" : "@" + k;
        names.clear();
        tabs();
        load();
    }

    private void buttons() {
        foot.removeAllViews();
        if (kind.isEmpty()) foot.addView(Ui.button(this, Icon.OPEN, T.s("acc_upload"), 2, v -> pickUpload()), Ui.lpw(1));
        foot.addView(Ui.button(this, Icon.DOWNLOAD, T.f("acc_download", chosen.size()), chosen.isEmpty() ? 2 : 0, v -> download()), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
    }

    private void toggle(AccessCore.Entry e) {
        if (chosen.remove(e.id) == null) chosen.put(e.id, e);
        adapter.notifyDataSetChanged();
        buttons();
    }

    private String child(AccessCore.Entry e) { return path.isEmpty() ? e.id : path + "/" + e.id; }

    private void open(AccessCore.Entry e) {
        path = child(e);
        names.add(e.name);
        load();
    }

    private void load() {
        int t = ++turn;
        String at = path;
        AccessCore.Client c = client;
        if (!Access.clients.contains(c)) { finish(); return; }
        chosen.clear();
        items = new ArrayList<>();
        adapter.notifyDataSetChanged();
        buttons();
        where.setText(T.s("acc_loading"));
        new Thread(() -> {
            try {
                List<AccessCore.Entry> l = c.list(at);
                h.post(() -> {
                    if (t != turn) return;
                    items = l;
                    adapter.notifyDataSetChanged();
                    where.setText(!kind.isEmpty() ? T.f("acc_kind_count", l.size()) : names.isEmpty() ? T.s("acc_pick_hint") : String.join(" / ", names));
                    Log.i("SmartDM", "ACCESS list " + l.size());
                });
            } catch (Exception e) {
                h.post(() -> { if (t == turn) { where.setText(at.startsWith("@") && "path".equals(e.getMessage()) ? T.s("acc_kind_old") : Access.error(e)); gone(c); } });
            }
        }, "access-list").start();
    }

    private void gone(AccessCore.Client c) {
        if (c.dead && Access.clients.contains(c)) {
            Access.forget(c);
            Ui.toast(this, T.s("acc_err_closed"));
            finish();
        }
    }

    private Job job() { return jobs.get(Access.keyOf(client)); }

    private boolean busy() { Job j = job(); return j != null && j.thread.isAlive(); }

    private void stopJob() { Job j = job(); if (j != null) j.cancel = true; }

    private void download() {
        AccessCore.Client c = client;
        if (busy() || chosen.isEmpty()) return;
        Context app = getApplicationContext();
        String base = path;
        ArrayList<AccessCore.Entry> list = new ArrayList<>(chosen.values());
        chosen.clear();
        adapter.notifyDataSetChanged();
        buttons();
        start(app, c, j -> {
            int[] count = {0, 0};   // হয়েছে, হয়নি
            for (AccessCore.Entry e : list) get(app, c, j, base.isEmpty() ? e.id : base + "/" + e.id, e, "", 0, count);
            return T.f("acc_got", count[0]) + (count[1] > 0 ? " • " + T.f("acc_failed_n", count[1]) : "");
        });
    }

    /** ফাইল Download/SmartDM-এ; ফোল্ডার হলে একই নামের ফোল্ডারে */
    private static void get(Context app, AccessCore.Client c, Job j, String remote, AccessCore.Entry e, String sub, int depth, int[] count) throws Exception {
        if (j.cancel || count[0] + count[1] >= 2000) return;
        String name = Store.clean(e.name);
        if (e.dir) {
            if (depth >= 12) return;
            for (AccessCore.Entry f : c.list(remote)) get(app, c, j, remote + "/" + f.id, f, sub.isEmpty() ? name : sub + "/" + name, depth + 1, count);
            return;
        }
        File tmp = new File(Store.tempDir(app), "access-" + System.nanoTime() + ".part");
        try {
            if (tmp.getParentFile().getUsableSpace() < e.size * 2 + 50L * 1048576) throw new AccessCore.Fail("full");
            c.download(remote, tmp, (done, size) -> { j.progress = name + "  " + Fmt.size(done) + " / " + Fmt.size(size); return !j.cancel; });
            Share.Xfer x = new Share.Xfer(name, tmp.length());
            x.savedUri = Store.publish(app, tmp, name, null, sub);
            Share.listInDownloads(app, x);
            count[0]++;
        } catch (AccessCore.Fail f) {
            if ("closed".equals(f.getMessage()) || "unreachable".equals(f.getMessage())) throw f;
            count[1]++;
        } catch (java.io.IOException io) {
            count[1]++;
        } finally {
            tmp.delete();
        }
    }

    private void pickUpload() {
        if (path.isEmpty() || !kind.isEmpty()) { Ui.toast(this, T.s("acc_open_first")); return; }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_UP); } catch (Exception e) { Ui.toast(this, e.getMessage()); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_UP || res != RESULT_OK || data == null || path.isEmpty()) return;
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData cd = data.getClipData();
        if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        AccessCore.Client c = client;
        if (busy() || uris.isEmpty()) return;
        Context app = getApplicationContext();
        String into = path;
        start(app, c, j -> {
            int ok = 0, bad = 0;
            for (Uri u : uris) {
                if (j.cancel) break;
                Share.Xfer x = Share.item(app, u, null);
                File tmp = null;
                try {
                    long size = x.size;
                    if (size < 0) {   // আকার জানা না গেলে আগে temp-এ কপি
                        tmp = new File(Store.tempDir(app), "access-" + System.nanoTime() + ".part");
                        try (InputStream in = app.getContentResolver().openInputStream(u); java.io.OutputStream o = new java.io.FileOutputStream(tmp)) { Store.copy(in, o); }
                        size = tmp.length();
                    }
                    try (InputStream in = tmp != null ? new FileInputStream(tmp) : app.getContentResolver().openInputStream(u)) {
                        c.upload(in, x.name, size, into, (done, all) -> { j.progress = x.name + "  " + Fmt.size(done) + " / " + Fmt.size(all); return !j.cancel; });
                    }
                    ok++;
                } catch (AccessCore.Fail f) {
                    if ("closed".equals(f.getMessage()) || "unreachable".equals(f.getMessage())) throw f;
                    bad++;
                } catch (java.io.IOException io) {
                    bad++;
                } finally {
                    if (tmp != null) tmp.delete();
                }
            }
            return T.f("acc_sent", ok) + (bad > 0 ? " • " + T.f("acc_failed_n", bad) : "");
        });
    }

    private interface Work { String run(Job j) throws Exception; }

    private static void start(Context app, AccessCore.Client c, Work w) {
        Job j = new Job();
        j.thread = new Thread(() -> {
            String msg;
            try { msg = w.run(j); }
            catch (Exception e) { msg = Access.error(e); }
            String m = j.cancel ? T.s("acc_err_cancelled") : msg;
            Log.i("SmartDM", "ACCESS job " + m);
            new Handler(Looper.getMainLooper()).post(() -> Ui.toast(app, c.name + ": " + m));
        }, "access-job");
        jobs.put(Access.keyOf(c), j);
        j.thread.start();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            AccessCore.Client c = client;
            if (!Access.clients.contains(c)) { finish(); return; }
            boolean b = busy();
            stopRow.setVisibility(b ? View.VISIBLE : View.GONE);
            if (b) { status.setText(job().progress); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if (wasBusy && !b) load();
            wasBusy = b;
            gone(c);
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        if (browsing) { h.removeCallbacks(tick); h.post(tick); }
    }

    @Override protected void onPause() { visible = false; h.removeCallbacks(tick); super.onPause(); }

    @Override public void onBackPressed() {
        if (!browsing || path.isEmpty()) { finish(); return; }   // সংযোগ খোলাই থাকে
        if (!kind.isEmpty()) { show(""); return; }
        int at = path.lastIndexOf('/');
        path = at < 0 ? "" : path.substring(0, at);
        if (!names.isEmpty()) names.remove(names.size() - 1);
        load();
    }

    /** ছোট ছবি অন্য যন্ত্র থেকে, একটা একটা করে; পর্দা থেকে সরে গেলে আর আনা হয় না */
    private View picture(AccessCore.Entry e) {
        android.widget.ImageView im = new android.widget.ImageView(this);
        im.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        im.setBackgroundColor(Pal.tint(Pal.accent, 0x22));
        String at = path + "/" + e.id;
        android.graphics.Bitmap b = cache.get(at);
        if (b != null) { im.setImageBitmap(b); return im; }
        if (kind.equals("docs") || kind.equals("music")) return im;
        AccessCore.Client c = client;
        int t = turn;
        thumbs.execute(() -> {
            if (t != turn || !im.isAttachedToWindow()) return;
            try {
                byte[] data = c.thumb(at);
                android.graphics.Bitmap got = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                if (got == null) return;
                cache.put(at, got);
                h.post(() -> im.setImageBitmap(got));
            } catch (Exception ignored) { }
        });
        return im;
    }

    @Override protected void onDestroy() { thumbs.shutdownNow(); super.onDestroy(); }

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup p) {
            AccessCore.Entry e = items.get(i);
            LinearLayout r = Ui.row(AccessActivity.this);
            r.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
            boolean on = chosen.containsKey(e.id);
            if (on) r.setBackgroundColor(Pal.tint(Pal.accent, 0x22));
            if (kind.isEmpty() || on) r.addView(Ui.text(AccessActivity.this, on ? "✔" : e.dir ? "📁" : "📄", 18, Pal.accent, false));
            else r.addView(picture(e), new LinearLayout.LayoutParams(Ui.dp(48), Ui.dp(48)));
            r.addView(Ui.one(AccessActivity.this, e.name, 14.5f, Pal.text, e.dir), Ui.margins(Ui.lpw(1), 12, 0, 8, 0));
            if (!e.dir) r.addView(Ui.one(AccessActivity.this, Fmt.size(e.size), 12, Pal.sub, false));
            return r;
        }
    };
}
