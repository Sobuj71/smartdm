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
    static final int HOME = 0, LIBRARY = 1, SEARCH = 2, RESULTS = 3, LIST = 4;
    final MainActivity a;
    final ScrollView view;
    final LinearLayout body, tabs;
    final Handler h = new Handler(Looper.getMainLooper());
    final EditText box;
    final FrameLayout leftIc, clearBtn;
    int mode = HOME, prevMode = HOME;
    int job, sugJob;
    int filter;            // ফলাফলের ভাগ: সব, আমার, অনলাইন, ভিডিও
    int libChip;           // লাইব্রেরি: সব, প্লেলিস্ট, ফোনে, পছন্দ, হিস্টরি
    String lastQuery, lastLabel, searchError;
    ArrayList<Music.Track> results, videos;
    Music.Playlist openList;
    boolean setting;       // নিজে লেখা বসানোর সময় পরামর্শ খোঁজা নয়
    static ArrayList<Music.Track> forYou, popular;
    static boolean loadingHome;

    public TabMusic(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        LinearLayout root = Ui.col(a);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Pal.dark ? 0xFF241645 : 0xFFEDE4FF, Pal.bg, Pal.bg, Pal.bg, Pal.bg}));
        root.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(24));
        view.addView(root);

        // শিরোনাম
        LinearLayout hr = Ui.row(a);
        LinearLayout ht = Ui.col(a);
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        ht.addView(Ui.one(a, T.s(hour < 5 ? "mu_hi_night" : hour < 12 ? "mu_hi_morning" : hour < 17 ? "mu_hi_day" : hour < 21 ? "mu_hi_evening" : "mu_hi_night"), 12.5f, Pal.sub, false));
        ht.addView(Ui.one(a, "SmartDM Music", 23, Pal.text, true));
        hr.addView(ht, Ui.lpw(1));
        hr.addView(Ui.iconBtn(a, Icon.HISTORY, Pal.text, 42, v -> a.startActivity(new Intent(a, HistoryActivity.class).putExtra("kind", History.PLAY))));
        FrameLayout acc = Ui.iconBtn(a, Icon.USER, 0xFFFFFFFF, 40, v -> accounts());
        GradientDrawable ag = Ui.grad(0xFF7C3AED, 0xFFDB2777, 20);
        acc.setBackground(Ui.ripple(ag, 20));
        hr.addView(acc, Ui.margins(Ui.lp(Ui.dp(40), Ui.dp(40)), 6, 0, 0, 0));
        root.addView(hr);

        // একটাই খোঁজার ঘর
        LinearLayout sr = Ui.row(a);
        sr.setBackground(Ui.round(Pal.dark ? 0xFFF8FAFC : 0xFFFFFFFF, 26, Pal.dark ? 0x00000000 : Pal.stroke, 1));
        sr.setElevation(Ui.dp(3));
        sr.setPadding(Ui.dp(6), 0, Ui.dp(6), 0);
        leftIc = Ui.iconBtn(a, Icon.SEARCH, 0xFF334155, 40, v -> back());
        sr.addView(leftIc);
        box = new EditText(a);
        box.setSingleLine(true);
        box.setHint(T.s("mu_one_search"));
        box.setHintTextColor(0xFF64748B);
        box.setTextColor(0xFF0F172A);
        box.setTextSize(15);
        box.setBackground(null);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setPadding(Ui.dp(6), Ui.dp(13), Ui.dp(6), Ui.dp(13));
        box.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { typed(); return true; }
            return false;
        });
        box.setOnFocusChangeListener((v, f) -> { if (f && !setting) typing(); });
        box.setOnClickListener(v -> { if (mode != SEARCH) typing(); });
        box.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int aa) { }
            public void onTextChanged(CharSequence s, int st, int b, int c) { }
            public void afterTextChanged(android.text.Editable s) { if (!setting && box.hasFocus()) typing(); }
        });
        sr.addView(box, Ui.lpw(1));
        clearBtn = Ui.iconBtn(a, Icon.CLOSE, 0xFF64748B, 36, v -> { box.setText(""); box.requestFocus(); typing(); showKeys(); });
        clearBtn.setVisibility(View.GONE);
        sr.addView(clearBtn);
        root.addView(sr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        root.setFocusableInTouchMode(true);

        tabs = Ui.row(a);
        root.addView(tabs, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        body = Ui.col(a);
        root.addView(body, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        loadHome();
        draw();
    }

    // ---------------- পাতা বদল ----------------

    void go(int m) {
        mode = m;
        if (m != SEARCH) { box.clearFocus(); hideKeys(box); }
        if (m == HOME || m == LIBRARY) setBox("");
        if (m == HOME) loadHome();
        draw();
        view.scrollTo(0, 0);
    }

    boolean back() {
        if (mode == HOME) return false;
        if (mode == LIST) { openList = null; go(prevMode); return true; }
        job++;
        sugJob++;
        results = null;
        lastQuery = null;
        setBox("");
        go(HOME);
        return true;
    }

    void open(Music.Playlist p) {
        if (mode != LIST) prevMode = mode;
        openList = p;
        go(LIST);
    }

    void setBox(String s) { setting = true; box.setText(s); box.setSelection(s.length()); setting = false; }

    void showKeys() {
        try { ((InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).showSoftInput(box, 0); } catch (Exception ignored) { }
    }

    void draw() {
        body.removeAllViews();
        tabs.removeAllViews();
        boolean searching = mode == SEARCH || mode == RESULTS;
        ((ImageView) leftIc.getChildAt(0)).setImageDrawable(new Icon(searching ? Icon.BACK : Icon.SEARCH, 0xFF334155));
        clearBtn.setVisibility(searching && box.length() > 0 ? View.VISIBLE : View.GONE);
        tabs.setVisibility(mode == HOME || mode == LIBRARY ? View.VISIBLE : View.GONE);
        if (tabs.getVisibility() == View.VISIBLE) {
            tabs.addView(Ui.chip(a, T.s("mu_home"), mode == HOME, v -> go(HOME)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
            tabs.addView(Ui.chip(a, T.s("mu_library"), mode == LIBRARY, v -> go(LIBRARY)));
        }
        switch (mode) {
            case LIBRARY: drawLibraryPage(); break;
            case SEARCH: drawTyping(); break;
            case RESULTS: drawResults(); break;
            case LIST: drawPlaylist(openList); break;
            default: drawHome(); break;
        }
    }

    // ---------------- হোম ----------------

    void loadHome() {
        if (loadingHome) return;
        String seed = null;
        for (History.Entry e : History.of(History.PLAY, null)) { seed = Music.ytId(e.url); if (seed != null) break; }
        // আগে শোনা কিছু না থাকলে "আপনার জন্য" খালি থাকে; পরে কিছু শুনলে তখন আনা হয়
        if (forYou != null && popular != null && (!forYou.isEmpty() || seed == null)) return;
        loadingHome = true;
        final String id = seed;
        new Thread(() -> {
            ArrayList<Music.Track> f = null, p = null;
            try { p = Music.search(Music.moods()[0][1]); } catch (Throwable e) { android.util.Log.w(Music.TAG, "MUSIC home failed: " + e); }
            try { if (id != null) f = MusicWeb.radio(id); } catch (Throwable e) { android.util.Log.w(Music.TAG, "MUSIC radio failed: " + e); }
            final ArrayList<Music.Track> ff = f, pp = p;
            h.post(() -> {
                loadingHome = false;
                forYou = ff == null || ff.isEmpty() ? null : ff;
                popular = pp == null || pp.isEmpty() ? null : pp;
                if (forYou == null && popular != null) forYou = new ArrayList<>();
                if (mode == HOME) draw();
            });
        }, "music-home").start();
    }

    static Music.Track of(History.Entry e) {
        Music.Track t = new Music.Track();
        t.url = e.url; t.title = e.title; t.artist = e.sub == null ? "" : e.sub; t.thumb = e.thumb == null ? "" : e.thumb;
        String id = Music.ytId(e.url);
        t.id = id == null ? "" : id;
        return t;
    }

    static ArrayList<Music.Track> one(Music.Track t) { ArrayList<Music.Track> l = new ArrayList<>(); l.add(t); return l; }

    static Music.Playlist favList() {
        Music.Playlist p = new Music.Playlist();
        p.name = T.s("mu_favs");
        p.source = "fav";
        p.tracks.addAll(Music.favorites());
        return p;
    }

    /** দুই সারির ছোট টাইল */
    View tile(String title, String thumb, int color, int icon, View.OnClickListener l) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.dark ? 0x18FFFFFF : 0xFFFFFFFF, 12));
        r.setClipToOutline(true);
        if (thumb != null && !thumb.isEmpty()) {
            ImageView iv = Img.round(a, 12);
            Img.load(iv, thumb);
            r.addView(iv, Ui.lp(Ui.dp(56), Ui.dp(56)));
        } else {
            FrameLayout f = new FrameLayout(a);
            f.setBackground(Ui.grad(color, NowPlayingActivity.blend(color, 0xFF000000, 0.5f), 12));
            f.addView(Ui.icon(a, icon, 0xFFFFFFFF, 24), new FrameLayout.LayoutParams(Ui.dp(24), Ui.dp(24), Gravity.CENTER));
            r.addView(f, Ui.lp(Ui.dp(56), Ui.dp(56)));
        }
        TextView t = Ui.text(a, title, 12.5f, Pal.text, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, Ui.margins(Ui.lpw(1), 9, 0, 6, 0));
        Ui.press(r, 12);
        r.setOnClickListener(l);
        return r;
    }

    /** পাশাপাশি সরানো যায় এমন বড় ছবির কার্ড */
    View card(String title, String sub, List<Music.Track> covers, int color, int icon, int size, View.OnClickListener l) {
        LinearLayout c = Ui.col(a);
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.grad(color, NowPlayingActivity.blend(color, 0xFF000000, 0.55f), 18));
        ArrayList<String> th = new ArrayList<>();
        for (Music.Track t : covers) { if (t.thumb != null && !t.thumb.isEmpty() && !th.contains(t.thumb)) th.add(t.thumb); if (th.size() == 4) break; }
        if (th.size() >= 4) { View g = collage(th); g.setBackground(Ui.round(Pal.card2, 18)); f.addView(g, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH)); }
        else if (!th.isEmpty()) { ImageView iv = Img.round(a, 18); Img.load(iv, th.get(0)); f.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH)); }
        else f.addView(Ui.icon(a, icon, 0xFFFFFFFF, 40), new FrameLayout.LayoutParams(Ui.dp(40), Ui.dp(40), Gravity.CENTER));
        c.addView(f, Ui.lp(Ui.dp(size), Ui.dp(size)));
        TextView t = Ui.one(a, title, 13.5f, Pal.text, true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t, Ui.margins(Ui.lp(Ui.dp(size), Ui.WRAP), 0, 7, 0, 0));
        TextView s = Ui.one(a, sub, 11.5f, Pal.sub, false);
        s.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(s, Ui.lp(Ui.dp(size), Ui.WRAP));
        Ui.press(c, 18);
        c.setOnClickListener(l);
        return c;
    }

    View strip(LinearLayout cards) {
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(cards);
        return hs;
    }

    void section(View title, View content) {
        body.addView(title);
        body.addView(content, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 18));
    }

    static int listColor(Music.Playlist p) { return p.source.contains("spotify") ? 0xFF1DB954 : p.source.equals("fav") ? 0xFFF43F5E : 0xFFE11D48; }

    static String listFrom(Music.Playlist p) { return p.source.contains("spotify") ? "Spotify" : p.source.equals("google") ? T.s("src_myyt") : "SmartDM"; }

    ArrayList<Music.Playlist> allLists() {
        ArrayList<Music.Playlist> l = new ArrayList<>(GoogleAccount.playlists());
        l.addAll(Music.playlists());
        return l;
    }

    void drawHome() {
        List<History.Entry> recent = History.of(History.PLAY, null);
        // দ্রুত খোলার টাইল
        ArrayList<View> tiles = new ArrayList<>();
        if (!Music.favorites().isEmpty()) tiles.add(tile(T.s("mu_favs"), null, 0xFFF43F5E, Icon.HEART, v -> open(favList())));
        for (int i = 0; i < recent.size() && tiles.size() < 6; i++) {
            History.Entry e = recent.get(i);
            tiles.add(tile(e.title, e.thumb, 0xFF6D28D9, Icon.MUSIC, v -> Music.play(a, one(of(e)), 0)));
        }
        for (int i = 0; i < tiles.size(); i += 2) {
            LinearLayout r = Ui.row(a);
            r.addView(tiles.get(i), Ui.lpw(1));
            if (i + 1 < tiles.size()) r.addView(tiles.get(i + 1), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
            else r.addView(new View(a), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
            body.addView(r, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
        }
        if (!tiles.isEmpty()) body.addView(Ui.gap(a, 8));

        if (forYou != null && !forYou.isEmpty()) {
            ArrayList<Music.Track> l = forYou;
            LinearLayout cards = Ui.row(a);
            for (int i = 0; i < Math.min(12, l.size()); i++) {
                final int k = i;
                Music.Track t = l.get(i);
                cards.addView(card(t.title, t.artist, one(t), 0xFF6D28D9, Icon.MUSIC, 140, v -> Music.play(a, l, k)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 12, 0));
            }
            section(head(T.s("mu_for_you"), T.s("mu_play_all"), v -> Music.play(a, l, 0)), strip(cards));
        }

        // আপনার প্লেলিস্ট (সব উৎসের)
        LinearLayout cards = Ui.row(a);
        for (Music.Playlist p : allLists()) {
            cards.addView(card(p.name, T.f("mu_n_src", p.tracks.size(), listFrom(p)), p.tracks, listColor(p), Icon.MUSIC, 120, v -> open(p)),
                    Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 12, 0));
        }
        cards.addView(card(T.s("mu_add_list"), "Spotify • Google", new ArrayList<>(), 0xFF475569, Icon.PLUS, 120, v -> accounts()));
        section(head(T.s("mu_your_lists"), null, null), strip(cards));

        if (!GoogleAccount.connected()) body.addView(sourceRow(Icon.USER, 0xFF4285F4, T.s("g_title"), T.s("g_sub"), v -> google()),
                Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 18));

        LinearLayout moods = Ui.row(a);
        for (String[] m : Music.moods()) moods.addView(Ui.chip(a, m[0], false, v -> run(m[1], m[0])), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        section(head(T.s("mu_moods"), null, null), strip(moods));

        if (popular != null) {
            ArrayList<Music.Track> l = popular;
            body.addView(head(T.s("mu_popular"), T.s("mu_play_all"), v -> Music.play(a, l, 0)));
            rows(l, l, 10);
            Music.warm(l, 1);
        } else if (loadingHome) body.addView(loading(T.s("mu_searching")));
    }

    void rows(List<Music.Track> show, List<Music.Track> queue, int max) {
        for (int i = 0; i < Math.min(max, show.size()); i++) {
            Music.Track tr = show.get(i);
            final int k = Math.max(0, queue.indexOf(tr));
            body.addView(trackRow(a, tr, false, v -> Music.play(a, queue, k), v -> menu(v, tr)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 2));
        }
    }

    // ---------------- খোঁজা ----------------

    static ArrayList<String> recentQueries() {
        ArrayList<String> l = new ArrayList<>();
        for (String s : Hub.app.getSharedPreferences("music", 0).getString("queries", "").split("\n")) if (!s.isEmpty()) l.add(s);
        return l;
    }

    static void remember(String q) {
        if (!PrefsX.keepHistory()) return;
        ArrayList<String> l = recentQueries();
        l.remove(q);
        l.add(0, q);
        while (l.size() > 8) l.remove(l.size() - 1);
        Hub.app.getSharedPreferences("music", 0).edit().putString("queries", TextUtils.join("\n", l)).apply();
    }

    ArrayList<String> suggestions = new ArrayList<>();

    /** লেখার সময়: আগের খোঁজ আর পরামর্শ */
    void typing() {
        mode = SEARCH;
        draw();
        String q = box.getText().toString().trim();
        final int my = ++sugJob;
        if (q.length() < 2 || q.startsWith("http")) { suggestions.clear(); draw(); return; }
        h.postDelayed(() -> {
            if (my != sugJob) return;
            new Thread(() -> {
                try {
                    ArrayList<String> l = MusicWeb.suggest(q);
                    h.post(() -> { if (my == sugJob && mode == SEARCH) { suggestions = l; draw(); } });
                } catch (Throwable ignored) { }
            }, "music-suggest").start();
        }, 250);
    }

    View textRow(int icon, String s) {
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(8), Ui.dp(12), Ui.dp(8), Ui.dp(12));
        r.addView(Ui.icon(a, icon, Pal.sub, 19));
        TextView t = Ui.one(a, s, 14.5f, Pal.text, false);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, Ui.margins(Ui.lpw(1), 14, 0, 0, 0));
        Ui.press(r, 12);
        r.setOnClickListener(v -> { setBox(s); run(s, null); });
        return r;
    }

    void drawTyping() {
        String q = box.getText().toString().trim();
        if (q.isEmpty()) {
            ArrayList<String> l = recentQueries();
            if (!l.isEmpty()) body.addView(head(T.s("mu_recent_q"), T.s("mu_clear"), v -> { Hub.app.getSharedPreferences("music", 0).edit().remove("queries").apply(); draw(); }));
            for (String s : l) body.addView(textRow(Icon.HISTORY, s));
            LinearLayout moods = Ui.col(a);
            for (String[] m : Music.moods()) moods.addView(Ui.chip(a, m[0], false, v -> run(m[1], m[0])), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 0, 8));
            body.addView(head(T.s("mu_moods"), null, null), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));
            body.addView(moods);
            return;
        }
        for (String s : suggestions) body.addView(textRow(Icon.SEARCH, s));
    }

    void typed() {
        String q = box.getText().toString().trim();
        if (q.isEmpty()) return;
        hideKeys(box);
        if (Music.isSpotify(q)) { importSpotify(q); return; }
        String link = Sites.extract(q);
        if (link != null && q.startsWith("http") && Music.ytId(link) != null) { Music.playLink(a, link, ""); return; }
        run(q, null);
    }

    void run(String q, String label) {
        lastQuery = q;
        lastLabel = label;
        results = null;
        videos = null;
        searchError = null;
        filter = 0;
        sugJob++;
        setBox(label != null ? label : q);
        if (label == null) remember(q);
        final int my = ++job;
        go(RESULTS);
        new Thread(() -> {
            ArrayList<Music.Track> l = new ArrayList<>();
            String err = null;
            try { l = Music.search(q); }
            catch (Throwable e) { err = VideoJob.friendly(e); }
            ArrayList<Music.Track> merged = MusicIndex.merge(label != null ? "\u0000" : q, l);   // মুডের খোঁজে শুধু অনলাইন
            final String m = err;
            h.post(() -> { if (my == job) { results = merged; searchError = m; if (mode == RESULTS) draw(); } });
        }, "music-search").start();
    }

    void pickFilter(int f) {
        filter = f;
        draw();
        if (f != 3 || videos != null) return;
        final int my = job;
        final String q = lastQuery;
        new Thread(() -> {
            ArrayList<Music.Track> l = new ArrayList<>();
            try { l = MusicWeb.search(q, MusicWeb.VIDEOS); } catch (Throwable ignored) { }
            final ArrayList<Music.Track> fl = l;
            h.post(() -> { if (my == job) { videos = fl; if (mode == RESULTS) draw(); } });
        }, "music-videos").start();
    }

    void drawResults() {
        LinearLayout chips = Ui.row(a);
        String[] n = {T.s("mu_f_all"), T.s("mu_f_mine"), T.s("mu_f_online"), T.s("mu_f_video")};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            chips.addView(Ui.chip(a, n[i], filter == i, v -> pickFilter(k)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        body.addView(strip(chips), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        if (results == null || (filter == 3 && videos == null)) { body.addView(loading(T.s(Hub.ytDone ? "mu_searching" : "yt_loading"))); return; }
        if (searchError != null) body.addView(Ui.text(a, T.s("sr_failed") + ": " + searchError, 13, Pal.red, false));
        ArrayList<Music.Track> l = new ArrayList<>();
        if (filter == 3) l.addAll(videos);
        else for (Music.Track t : results) {
            boolean mine = MusicIndex.mine(t);
            if (filter == 0 || (filter == 1) == mine) l.add(t);
        }
        if (l.isEmpty()) { body.addView(empty(Icon.SEARCH, T.s("sr_none"))); return; }
        int from = 0;
        if (filter == 0) { body.addView(topResult(l)); from = 1; }
        body.addView(head(lastLabel != null ? lastLabel : T.f("mu_results_for", lastQuery), T.s("mu_play_all"), v -> Music.play(a, l, 0)));
        rows(l.subList(from, l.size()), l, 60);
        Music.warm(l, 2);   // ওপরের দুটো গান চাপলেই যেন দ্রুত বাজে
    }

    View topResult(ArrayList<Music.Track> l) {
        Music.Track t = l.get(0);
        LinearLayout c = Ui.row(a);
        c.setBackground(Ui.grad(Pal.dark ? 0xFF312E81 : 0xFFE0E7FF, Pal.dark ? 0xFF1E1B4B : 0xFFFAF5FF, 20));
        c.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        ImageView iv = Img.round(a, 14);
        if (t.thumb.isEmpty()) iv.setImageDrawable(new Icon(Icon.MUSIC, Pal.accent)); else Img.load(iv, t.thumb);
        c.addView(iv, Ui.lp(Ui.dp(92), Ui.dp(92)));
        LinearLayout tx = Ui.col(a);
        tx.addView(Ui.one(a, T.s("mu_top_result"), 11.5f, Pal.sub, true));
        TextView tt = Ui.text(a, t.title, 17, Pal.text, true);
        tt.setMaxLines(2);
        tt.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(tt);
        tx.addView(subLine(a, t));
        c.addView(tx, Ui.margins(Ui.lpw(1), 14, 0, 4, 0));
        c.addView(Ui.iconBtn(a, Icon.MORE, Pal.sub, 38, v -> menu(v, t)));
        Ui.press(c, 20);
        c.setOnClickListener(v -> Music.play(a, l, 0));
        LinearLayout w = Ui.col(a);
        w.setPadding(0, 0, 0, Ui.dp(16));
        w.addView(c);
        return w;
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
        final int my = ++job;
        setBox("");
        go(HOME);
        body.addView(loading(T.s("mu_sp_loading")), 0);
        new Thread(() -> {
            try {
                Music.Imported im = Music.spotify(link);
                Music.addPlaylist(im.name, im.link, im.tracks);
                h.post(() -> {
                    if (my != job) return;
                    for (Music.Playlist p : Music.playlists()) if (p.source.equals(im.link)) { open(p); Ui.toast(a, T.f("mu_sp_got", im.tracks.size())); return; }
                });
            } catch (Throwable e) {
                String m = e.getMessage() == null ? e.toString() : e.getMessage();
                h.post(() -> { if (my == job) { draw(); body.addView(Ui.text(a, m, 13, Pal.red, false), 0); } });
            }
        }, "spotify").start();
    }

    // ---------------- অ্যাকাউন্ট ও উৎস ----------------

    View sourceRow(int icon, int color, String title, String sub, View.OnClickListener l) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.card, 18, Pal.stroke, 1));
        r.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.round(color, 14));
        f.addView(Ui.icon(a, icon, 0xFFFFFFFF, 22), new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
        r.addView(f, Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout c = Ui.col(a);
        c.addView(Ui.text(a, title, 14.5f, Pal.text, true));
        c.addView(Ui.text(a, sub, 12f, Pal.sub, false));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 0, 0));
        Ui.press(r, 18);
        r.setOnClickListener(l);
        return r;
    }

    void google() {
        if (GoogleAccount.syncing) return;
        GoogleAccount.connect(a, () -> { if (a.tab == 4 && a.tMu == this) draw(); });
    }

    void accounts() {
        final android.app.Dialog d = new android.app.Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout c = Ui.col(a);
        GradientDrawable bg = Ui.round(Pal.bg2, 0);
        float r = Ui.dp(24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        c.setBackground(bg);
        c.setPadding(Ui.dp(16), Ui.dp(18), Ui.dp(16), Ui.dp(20));
        c.addView(Ui.one(a, T.s("acc_title"), 18, Pal.text, true), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 0, 0, 14));
        LinearLayout.LayoutParams gap;

        boolean in = GoogleAccount.connected();
        String gs = GoogleAccount.syncing ? T.s("g_syncing") : GoogleAccount.error != null ? GoogleAccount.error
                : in ? T.f("g_n_lists", GoogleAccount.playlists().size()) : T.s("g_sub");
        String gt = in ? T.s("g_in") + (GoogleAccount.channel().isEmpty() ? "" : " • " + GoogleAccount.channel()) : T.s("g_title");
        gap = Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10);
        c.addView(sourceRow(Icon.USER, 0xFF4285F4, gt, gs, v -> {
            d.dismiss();
            if (!GoogleAccount.connected()) { google(); return; }
            String[] items = {T.s("g_refresh"), T.s("g_perms"), T.s("g_remove")};
            new AlertDialog.Builder(a).setTitle(T.s("g_in")).setItems(items, (x, w) -> {
                if (w == 0) google();
                else if (w == 1) a.openUrl("https://myaccount.google.com/connections");
                else { GoogleAccount.disconnect(); draw(); }
            }).show();
        }), gap);
        c.addView(sourceRow(Icon.LINK, 0xFF1DB954, T.s("mu_sp_title"), T.s("acc_sp_sub"), v -> { d.dismiss(); askSpotify(); }),
                Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        boolean yt = YtAccount.signedIn();
        c.addView(sourceRow(Icon.OPEN, 0xFFFF0033, T.s(yt ? "yt_acc_in" : "yt_acc_title"), T.s(yt ? "yt_acc_in_sub" : "yt_acc_sub"), v -> {
            d.dismiss();
            if (!YtAccount.signedIn()) { a.openUrl(YtAccount.SIGN_IN); Ui.toast(a, T.s("yt_acc_hint")); return; }
            String[] items = {T.s("yt_acc_check"), T.s("yt_acc_open_music"), T.s("yt_acc_switch")};
            new AlertDialog.Builder(a).setTitle(T.s("yt_acc_in")).setItems(items, (x, w) ->
                    a.openUrl(w == 0 ? YtAccount.MEMBERSHIP : w == 1 ? YtAccount.MUSIC_HOME : YtAccount.SIGN_IN)).show();
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));

        LinearLayout auto = Ui.row(a);
        auto.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), 0);
        auto.addView(Ui.text(a, T.s("acc_auto"), 14, Pal.text, false), Ui.lpw(1));
        auto.addView(Ui.toggle(a, PlayerService.autoplay(), (b, on) -> PlayerService.autoplay(on)));
        c.addView(auto);

        ScrollView sc = new ScrollView(a);
        sc.addView(c);
        d.setContentView(sc);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(Ui.MATCH, Ui.WRAP);
        }
        d.show();
    }

    // ---------------- লাইব্রেরি ----------------

    void drawLibraryPage() {
        LinearLayout chips = Ui.row(a);
        String[] n = {T.s("mu_f_all"), T.s("mu_f_lists"), T.s("mu_f_phone"), T.s("mu_f_favs"), T.s("mu_hist")};
        for (int i = 0; i < n.length; i++) {
            final int k = i;
            chips.addView(Ui.chip(a, n[i], libChip == i, v -> { libChip = k; draw(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        body.addView(strip(chips), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));
        if (libChip == 2) { drawLibrary(); return; }
        if (libChip == 4) { drawHistory(); return; }
        if (libChip == 3) {
            Music.Playlist f = favList();
            if (f.tracks.isEmpty()) body.addView(empty(Icon.HEART, T.s("mu_favs_empty"))); else rows(f.tracks, f.tracks, 300);
            return;
        }
        LinearLayout.LayoutParams lp;
        if (libChip == 0) {
            Music.Playlist f = favList();
            body.addView(listCard(f.name, T.f("mu_n_songs", f.tracks.size()), 0xFFF43F5E, Icon.HEART, v -> open(favList()), null, f.tracks),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
            ArrayList<Music.Track> ph = MusicIndex.phone();
            body.addView(listCard(T.s("mu_f_phone"), T.f("mu_n_songs", ph.size()), 0xFF3B82F6, Icon.FOLDER, v -> { libChip = 2; draw(); }, null, ph),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        }
        for (Music.Playlist p : allLists()) {
            View.OnClickListener del = !p.source.contains("spotify") ? null
                    : v -> new AlertDialog.Builder(a).setMessage(T.f("mu_del_list", p.name)).setPositiveButton(T.s("delete"), (d, w) -> { Music.removePlaylist(p); draw(); })
                    .setNegativeButton(T.s("cancel"), null).show();
            body.addView(listCard(p.name, T.f("mu_n_src", p.tracks.size(), listFrom(p)), listColor(p), Icon.MUSIC, v -> open(p), del, p.tracks),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        }
        body.addView(sourceRow(Icon.PLUS, 0xFF475569, T.s("mu_add_list"), "Spotify • Google", v -> accounts()));
    }

    void drawPlaylist(Music.Playlist p) {
        LinearLayout top = Ui.col(a);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout br0 = Ui.row(a);
        br0.addView(Ui.iconBtn(a, Icon.BACK, Pal.text, 40, v -> back()));
        br0.addView(new View(a), Ui.lpw(1));
        top.addView(br0, Ui.lp(Ui.MATCH, Ui.WRAP));
        View cover = card("", "", p.tracks, listColor(p), p.source.equals("fav") ? Icon.HEART : Icon.MUSIC, 180, null);
        ((LinearLayout) cover).removeViews(1, 2);
        cover.setClickable(false);
        top.addView(cover, Ui.lp(Ui.WRAP, Ui.WRAP));
        TextView t = Ui.text(a, p.name, 21, Pal.text, true);
        t.setGravity(Gravity.CENTER);
        top.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));
        TextView s = Ui.text(a, T.f("mu_n_src", p.tracks.size(), listFrom(p)), 12.5f, Pal.sub, false);
        s.setGravity(Gravity.CENTER);
        top.addView(s, Ui.lp(Ui.MATCH, Ui.WRAP));
        body.addView(top, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));
        if (p.tracks.isEmpty()) { body.addView(empty(Icon.HEART, T.s("mu_favs_empty"))); return; }
        LinearLayout br = Ui.row(a);
        br.addView(Ui.button(a, Icon.PLAY, T.s("mu_play_all"), 0, v -> Music.play(a, p.tracks, 0)), Ui.lpw(1));
        br.addView(Ui.button(a, Icon.SHUFFLE, T.s("mu_shuffle"), 2, v -> {
            ArrayList<Music.Track> l = new ArrayList<>(p.tracks);
            java.util.Collections.shuffle(l);
            Music.play(a, l, 0);
        }), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        body.addView(br, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        rows(p.tracks, p.tracks, 400);
    }

    void testView(String v) {
        if ("library".equals(v)) go(LIBRARY);
        else if ("typing".equals(v)) { box.requestFocus(); setBox("arijit"); typing(); }
        else if ("accounts".equals(v)) accounts();
        else if ("playlist".equals(v)) { for (Music.Playlist p : Music.playlists()) { open(p); return; } }
        else { go(HOME); }
    }

    // ---------------- লাইব্রেরি (নামানো গান) ----------------

    // ---------------- ফোনে নামানো গান: গান / শিল্পী / অ্যালবাম, খোঁজা আর সাজানো ----------------

    int libView;           // 0 গান, 1 শিল্পী, 2 অ্যালবাম
    boolean libByName;     // নাম অনুযায়ী সাজানো (নইলে নতুন আগে)
    String libFilter = "";
    boolean libScanning;

    void drawLibrary() {
        ArrayList<Music.Track> all = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE || it.finalUri == null || !PlayerActivity.isAudio(it) || Vault.has(it)) continue;
            all.add(Music.Track.local(Uri.parse(it.finalUri), it.name));
        }
        if (!libScanning) {   // ফাইলের ভেতরের নাম, শিল্পী, কভার পড়া (একবারই)
            libScanning = true;
            LocalMeta.scan(all, () -> { libScanning = false; if (mode == LIBRARY && libChip == 2) draw(); });
        }
        body.addView(head(T.f("mu_lib_count", all.size()), all.isEmpty() ? null : T.s("mu_play_all"), v -> Music.play(a, all, 0)));
        if (all.isEmpty()) { body.addView(empty(Icon.FOLDER, T.s("mu_lib_empty"))); return; }

        // গান / শিল্পী / অ্যালবাম আর সাজানো
        LinearLayout chips = Ui.row(a);
        String[] vn = {T.s("mu_v_songs"), T.s("mu_v_artists"), T.s("mu_v_albums")};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            chips.addView(Ui.chip(a, vn[i], libView == i, v -> { libView = k; draw(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        chips.addView(Ui.chip(a, T.s(libByName ? "mu_sort_name" : "mu_sort_new"), false, v -> { libByName = !libByName; draw(); }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        body.addView(hs, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));

        // এই তালিকার ভেতরে খোঁজা
        EditText f = new EditText(a);
        f.setSingleLine(true);
        f.setHint(T.s("mu_lib_filter"));
        f.setText(libFilter);
        f.setTextSize(14);
        f.setTextColor(Pal.text);
        f.setHintTextColor(Pal.muted);
        f.setBackground(Ui.round(Pal.card, 14, Pal.stroke, 1));
        f.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        f.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        f.setOnEditorActionListener((tv, id, ev) -> { libFilter = tv.getText().toString().trim(); draw(); hideKeys(tv); return true; });
        body.addView(f, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        ArrayList<Music.Track> l = new ArrayList<>();
        String q = Music.lower(libFilter);
        for (Music.Track t : all) {
            if (q.isEmpty() || Music.lower(t.title).contains(q) || Music.lower(t.artist).contains(q) || Music.lower(t.album).contains(q)) l.add(t);
        }
        if (libByName) java.util.Collections.sort(l, (x, y) -> Music.lower(x.title).compareTo(Music.lower(y.title)));
        if (l.isEmpty()) { body.addView(Ui.text(a, T.s("sr_none"), 13, Pal.sub, false)); return; }

        if (libView == 0) {
            for (int i = 0; i < l.size(); i++) {
                final int k = i;
                body.addView(trackRow(a, l.get(i), false, v -> Music.play(a, l, k), null), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
            }
            return;
        }
        // শিল্পী বা অ্যালবাম অনুযায়ী ভাগ
        java.util.LinkedHashMap<String, Music.Playlist> groups = new java.util.LinkedHashMap<>();
        for (Music.Track t : l) {
            String g = libView == 1 ? t.artist : t.album;
            if (g == null || g.trim().isEmpty()) g = T.s(libView == 1 ? "mu_unknown_artist" : "mu_unknown_album");
            Music.Playlist p = groups.get(g);
            if (p == null) { p = new Music.Playlist(); p.name = g; groups.put(g, p); }
            p.tracks.add(t);
        }
        ArrayList<Music.Playlist> gl = new ArrayList<>(groups.values());
        java.util.Collections.sort(gl, (x, y) -> Music.lower(x.name).compareTo(Music.lower(y.name)));
        for (Music.Playlist p : gl) {
            body.addView(listCard(p.name, T.f("mu_n_songs", p.tracks.size()), libView == 1 ? 0xFF8B5CF6 : 0xFF0EA5E9, libView == 1 ? Icon.HEADPHONES : Icon.MUSIC,
                    v -> open(p), null, p.tracks), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        }
    }

    void hideKeys(View v) {
        try { ((InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0); } catch (Exception ignored) { }
    }

    View listCard(String name, String sub, int color, int icon, View.OnClickListener open, View.OnClickListener del) {
        return listCard(name, sub, color, icon, open, del, null);
    }

    /** প্লেলিস্টের সারি: ভেতরের গানের ছবি থাকলে কভার (৪টা হলে চার ভাগের কোলাজ), নইলে রঙিন চিহ্ন */
    View listCard(String name, String sub, int color, int icon, View.OnClickListener open, View.OnClickListener del, List<Music.Track> tracks) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.card, 18, Pal.stroke, 1));
        r.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(8), Ui.dp(12));
        FrameLayout ic = new FrameLayout(a);
        ic.setBackground(Ui.grad(color, NowPlayingActivity.blend(color, 0xFF000000, 0.6f), 14));
        ArrayList<String> th = new ArrayList<>();
        if (tracks != null) for (Music.Track t : tracks) { if (t.thumb != null && !t.thumb.isEmpty() && !th.contains(t.thumb)) th.add(t.thumb); if (th.size() == 4) break; }
        if (th.size() >= 4) ic.addView(collage(th), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        else if (!th.isEmpty()) { ImageView cv = Img.round(a, 14); Img.load(cv, th.get(0)); ic.addView(cv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH)); }
        else {
            ImageView iv = new ImageView(a);
            iv.setImageDrawable(new Icon(icon, 0xFFFFFFFF, icon == Icon.HEART));
            ic.addView(iv, new FrameLayout.LayoutParams(Ui.dp(26), Ui.dp(26), Gravity.CENTER));
        }
        if (!th.isEmpty() && icon == Icon.HEART) {   // পছন্দের তালিকায় ছোট হার্ট
            ImageView hv = new ImageView(a);
            hv.setImageDrawable(new Icon(Icon.HEART, 0xFFF43F5E, true));
            hv.setBackground(Ui.round(0xFFFFFFFF, 10));
            hv.setPadding(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
            ic.addView(hv, new FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20), Gravity.END | Gravity.BOTTOM));
        }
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

    View collage(List<String> th) {
        LinearLayout g = Ui.col(a);
        g.setClipToOutline(true);
        g.setBackground(Ui.round(Pal.card2, 14));
        for (int rr = 0; rr < 2; rr++) {
            LinearLayout row = Ui.row(a);
            for (int cc = 0; cc < 2; cc++) {
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Img.load(iv, th.get(rr * 2 + cc));
                row.addView(iv, Ui.lpw(1));
            }
            g.addView(row, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        }
        return g;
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

    /** শিল্পী, সময় আর গানটা কোথায় আছে তার ছোট চিহ্ন */
    static LinearLayout subLine(Activity a, Music.Track t) {
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(3), 0, 0);
        List<String> l = MusicIndex.labels(MusicIndex.sources(t));
        for (int i = 0; i < Math.min(2, l.size()); i++) {
            int col = MusicIndex.color(l.get(i));
            TextView p = Ui.one(a, l.get(i), 9.5f, col, true);
            p.setPadding(Ui.dp(5), 0, Ui.dp(5), Ui.dp(1));
            p.setBackground(Ui.round((col & 0x00FFFFFF) | 0x22000000, 6));
            r.addView(p, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 5, 0));
        }
        TextView sub = Ui.one(a, Music.sub(t), 12, Pal.sub, false);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setTag("sub");
        r.addView(sub, Ui.lpw(1));
        return r;
    }

    /** একটা গানের সারি: ছবি, নাম, উৎস আর শিল্পী, পাশে মেনু */
    static LinearLayout trackRow(Activity a, Music.Track t, boolean now, View.OnClickListener click, View.OnClickListener more) {
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(6), Ui.dp(7), Ui.dp(2), Ui.dp(7));
        r.setBackground(now ? Ui.round(Pal.glow, 14, Pal.accent, 1.2f) : Ui.round(0x00000000, 14));
        ImageView iv = Img.round(a, 10);
        if (t.thumb == null || t.thumb.isEmpty()) {
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
            iv.setImageDrawable(new Icon(Icon.MUSIC, Pal.accent));
        } else Img.load(iv, t.thumb);
        r.addView(iv, Ui.lp(Ui.dp(52), Ui.dp(52)));
        LinearLayout c = Ui.col(a);
        TextView tt = Ui.one(a, t.title.isEmpty() ? t.url : t.title, 14.5f, now ? Pal.accent : Pal.text, true);
        tt.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(tt);
        c.addView(subLine(a, t));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 4, 0));
        if (now) r.addView(Ui.icon(a, Icon.HEADPHONES, Pal.accent, 22), Ui.margins(Ui.lp(Ui.dp(22), Ui.dp(22)), 0, 0, 10, 0));
        if (more != null) r.addView(Ui.iconBtn(a, Icon.MORE, Pal.sub, 40, more));
        Ui.press(r, 14);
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
                case 3: Ui.toast(a, T.s(Music.toggleFav(t) ? "mu_faved" : "mu_unfaved")); MusicIndex.invalidate(); if (mode == LIBRARY) draw(); break;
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
