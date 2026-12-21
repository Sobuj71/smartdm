package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** মিউজিক ট্যাব: YouTube Music থেকে খোঁজা ও শোনা, নামানো গান, পছন্দ, Spotify থেকে আনা প্লেলিস্ট, শোনার হিস্টরি */
public class TabMusic {
    static final int HOME = 0, LIBRARY = 1, LISTS = 2, HIST = 3;
    final MainActivity a;
    final ScrollView view;
    final LinearLayout body;
    final Handler h = new Handler(Looper.getMainLooper());
    EditText box;
    final LinearLayout[] segs = new LinearLayout[4];
    int seg;
    int job;
    String lastQuery, lastLabel;
    ArrayList<Music.Track> results;
    Music.Imported imported;
    Music.Playlist openList;

    public TabMusic(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        LinearLayout root = Ui.col(a);
        root.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(24));
        view.addView(root);

        // ওপরের রঙিন অংশ
        LinearLayout hero = Ui.col(a);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF7C3AED, 0xFFDB2777, 0xFFF97316});
        g.setCornerRadius(Ui.dp(22));
        hero.setBackground(g);
        hero.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(14), Ui.dp(16));
        hero.setElevation(Ui.dp(4));
        LinearLayout hr = Ui.row(a);
        LinearLayout ht = Ui.col(a);
        TextView h1 = Ui.one(a, "SmartDM Music", 22, 0xFFFFFFFF, true);
        ht.addView(h1);
        TextView h2 = Ui.text(a, T.s("mu_tagline"), 13, 0xE6FFFFFF, false);
        ht.addView(h2, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 3, 0, 0));
        hr.addView(ht, Ui.lpw(1));
        FrameLayout hist = Ui.iconBtn(a, Icon.HISTORY, 0xFFFFFFFF, 42, v -> a.startActivity(new Intent(a, HistoryActivity.class).putExtra("kind", History.PLAY)));
        hr.addView(hist);
        hero.addView(hr);
        // খোঁজার ঘর
        LinearLayout sr = Ui.row(a);
        sr.setBackground(Ui.round(0x33FFFFFF, 16, 0x55FFFFFF, 1));
        sr.setPadding(Ui.dp(12), 0, Ui.dp(4), 0);
        sr.addView(Ui.icon(a, Icon.SEARCH, 0xFFFFFFFF, 20));
        box = new EditText(a);
        box.setSingleLine(true);
        box.setHint(T.s("mu_search_hint"));
        box.setHintTextColor(0xCCFFFFFF);
        box.setTextColor(0xFFFFFFFF);
        box.setTextSize(15);
        box.setBackground(null);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setPadding(Ui.dp(10), Ui.dp(11), Ui.dp(6), Ui.dp(11));
        box.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { typed(); return true; }
            return false;
        });
        sr.addView(box, Ui.lpw(1));
        hero.addView(sr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        root.addView(hero);

        // ভাগগুলো
        LinearLayout tabs = Ui.row(a);
        tabs.setBackground(Ui.round(Pal.card2, 16, Pal.stroke, 1));
        tabs.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        String[] names = {T.s("mu_home"), T.s("mu_library"), T.s("mu_lists"), T.s("mu_hist")};
        int[] icons = {Icon.HOME, Icon.FOLDER, Icon.HEART, Icon.HISTORY};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            LinearLayout b = Ui.row(a);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(4), Ui.dp(9), Ui.dp(4), Ui.dp(9));
            ImageView iv = new ImageView(a);
            iv.setTag("i");
            b.addView(iv, Ui.margins(Ui.lp(Ui.dp(16), Ui.dp(16)), 0, 0, 5, 0));
            TextView tv = Ui.one(a, names[i], 13, Pal.text, true);
            tv.setTag("t");
            b.addView(tv);
            b.setTag(icons[i]);
            Ui.press(b, 12);
            b.setOnClickListener(v -> select(k));
            segs[i] = b;
            tabs.addView(b, Ui.lpw(1));
        }
        root.addView(tabs, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 12));

        body = Ui.col(a);
        root.addView(body);
        select(HOME);
    }

    void select(int k) {
        seg = k;
        openList = null;
        for (int i = 0; i < 4; i++) {
            boolean on = i == k;
            LinearLayout b = segs[i];
            b.setBackground(on ? Ui.round(Pal.accent, 12) : Ui.round(0x00000000, 12));
            Ui.press(b, 12);
            ((ImageView) b.findViewWithTag("i")).setImageDrawable(new Icon((Integer) b.getTag(), on ? Pal.onAccent : Pal.sub));
            ((TextView) b.findViewWithTag("t")).setTextColor(on ? Pal.onAccent : Pal.text);
        }
        draw();
    }

    void draw() {
        body.removeAllViews();
        switch (seg) {
            case LIBRARY: drawLibrary(); break;
            case LISTS: if (openList != null) drawPlaylist(openList); else drawLists(); break;
            case HIST: drawHistory(); break;
            default: drawHome(); break;
        }
    }

    // ---------------- হোম ----------------

    void drawHome() {
        LinearLayout moods = Ui.row(a);
        for (String[] m : Music.moods()) {
            final String[] mm = m;
            moods.addView(Ui.chip(a, m[0], m[0].equals(lastLabel), v -> run(mm[1], mm[0])), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(moods);
        body.addView(hs, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));

        // Spotify থেকে আনা
        LinearLayout sp = Ui.row(a);
        sp.setBackground(Ui.round(Pal.card, 18, Pal.stroke, 1));
        sp.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(12), Ui.dp(12));
        ImageView logo = Img.round(a, 12);
        logo.setBackground(Ui.round(0xFF1DB954, 12));
        Img.load(logo, Logos.url("open.spotify.com"));
        sp.addView(logo, Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout st = Ui.col(a);
        st.addView(Ui.one(a, T.s("mu_sp_title"), 15, Pal.text, true));
        TextView sd = Ui.text(a, T.s("mu_sp_sub"), 12.5f, Pal.sub, false);
        sd.setMaxLines(2);
        st.addView(sd);
        sp.addView(st, Ui.margins(Ui.lpw(1), 12, 0, 8, 0));
        sp.addView(Ui.icon(a, Icon.PLUS, Pal.accent, 24));
        Ui.press(sp, 18);
        sp.setOnClickListener(v -> askSpotify());
        body.addView(sp, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));

        // আপনার YouTube অ্যাকাউন্ট (Premium থাকলে বিজ্ঞাপন ছাড়া)
        body.addView(ytAccountCard(), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));

        // সম্প্রতি শোনা
        List<History.Entry> recent = History.of(History.PLAY, null);
        if (!recent.isEmpty() && results == null && imported == null) {
            body.addView(head(T.s("mu_recent"), null, null));
            LinearLayout cards = Ui.row(a);
            for (int i = 0; i < Math.min(12, recent.size()); i++) {
                History.Entry e = recent.get(i);
                cards.addView(card(e), Ui.margins(Ui.lp(Ui.dp(132), Ui.WRAP), 0, 0, 10, 0));
            }
            HorizontalScrollView rs = new HorizontalScrollView(a);
            rs.setHorizontalScrollBarEnabled(false);
            rs.addView(cards);
            body.addView(rs, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));
        }

        if (imported != null) { drawImported(); return; }
        if (results != null) { showResults(); return; }
        if (lastQuery == null) {
            String[] m = Music.moods()[0];
            run(m[1], m[0]);
        }
    }

    View card(History.Entry e) {
        LinearLayout c = Ui.col(a);
        ImageView iv = Img.round(a, 14);
        Img.load(iv, e.thumb);
        c.addView(iv, Ui.lp(Ui.dp(132), Ui.dp(132)));
        TextView t = Ui.text(a, e.title, 13, Pal.text, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 0));
        c.addView(Ui.one(a, e.sub == null ? "" : e.sub, 11.5f, Pal.sub, false));
        Ui.press(c, 14);
        c.setOnClickListener(v -> {
            Music.Track t2 = new Music.Track();
            t2.url = e.url; t2.title = e.title; t2.artist = e.sub == null ? "" : e.sub; t2.thumb = e.thumb == null ? "" : e.thumb;
            t2.id = Music.ytId(e.url) == null ? "" : Music.ytId(e.url);
            ArrayList<Music.Track> l = new ArrayList<>();
            l.add(t2);
            Music.play(a, l, 0);
        });
        return c;
    }

    void typed() {
        String q = box.getText().toString().trim();
        if (q.isEmpty()) return;
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(box.getWindowToken(), 0);
        if (Music.isSpotify(q)) { importSpotify(q); return; }
        String link = Sites.extract(q);
        if (link != null && q.startsWith("http") && Music.ytId(link) != null) { Music.playLink(a, link, ""); return; }
        run(q, null);
    }

    void run(String q, String label) {
        if (seg != HOME) select(HOME);
        lastQuery = q;
        lastLabel = label;
        imported = null;
        results = null;
        final int my = ++job;
        draw();
        body.addView(loading(T.s(Hub.ytDone ? "mu_searching" : "yt_loading")));
        new Thread(() -> {
            try {
                ArrayList<Music.Track> l = Music.search(q);
                h.post(() -> { if (my == job) { results = l; draw(); } });
            } catch (Throwable e) {
                String m = VideoJob.friendly(e);
                h.post(() -> { if (my == job) { results = new ArrayList<>(); draw(); body.addView(Ui.text(a, T.s("sr_failed") + ": " + m, 13, Pal.red, false)); } });
            }
        }, "music-search").start();
    }

    void showResults() {
        String t = lastLabel != null ? lastLabel : T.f("mu_results_for", lastQuery);
        body.addView(head(t, results.isEmpty() ? null : T.s("mu_play_all"), v -> Music.play(a, results, 0)));
        if (results.isEmpty()) { body.addView(Ui.text(a, T.s("sr_none"), 13, Pal.sub, false)); return; }
        for (int i = 0; i < results.size(); i++) {
            final int k = i;
            Music.Track tr = results.get(i);
            body.addView(trackRow(a, tr, false, v -> Music.play(a, results, k), v -> menu(v, tr)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
    }

    // ---------------- YouTube অ্যাকাউন্ট ----------------

    View ytAccountCard() {
        boolean in = YtAccount.signedIn();
        LinearLayout yc = Ui.row(a);
        yc.setBackground(Ui.round(Pal.card, 18, Pal.stroke, 1));
        yc.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(12), Ui.dp(12));
        ImageView logo = Img.round(a, 12);
        logo.setBackground(Ui.round(0xFFFF0033, 12));
        Img.load(logo, Logos.url("music.youtube.com"));
        yc.addView(logo, Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout st = Ui.col(a);
        st.addView(Ui.one(a, T.s(in ? "yt_acc_in" : "yt_acc_title"), 15, Pal.text, true));
        TextView sd = Ui.text(a, T.s(in ? "yt_acc_in_sub" : "yt_acc_sub"), 12.5f, Pal.sub, false);
        sd.setMaxLines(3);
        st.addView(sd);
        yc.addView(st, Ui.margins(Ui.lpw(1), 12, 0, 8, 0));
        yc.addView(Ui.icon(a, in ? Icon.CHECK : Icon.OPEN, in ? Pal.green : Pal.accent, 24));
        Ui.press(yc, 18);
        yc.setOnClickListener(v -> {
            if (!YtAccount.signedIn()) { a.openUrl(YtAccount.SIGN_IN); Ui.toast(a, T.s("yt_acc_hint")); return; }
            String[] items = {T.s("yt_acc_check"), T.s("yt_acc_open_music"), T.s("yt_acc_switch")};
            new AlertDialog.Builder(a).setTitle(T.s("yt_acc_in")).setItems(items, (d, w) -> {
                if (w == 0) a.openUrl(YtAccount.MEMBERSHIP);
                else if (w == 1) a.openUrl(YtAccount.MUSIC_HOME);
                else a.openUrl(YtAccount.SIGN_IN);
            }).show();
        });
        return yc;
    }

    // ---------------- Spotify ----------------

    void askSpotify() {
        EditText e = new EditText(a);
        e.setHint("https://open.spotify.com/playlist/…");
        e.setSingleLine(true);
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Activity.CLIPBOARD_SERVICE);
            CharSequence c = cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).getText() : null;
            if (c != null && Music.isSpotify(c.toString())) e.setText(c);
        } catch (Exception ignored) { }
        LinearLayout w = Ui.col(a);
        w.setPadding(Ui.dp(20), Ui.dp(6), Ui.dp(20), 0);
        w.addView(Ui.text(a, T.s("mu_sp_how"), 13, 0xFF64748B, false));
        w.addView(e);
        new AlertDialog.Builder(a).setTitle(T.s("mu_sp_title")).setView(w)
                .setPositiveButton(T.s("mu_sp_go"), (d, x) -> importSpotify(e.getText().toString()))
                .setNegativeButton(T.s("cancel"), null).show();
    }

    void importSpotify(String link) {
        if (seg != HOME) select(HOME);
        final int my = ++job;
        results = null;
        imported = null;
        if (lastQuery == null) lastQuery = "";
        draw();
        body.addView(loading(T.s("mu_sp_loading")));
        new Thread(() -> {
            try {
                Music.Imported im = Music.spotify(link);
                Music.addPlaylist(im.name, im.link, im.tracks);
                h.post(() -> { if (my == job) { imported = im; draw(); } });
            } catch (Throwable e) {
                String m = e.getMessage() == null ? e.toString() : e.getMessage();
                h.post(() -> { if (my == job) { draw(); body.addView(Ui.text(a, m, 13, Pal.red, false)); } });
            }
        }, "spotify").start();
    }

    void drawImported() {
        Music.Imported im = imported;
        LinearLayout top = Ui.card(a);
        top.addView(Ui.one(a, im.name, 17, Pal.text, true));
        top.addView(Ui.text(a, T.f("mu_sp_got", im.tracks.size()), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 3, 0, 10));
        LinearLayout br = Ui.row(a);
        br.addView(Ui.button(a, Icon.PLAY, T.s("mu_play_all"), 0, v -> Music.play(a, im.tracks, 0)), Ui.lpw(1));
        br.addView(Ui.button(a, Icon.CLOSE, T.s("mu_close"), 2, v -> { imported = null; draw(); }), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        top.addView(br);
        body.addView(top, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        body.addView(Ui.text(a, T.s("mu_sp_note"), 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 0, 2, 10));
        for (int i = 0; i < im.tracks.size(); i++) {
            final int k = i;
            Music.Track tr = im.tracks.get(i);
            body.addView(trackRow(a, tr, false, v -> Music.play(a, im.tracks, k), v -> menu(v, tr)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
    }

    // ---------------- লাইব্রেরি (নামানো গান) ----------------

    void drawLibrary() {
        ArrayList<Music.Track> l = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE || it.finalUri == null || !PlayerActivity.isAudio(it) || Vault.has(it)) continue;
            l.add(Music.Track.local(Uri.parse(it.finalUri), it.name));
        }
        body.addView(head(T.f("mu_lib_count", l.size()), l.isEmpty() ? null : T.s("mu_play_all"), v -> Music.play(a, l, 0)));
        if (l.isEmpty()) { body.addView(empty(Icon.FOLDER, T.s("mu_lib_empty"))); return; }
        for (int i = 0; i < l.size(); i++) {
            final int k = i;
            body.addView(trackRow(a, l.get(i), false, v -> Music.play(a, l, k), null), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
    }

    // ---------------- পছন্দ আর প্লেলিস্ট ----------------

    void drawLists() {
        List<Music.Track> f = Music.favorites();
        body.addView(listCard(T.s("mu_favs"), T.f("mu_n_songs", f.size()), 0xFFF43F5E, Icon.HEART, v -> {
            Music.Playlist p = new Music.Playlist();
            p.name = T.s("mu_favs");
            p.tracks.addAll(Music.favorites());
            openList = p;
            draw();
        }, null), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        for (Music.Playlist p : Music.playlists()) {
            body.addView(listCard(p.name, T.f("mu_n_songs", p.tracks.size()) + (p.source.contains("spotify") ? " • Spotify" : ""), 0xFF1DB954, Icon.MUSIC,
                    v -> { openList = p; draw(); },
                    v -> new AlertDialog.Builder(a).setMessage(T.f("mu_del_list", p.name)).setPositiveButton(T.s("delete"), (d, w) -> { Music.removePlaylist(p); draw(); })
                            .setNegativeButton(T.s("cancel"), null).show()), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        }
        body.addView(Ui.text(a, T.s("mu_lists_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 6, 2, 0));
    }

    View listCard(String name, String sub, int color, int icon, View.OnClickListener open, View.OnClickListener del) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.card, 18, Pal.stroke, 1));
        r.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(8), Ui.dp(12));
        FrameLayout ic = new FrameLayout(a);
        ic.setBackground(Ui.grad(color, NowPlayingActivity.blend(color, 0xFF000000, 0.6f), 14));
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(new Icon(icon, 0xFFFFFFFF, icon == Icon.HEART));
        ic.addView(iv, new FrameLayout.LayoutParams(Ui.dp(26), Ui.dp(26), Gravity.CENTER));
        r.addView(ic, Ui.lp(Ui.dp(52), Ui.dp(52)));
        LinearLayout c = Ui.col(a);
        c.addView(Ui.one(a, name, 15, Pal.text, true));
        c.addView(Ui.one(a, sub, 12.5f, Pal.sub, false));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 6, 0));
        if (del != null) r.addView(Ui.iconBtn(a, Icon.TRASH, Pal.sub, 38, del));
        Ui.press(r, 18);
        r.setOnClickListener(open);
        return r;
    }

    void drawPlaylist(Music.Playlist p) {
        LinearLayout top = Ui.row(a);
        top.addView(Ui.iconBtn(a, Icon.BACK, Pal.text, 38, v -> { openList = null; draw(); }));
        top.addView(Ui.one(a, p.name, 17, Pal.text, true), Ui.margins(Ui.lpw(1), 4, 0, 0, 0));
        body.addView(top, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        if (p.tracks.isEmpty()) { body.addView(empty(Icon.HEART, T.s("mu_favs_empty"))); return; }
        LinearLayout br = Ui.row(a);
        br.addView(Ui.button(a, Icon.PLAY, T.s("mu_play_all"), 0, v -> Music.play(a, p.tracks, 0)), Ui.lpw(1));
        br.addView(Ui.button(a, Icon.SHUFFLE, T.s("mu_shuffle"), 2, v -> {
            ArrayList<Music.Track> l = new ArrayList<>(p.tracks);
            java.util.Collections.shuffle(l);
            Music.play(a, l, 0);
        }), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        body.addView(br, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        for (int i = 0; i < p.tracks.size(); i++) {
            final int k = i;
            Music.Track tr = p.tracks.get(i);
            body.addView(trackRow(a, tr, false, v -> Music.play(a, p.tracks, k), v -> menu(v, tr)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
    }

    // ---------------- হিস্টরি ----------------

    void drawHistory() {
        List<History.Entry> l = History.of(History.PLAY, null);
        body.addView(head(T.s("mu_recent"), l.isEmpty() ? null : T.s("hi_all"), v -> a.startActivity(new Intent(a, HistoryActivity.class).putExtra("kind", History.PLAY))));
        if (l.isEmpty()) { body.addView(empty(Icon.HISTORY, PrefsX.keepHistory() ? T.s("hi_empty") : T.s("hi_off"))); return; }
        ArrayList<Music.Track> tracks = new ArrayList<>();
        for (int i = 0; i < Math.min(60, l.size()); i++) {
            History.Entry e = l.get(i);
            Music.Track t = new Music.Track();
            t.url = e.url; t.title = e.title; t.artist = e.sub == null ? "" : e.sub; t.thumb = e.thumb == null ? "" : e.thumb;
            String id = Music.ytId(e.url);
            t.id = id == null ? "" : id;
            tracks.add(t);
        }
        for (int i = 0; i < tracks.size(); i++) {
            final int k = i;
            Music.Track tr = tracks.get(i);
            LinearLayout r = trackRow(a, tr, false, v -> Music.play(a, tracks, k), v -> menu(v, tr));
            ((TextView) r.findViewWithTag("sub")).setText(tr.artist + (tr.artist.isEmpty() ? "" : " • ") + HistoryActivity.ago(l.get(i).time));
            body.addView(r, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
    }

    // ---------------- সারি, মেনু, ছোট অংশ ----------------

    /** একটা গানের সারি: ছবি, নাম, শিল্পী, পাশে মেনু */
    static LinearLayout trackRow(Activity a, Music.Track t, boolean now, View.OnClickListener click, View.OnClickListener more) {
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        r.setBackground(now ? Ui.round(Pal.glow, 16, Pal.accent, 1.2f) : Ui.round(Pal.card, 16, Pal.stroke, 1));
        ImageView iv = Img.round(a, 12);
        if (t.thumb == null || t.thumb.isEmpty()) {
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(Ui.dp(15), Ui.dp(15), Ui.dp(15), Ui.dp(15));
            iv.setImageDrawable(new Icon(Icon.MUSIC, Pal.accent));
        } else Img.load(iv, t.thumb);
        r.addView(iv, Ui.lp(Ui.dp(54), Ui.dp(54)));
        LinearLayout c = Ui.col(a);
        TextView tt = Ui.text(a, t.title.isEmpty() ? t.url : t.title, 14.5f, now ? Pal.accent : Pal.text, true);
        tt.setMaxLines(2);
        tt.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(tt);
        TextView sub = Ui.one(a, Music.sub(t), 12.5f, Pal.sub, false);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setTag("sub");
        c.addView(sub, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 3, 0, 0));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 4, 0));
        if (now) r.addView(Ui.icon(a, Icon.HEADPHONES, Pal.accent, 22), Ui.margins(Ui.lp(Ui.dp(22), Ui.dp(22)), 0, 0, 10, 0));
        if (more != null) {
            FrameLayout m = Ui.iconBtn(a, Icon.MORE, Pal.sub, 40, more);
            r.addView(m);
        }
        Ui.press(r, 16);
        r.setOnClickListener(click);
        return r;
    }

    void menu(View anchor, Music.Track t) {
        PopupMenu pm = new PopupMenu(a, anchor);
        pm.getMenu().add(0, 1, 0, T.s("mu_play_next"));
        pm.getMenu().add(0, 2, 1, T.s("mu_add_queue"));
        pm.getMenu().add(0, 3, 2, T.s(Music.isFav(t) ? "mu_unfav" : "mu_fav"));
        pm.getMenu().add(0, 4, 3, T.s("mu_dl"));
        if (!t.url.isEmpty()) pm.getMenu().add(0, 5, 4, T.s("mu_open_browser"));
        pm.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: PlayerService.playNext(a, t); Ui.toast(a, T.s("mu_added_next")); break;
                case 2: PlayerService.addToQueue(a, t); Ui.toast(a, T.s("mu_added_queue")); break;
                case 3: Ui.toast(a, T.s(Music.toggleFav(t) ? "mu_faved" : "mu_unfaved")); if (seg == LISTS) draw(); break;
                case 4: Music.download(a, t); break;
                case 5: a.openUrl(t.url); break;
            }
            return true;
        });
        pm.show();
    }

    View head(String title, String action, View.OnClickListener l) {
        LinearLayout r = Ui.row(a);
        r.addView(Ui.one(a, title, 16, Pal.text, true), Ui.lpw(1));
        if (action != null) {
            TextView b = Ui.one(a, action, 13.5f, Pal.accent, true);
            b.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(4), Ui.dp(6));
            Ui.press(b, 10);
            b.setOnClickListener(l);
            r.addView(b);
        }
        r.setPadding(0, 0, 0, Ui.dp(8));
        return r;
    }

    View loading(String msg) {
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(4), Ui.dp(14), Ui.dp(4), Ui.dp(14));
        ProgressBar p = new ProgressBar(a);
        p.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        r.addView(p, Ui.lp(Ui.dp(26), Ui.dp(26)));
        r.addView(Ui.text(a, msg, 13.5f, Pal.sub, false), Ui.margins(Ui.lpw(1), 12, 0, 0, 0));
        return r;
    }

    View empty(int icon, String msg) {
        LinearLayout c = Ui.col(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(Ui.dp(20), Ui.dp(26), Ui.dp(20), Ui.dp(26));
        c.addView(Ui.icon(a, icon, Pal.muted, 40));
        TextView t = Ui.text(a, msg, 13.5f, Pal.sub, false);
        t.setGravity(Gravity.CENTER);
        c.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        return c;
    }

    void refresh() { }
}
