package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;

/** একটা ডাউনলোডের বিস্তারিত: স্পিড গ্রাফ, প্রোগ্রেস, প্রতিটা কানেকশন (ছবির নকশা অনুযায়ী) */
public class DetailActivity extends Activity {
    long id;
    final Handler h = new Handler(Looper.getMainLooper());
    boolean running;

    ThumbView thumb;
    TextView savedAt, name, url, speedNum, speedUnit, status, conns, pct, sizeLine, resumeTxt, tabConn;
    Views.Graph graph;
    OrbView orb;
    Views.SegBar segBar;
    Views.Dot statusDot;
    LinearLayout pauseBtn, connTable, tabBody, connPane, limitPane, donePane, resumeBox, btnRow, doneRow;
    TextView pauseLabel;
    android.widget.ImageView pauseIcon;
    final ArrayList<View[]> connRows = new ArrayList<>();
    int pane;
    final TextView[] tabs = new TextView[3];
    int lastStatus = -99;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        id = getIntent().getLongExtra("id", -1);
        Item it = Hub.get(id);
        if (it == null) { finish(); return; }
        build(it);
        refresh();
    }

    @Override protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        long nid = i.getLongExtra("id", -1);
        if (nid != id && Hub.get(nid) != null) { id = nid; connRows.clear(); lastStatus = -99; build(Hub.get(nid)); refresh(); }
    }

    void build(Item it) {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Pal.bg);

        // উপরের বার
        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(6), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        top.addView(Ui.iconBtn(this, Icon.BACK, Pal.accent, 44, v -> finish()));
        TextView title = Ui.one(this, T.s("d_title"), 18, Pal.text, true);
        title.setGravity(Gravity.CENTER);
        top.addView(title, Ui.lpw(1));
        View more = Ui.iconBtn(this, Icon.MORE, Pal.accent, 44, null);
        more.setOnClickListener(this::menu);
        top.addView(more);
        root.addView(top);
        root.addView(Ui.hline(this));

        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.col(this);
        body.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(20));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        // ফাইলের মাথা
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.TOP);
        thumb = new ThumbView(this, 96, 72);
        head.addView(thumb);
        LinearLayout hc = Ui.col(this);
        name = Ui.text(this, it.name, 16.5f, Pal.text, true);
        name.setMaxLines(3);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hc.addView(name);
        LinearLayout ur = Ui.row(this);
        ur.setGravity(Gravity.TOP);
        url = Ui.text(this, it.url, 12.5f, Pal.sub, false);
        url.setMaxLines(2);
        url.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ur.addView(url, Ui.lpw(1));
        ur.addView(Ui.iconBtn(this, Icon.COPY, Pal.sub, 30, v -> { Item x = Hub.get(id); if (x != null) ItemRow.copy(this, x.url); }));
        hc.addView(ur, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 2));
        LinearLayout sp = Ui.row(this);
        sp.setGravity(Gravity.BOTTOM);
        speedNum = Ui.one(this, "0", 34, Pal.accent, true);
        speedUnit = Ui.one(this, "KB/s", 16, Pal.accent, false);
        sp.addView(speedNum);
        sp.addView(speedUnit, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 6, 0, 0, 7));
        graph = new Views.Graph(this);
        sp.addView(graph, Ui.margins(new LinearLayout.LayoutParams(0, Ui.dp(46), 1), 12, 0, 0, 4));
        hc.addView(sp);
        head.addView(hc, Ui.margins(Ui.lpw(1), 14, 0, 0, 0));
        body.addView(head, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));

        // অবস্থার কার্ড
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.round(Pal.dark ? 0xFF14233A : Pal.card, 20, Pal.dark ? 0xFF2A4566 : Pal.stroke, 1.2f));
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        LinearLayout sr = Ui.row(this);
        statusDot = new Views.Dot(this, Pal.green);
        sr.addView(statusDot, Ui.margins(Ui.lp(Ui.dp(14), Ui.dp(14)), 0, 0, 8, 0));
        status = Ui.one(this, "", 13.5f, Pal.sub, false);
        sr.addView(status, Ui.lpw(1));
        card.addView(sr);
        pct = Ui.one(this, "0%", 30, Pal.text, true);
        card.addView(pct, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 10));
        orb = new OrbView(this);
        card.addView(orb, Ui.lp(Ui.MATCH, Ui.dp(130)));
        sizeLine = Ui.one(this, "", 13.5f, Pal.sub, false);
        card.addView(sizeLine, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 14));

        savedAt = Ui.text(this, "", 12.5f, Pal.sub, false);
        card.addView(savedAt, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        btnRow = Ui.row(this);
        pauseBtn = Ui.button(this, Icon.PAUSE_CIRCLE, T.s("pause"), 0, v -> {
            Item x = Hub.get(id);
            if (x == null) return;
            if (x.isActive() || x.status == Item.QUEUED) Hub.pause(id); else Hub.resume(id);
        });
        pauseIcon = (android.widget.ImageView) pauseBtn.getChildAt(0);
        pauseLabel = (TextView) pauseBtn.getChildAt(1);
        btnRow.addView(pauseBtn, Ui.lpw(1));
        btnRow.addView(Ui.button(this, Icon.CLOSE_CIRCLE, T.s("cancel"), 1, v -> confirmCancel()), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        btnRow.addView(Ui.button(this, Icon.GAUGE, T.s("speed_limit"), 2, v -> showPane(1)), Ui.margins(Ui.lpw(1.25f), 8, 0, 0, 0));
        card.addView(btnRow);

        doneRow = Ui.col(this);
        LinearLayout doneMore = Ui.row(this);
        doneRow.addView(Ui.button(this, Icon.OPEN, T.s("open_file"), 0, v -> { Item x = Hub.get(id); if (x != null) ItemRow.open(this, x); }), Ui.lp(Ui.MATCH, Ui.WRAP));
        doneMore.addView(Ui.button(this, Icon.FWD, T.s("x_share"), 2, v -> { Item x = Hub.get(id); if (x != null) ItemRow.share(this, x); }), Ui.lpw(1));
        doneMore.addView(Ui.button(this, Icon.FOLDER, T.s("open_folder"), 2, v -> openFolder()), Ui.margins(Ui.lpw(1.2f), 8, 0, 0, 0));
        doneRow.addView(doneMore, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
        card.addView(doneRow);

        resumeBox = Ui.row(this);
        resumeBox.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(12), Ui.dp(7));
        resumeBox.addView(Ui.icon(this, Icon.CHECK, Pal.green, 18));
        resumeTxt = Ui.one(this, "", 13, Pal.sub, false);
        resumeBox.addView(resumeTxt, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 8, 0, 0, 0));
        LinearLayout rbw = Ui.row(this);
        rbw.addView(resumeBox);
        card.addView(rbw, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        body.addView(card, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 18));

        // ট্যাব
        LinearLayout tb = Ui.row(this);
        tb.setBackground(Ui.round(Pal.card2, 14, Pal.stroke, 1));
        tb.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        String[] tn = {T.f("t_conns", 0), T.s("t_limit"), T.s("t_done")};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            tabs[i] = Ui.one(this, tn[i], 14, Pal.sub, false);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setPadding(Ui.dp(4), Ui.dp(10), Ui.dp(4), Ui.dp(10));
            tabs[i].setOnClickListener(v -> showPane(k));
            tb.addView(tabs[i], Ui.lpw(i == 0 ? 1.2f : 1));
        }
        tabConn = tabs[0];
        body.addView(tb, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));

        tabBody = Ui.col(this);
        body.addView(tabBody);

        connPane = Ui.col(this);
        connPane.addView(Ui.text(this, T.s("conn_title"), 14, Pal.text, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        segBar = new Views.SegBar(this);
        connPane.addView(segBar, Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(26)), 0, 0, 0, 12));
        connTable = Ui.col(this);
        connPane.addView(connTable);

        limitPane = Ui.col(this);
        donePane = Ui.col(this);
        buildLimit();
        buildDone(it);
        showPane(0);

        // নিচের বার
        root.addView(Ui.hline(this));
        LinearLayout bot = Ui.row(this);
        bot.setBackgroundColor(Pal.dark ? Pal.bg2 : Pal.card);
        bot.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        LinearLayout of = Ui.row(this);
        of.addView(Ui.icon(this, Icon.FOLDER, Pal.accent, 22));
        of.addView(Ui.one(this, T.s("open_folder_file"), 14.5f, Pal.text, false), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 8, 0, 0, 0));
        of.setPadding(Ui.dp(4), Ui.dp(6), Ui.dp(8), Ui.dp(6));
        Ui.press(of, 10);
        of.setOnClickListener(v -> { Item x = Hub.get(id); if (x != null && x.status == Item.DONE) ItemRow.open(this, x); else openFolder(); });
        bot.addView(of);
        bot.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        bot.addView(Ui.one(this, T.s("bg_download"), 14, Pal.text, false), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        Switch bg = Ui.toggle(this, Prefs.background(), (b2, v) -> Prefs.background(v));
        bot.addView(bg);
        root.addView(bot);
        setContentView(root);
    }

    void openFolder() {
        Item x = Hub.get(id);
        try { startActivity(Store.folderIntent(x)); }
        catch (Exception e) { Ui.toast(this, x == null ? T.s("folder_path") : T.f("sv_at", SaveDir.label(x.saveDir))); }
    }

    void showPane(int k) {
        pane = k;
        tabBody.removeAllViews();
        tabBody.addView(k == 0 ? connPane : k == 1 ? limitPane : donePane);
        for (int i = 0; i < 3; i++) {
            boolean on = i == k;
            tabs[i].setTextColor(on ? Pal.text : Pal.sub);
            tabs[i].setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            tabs[i].setBackground(on ? Ui.round(Pal.dark ? 0xFF33415A : 0xFFFFFFFF, 11, Pal.dark ? 0x00000000 : Pal.stroke, 1) : null);
        }
    }

    void buildLimit() {
        limitPane.removeAllViews();
        Item it = Hub.get(id);
        if (it == null) return;
        limitPane.addView(Ui.text(this, T.s("limit_title"), 14, Pal.text, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        long[] vals = {0, 64 * 1024, 256 * 1024, 512 * 1024, 1024 * 1024, 2 * 1024 * 1024, 5 * 1024 * 1024, -1};
        String[] nm = {T.s("no_limit"), "64 KB/s", "256 KB/s", "512 KB/s", "1 MB/s", "2 MB/s", "5 MB/s", T.s("custom")};
        LinearLayout rowA = Ui.row(this), rowB = Ui.row(this);
        boolean matched = false;
        for (long v : vals) if (v == it.limit) matched = true;
        for (int i = 0; i < vals.length; i++) {
            final long v = vals[i];
            boolean on = v == it.limit || (v == -1 && !matched);
            TextView c = Ui.chip(this, v == -1 && !matched ? Fmt.speed(it.limit) : nm[i], on, x -> {
                if (v == -1) customLimit();
                else { Hub.setLimit(id, v); buildLimit(); }
            });
            (i < 4 ? rowA : rowB).addView(c, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 8));
        }
        limitPane.addView(rowA);
        limitPane.addView(rowB);
        limitPane.addView(Ui.text(this, T.s("limit_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 0));
    }

    void customLimit() {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHint("KB/s");
        new AlertDialog.Builder(this)
                .setTitle(T.s("custom_limit"))
                .setView(e)
                .setPositiveButton(T.s("ok"), (d, w) -> {
                    try { long kb = Long.parseLong(e.getText().toString().trim()); Hub.setLimit(id, Math.max(0, kb * 1024)); } catch (Exception ignored) { }
                    buildLimit();
                })
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    void buildDone(Item it) {
        donePane.removeAllViews();
        donePane.addView(Ui.text(this, T.s("done_title"), 14, Pal.text, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 6));
        donePane.addView(swRow(T.s("s_notify"), it.notifyWhenDone, v -> { Item x = Hub.get(id); if (x != null) { x.notifyWhenDone = v; Hub.save(x); } }));
        donePane.addView(swRow(T.s("s_open"), it.openWhenDone, v -> { Item x = Hub.get(id); if (x != null) { x.openWhenDone = v; Hub.save(x); } }));
    }

    interface B { void on(boolean v); }

    View swRow(String t, boolean on, B b) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        r.addView(Ui.text(this, t, 14.5f, Pal.text, false), Ui.lpw(1));
        r.addView(Ui.toggle(this, on, (x, v) -> b.on(v)));
        return r;
    }

    void confirmCancel() {
        Item it = Hub.get(id);
        if (it == null) return;
        if (it.status == Item.DONE) { Hub.remove(id, false); finish(); return; }
        new AlertDialog.Builder(this)
                .setTitle(T.s("cancel_q"))
                .setMessage(it.name)
                .setPositiveButton(T.s("cancel_yes"), (d, w) -> { Hub.cancel(id); finish(); })
                .setNegativeButton(T.s("keep"), null)
                .show();
    }

    void menu(View anchor) {
        Item it = Hub.get(id);
        if (it == null) return;
        PopupMenu pm = new PopupMenu(this, anchor);
        boolean hasUrl = it.url != null && !it.url.isEmpty();   // তালিকায় ফেরানো পুরনো ফাইলের লিংক জানা নেই
        if (hasUrl) pm.getMenu().add(0, 1, 0, T.s("copy_link"));
        pm.getMenu().add(0, 2, 0, T.s("open_folder"));
        if (hasUrl) pm.getMenu().add(0, 3, 0, T.s("restart"));
        if (hasUrl && it.kind == Item.KIND_FILE && it.status != Item.DONE) pm.getMenu().add(0, 7, 0, T.s("gd_relink"));
        if (Rename.can(it)) pm.getMenu().add(0, 8, 0, T.s("rn_menu"));
        if (ZipOpen.isZip(it)) pm.getMenu().add(0, 9, 0, T.s("zip_menu"));
        pm.getMenu().add(0, 4, 0, T.s("remove_list"));
        if (it.status == Item.DONE) pm.getMenu().add(0, 5, 0, T.s("delete_file"));
        if (it.status == Item.DONE && it.finalUri != null) pm.getMenu().add(0, 6, 0, T.s("gd_hash"));
        pm.setOnMenuItemClickListener(m -> {
            switch (m.getItemId()) {
                case 1: ItemRow.copy(this, it.url); break;
                case 2: openFolder(); break;
                case 3: Hub.restart(id); break;
                case 4: Hub.remove(id, false); finish(); break;
                case 5: Hub.remove(id, true); finish(); break;
                case 6: GdUi.verify(this, it); break;
                case 7: GdUi.relink(this, it); break;
                case 8: Rename.ask(this, it, this::refresh); break;
                case 9: ZipOpen.start(this, it); break;
            }
            return true;
        });
        pm.show();
    }

    void ensureConnRows(int n) {
        while (connRows.size() < n) {
            int idx = connRows.size() + 1;
            LinearLayout r = Ui.row(this);
            r.setPadding(0, Ui.dp(7), 0, Ui.dp(7));
            TextView num = Ui.one(this, String.valueOf(idx), 14, Pal.sub, false);
            r.addView(num, Ui.lp(Ui.dp(26), Ui.WRAP));
            LinearLayout c1 = Ui.col(this);
            TextView kb = Ui.one(this, "", 14, Pal.text, false);
            Views.Mini b1 = new Views.Mini(this);
            c1.addView(kb);
            c1.addView(b1, Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(4)), 0, 4, 0, 0));
            r.addView(c1, Ui.margins(Ui.lpw(1.25f), 0, 0, 12, 0));
            LinearLayout c2 = Ui.col(this);
            TextView spd = Ui.one(this, "", 14, Pal.text, false);
            Views.Mini b2 = new Views.Mini(this);
            c2.addView(spd);
            c2.addView(b2, Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(4)), 0, 4, 0, 0));
            r.addView(c2, Ui.margins(Ui.lpw(0.9f), 0, 0, 12, 0));
            TextView st = Ui.one(this, "", 13, Pal.sub, false);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.addView(st, Ui.lpw(1.2f));
            Views.Dot d = new Views.Dot(this, Pal.accent);
            r.addView(d, Ui.margins(Ui.lp(Ui.dp(16), Ui.dp(16)), 6, 0, 0, 0));
            connTable.addView(r);
            connRows.add(new View[]{r, kb, b1, spd, b2, st, d});
        }
        for (int i = 0; i < connRows.size(); i++) connRows.get(i)[0].setVisibility(i < n ? View.VISIBLE : View.GONE);
    }

    void refresh() {
        Item it = Hub.get(id);
        if (it == null) { finish(); return; }
        name.setText(it.name.isEmpty() ? T.s("st_preparing") : it.name);
        thumb.bind(it);
        String zip = it.status == Item.DONE ? ZipOpen.line(it.id) : "";
        savedAt.setText(Vault.has(it) ? "" : T.f(it.status == Item.DONE ? "sv_at" : "sv_to", SaveDir.label(it.saveDir)) + (zip.isEmpty() ? "" : "\n" + zip));
        String[] p = Fmt.speedParts(it.isActive() ? it.speed : 0);
        speedNum.setText(p[0]);
        speedUnit.setText(p[1]);
        graph.set(it.hist, it.histN);

        int col;
        String st;
        switch (it.status) {
            case Item.DONE: col = Pal.green; st = T.s("x_done"); break;
            case Item.ERROR: col = Pal.red; st = T.s("st_error"); break;
            case Item.PAUSED: col = Pal.amber; st = T.s("st_paused"); break;
            case Item.QUEUED: col = Pal.amber; st = T.s("st_queued"); break;
            case Item.CONNECTING: col = Pal.accent; st = it.stateText.isEmpty() ? T.s("st_connecting") : it.stateText; break;
            case Item.SAVING: col = Pal.accent; st = T.s("st_saving"); break;
            default:
                col = Pal.green;
                st = it.kind != Item.KIND_FILE && !it.stateText.isEmpty() ? it.stateText : T.s("st_receiving");
                if (it.kind == Item.KIND_FILE) {
                    boolean recv = false;
                    String other = null;
                    synchronized (it) {
                        for (Seg sg : it.segs) {
                            if (!sg.owned || sg.finished()) continue;
                            if (T.s("st_receiving").equals(sg.state)) recv = true; else if (other == null) other = sg.state;
                        }
                    }
                    if (!recv && other != null && !other.isEmpty()) { st = other; col = Pal.amber; }
                }
        }
        statusDot.color(col);
        int active = it.isActive() ? (it.kind == Item.KIND_VIDEO || it.kind == Item.KIND_LIVE || it.kind == Item.KIND_ZIP ? 1 : it.active) : 0;
        String connTxt = it.kind == Item.KIND_VIDEO ? (it.site != null ? it.site : "yt-dlp") : it.kind == Item.KIND_TORRENT ? (Links.isFtp(it.url) ? "FTP" : T.s("gd_bt_title"))
                : it.kind == Item.KIND_LIVE ? "ffmpeg" : T.f("active_conns", active);
        status.setText(android.text.Html.fromHtml(T.s("status") + ": <font color='" + hex(col) + "'>" + android.text.Html.escapeHtml(st) + "</font>  •  " + connTxt));
        if (it.status == Item.ERROR && it.error != null) {
            sizeLine.setText(it.error);
            sizeLine.setTextColor(Pal.red);
            sizeLine.setSingleLine(false);
        } else {
            sizeLine.setTextColor(Pal.sub);
            sizeLine.setSingleLine(true);
            String sz = it.total > 0 ? T.f("of_size", Fmt.size(it.done), Fmt.size(it.total)) : Fmt.size(it.done);
            if (it.isActive() && it.eta() >= 0) sz += "  •  " + T.s("time_left") + ": " + Fmt.time(it.eta());
            sizeLine.setText(sz);
        }
        float f = it.frac();
        pct.setText(it.total > 0 || it.status == Item.DONE ? T.f("complete", Fmt.pct(f)) : (it.isActive() ? T.s("st_receiving") : "--"));
        orb.set(it, it.total > 0 ? Fmt.size(it.done) + " / " + Fmt.size(it.total) : Fmt.size(it.done), T.s("st_done"));

        if (it.status != lastStatus) {
            lastStatus = it.status;
            boolean done = it.status == Item.DONE;
            btnRow.setVisibility(done ? View.GONE : View.VISIBLE);
            doneRow.setVisibility(done ? View.VISIBLE : View.GONE);
            boolean running = it.isActive() || it.status == Item.QUEUED;
            pauseLabel.setText(running ? T.s(it.kind == Item.KIND_LIVE ? "gd_live_stop" : "pause") : T.s("resume"));
            pauseIcon.setImageDrawable(new Icon(running ? Icon.PAUSE_CIRCLE : Icon.PLAY, Pal.dark ? 0xFF062530 : 0xFF0B3B49));
        }
        boolean probed = it.total > 0 || it.done > 0 || it.status == Item.DONE;
        resumeTxt.setText(android.text.Html.fromHtml(T.s("resume_cap") + ": <font color='" + hex(it.resumable ? Pal.green : Pal.amber) + "'>"
                + (!probed ? T.s("checking") : it.resumable ? T.s("supported") : T.s("not_supported")) + "</font>"));
        resumeBox.setBackground(Ui.round(it.resumable ? (Pal.dark ? 0x2222C55E : 0x1A16A34A) : (Pal.dark ? 0x22F59E0B : 0x1AD97706), 10));

        // কানেকশন
        ArrayList<long[]> segs = new ArrayList<>();
        ArrayList<String> states = new ArrayList<>();
        synchronized (it) {
            for (Seg s : it.segs) {
                segs.add(new long[]{s.start, s.end, s.pos, s.speed, s.owned ? 1 : 0});
                states.add(s.state == null ? "" : s.state);
            }
        }
        tabConn.setText(T.f("t_conns", it.kind == Item.KIND_VIDEO ? 1 : Math.max(active, it.status == Item.DONE ? 0 : active)));
        segBar.set(it);
        ensureConnRows(segs.size());
        long maxSp = 1;
        for (long[] s : segs) maxSp = Math.max(maxSp, s[3]);
        for (int i = 0; i < segs.size(); i++) {
            long[] s = segs.get(i);
            View[] r = connRows.get(i);
            long len = s[1] == Long.MAX_VALUE ? -1 : s[1] - s[0] + 1;
            long got = Math.max(0, s[2] - s[0]);
            ((TextView) r[1]).setText(Fmt.kb(got));
            ((Views.Mini) r[2]).set(len > 0 ? got / (float) len : (it.isActive() ? 0.5f : 0), 0);
            ((TextView) r[3]).setText(s[4] == 1 ? Fmt.speed(s[3]) : "--");
            ((Views.Mini) r[4]).set(s[4] == 1 ? s[3] / (float) maxSp : 0, Pal.dark ? 0xFF475569 : 0xFF94A3B8);
            boolean fin = len > 0 && got >= len;
            String stt = fin ? T.s("st_done") : (it.isActive() ? states.get(i) : (it.status == Item.PAUSED ? T.s("st_paused") : states.get(i)));
            ((TextView) r[5]).setText(stt);
            ((Views.Dot) r[6]).color(fin ? Pal.green : s[4] == 1 ? Pal.accent : Pal.muted);
        }
    }

    static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try { refresh(); } catch (Exception ignored) { }
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() { super.onResume(); running = true; h.post(tick); }
    @Override protected void onPause() { super.onPause(); running = false; }
}
