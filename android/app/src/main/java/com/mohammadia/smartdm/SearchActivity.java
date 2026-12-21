package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** অ্যাপের ভেতরে নাম লিখে ভিডিও খোঁজা (YouTube), ছবিসহ ফল, চাপলে নামানোর পাতা */
public class SearchActivity extends Activity {
    static final int MAX = 20;
    static final LruCache<String, Bitmap> thumbs = new LruCache<>(60);
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(3);
    EditText box;
    LinearLayout list;
    ProgressBar spin;
    TextView note;
    int job;

    static void open(Context c, String q) {
        Intent i = new Intent(c, SearchActivity.class).putExtra("q", q == null ? "" : q);
        if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    static class Hit { String url, title, channel, thumb, id; int dur; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Pal.bg);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(8));
        bar.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 38, v -> finish()));
        box = new EditText(this);
        box.setSingleLine(true);
        box.setHint(T.s("sr_hint"));
        box.setHintTextColor(Pal.muted);
        box.setTextColor(Pal.text);
        box.setTextSize(15);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setBackground(Ui.round(Pal.card2, 20, Pal.stroke, 1));
        box.setPadding(Ui.dp(14), Ui.dp(9), Ui.dp(14), Ui.dp(9));
        box.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { search(); return true; }
            return false;
        });
        bar.addView(box, Ui.margins(Ui.lpw(1), 4, 0, 8, 0));
        TextView go = Ui.chip(this, T.s("sr_go"), true, v -> search());
        bar.addView(go);
        root.addView(bar);
        spin = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        spin.setIndeterminate(true);
        spin.setVisibility(View.GONE);
        root.addView(spin, Ui.lp(Ui.MATCH, Ui.dp(4)));
        note = Ui.text(this, T.s("sr_note"), 13, Pal.sub, false);
        note.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(4));
        root.addView(note);
        ScrollView sv = new ScrollView(this);
        list = Ui.col(this);
        list.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(24));
        sv.addView(list);
        root.addView(sv, Ui.lp(Ui.MATCH, 0));
        ((LinearLayout.LayoutParams) sv.getLayoutParams()).weight = 1;
        setContentView(root);
        String q = getIntent().getStringExtra("q");
        if (q != null && !q.trim().isEmpty()) { box.setText(q); search(); }
        else box.requestFocus();
    }

    void search() {
        String q = box.getText().toString().trim();
        if (q.isEmpty()) return;
        // লিংক দিলে সরাসরি নামানোর পাতা
        String link = Sites.extract(q);
        if (link != null && q.startsWith("http")) { startActivity(new Intent(this, AddActivity.class).putExtra("url", link)); return; }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(box.getWindowToken(), 0);
        final int my = ++job;
        list.removeAllViews();
        spin.setVisibility(View.VISIBLE);
        note.setText(Hub.ytDone ? T.f("sr_searching", q) : T.s("yt_loading"));
        new Thread(() -> {
            try {
                if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
                ArrayList<Hit> hits = fetch(q);
                h.post(() -> { if (my == job && !isFinishing()) show(q, hits); });
            } catch (Throwable e) {
                String m = VideoJob.friendly(e);
                h.post(() -> { if (my == job && !isFinishing()) { spin.setVisibility(View.GONE); note.setText(T.s("sr_failed") + ": " + m); } });
            }
        }, "search").start();
    }

    static ArrayList<Hit> fetch(String q) throws Exception {
        YoutubeDLRequest r = new YoutubeDLRequest("ytsearch" + MAX + ":" + q);
        r.addOption("-J");
        r.addOption("--flat-playlist");
        YoutubeDLResponse res = YoutubeDL.getInstance().execute(r, "smartdm-search", null);
        JSONObject j = new JSONObject(res.getOut());
        JSONArray arr = j.optJSONArray("entries");
        ArrayList<Hit> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e == null) continue;
            Hit x = new Hit();
            x.id = e.optString("id", "");
            x.url = e.optString("url", "");
            if (!x.url.startsWith("http") && !x.id.isEmpty()) x.url = "https://www.youtube.com/watch?v=" + x.id;
            if (!x.url.startsWith("http")) continue;
            x.title = e.optString("title", "");
            x.channel = e.optString("channel", e.optString("uploader", ""));
            x.dur = (int) e.optDouble("duration", 0);
            x.thumb = x.id.isEmpty() ? "" : "https://i.ytimg.com/vi/" + x.id + "/mqdefault.jpg";
            out.add(x);
        }
        return out;
    }

    void show(String q, ArrayList<Hit> hits) {
        spin.setVisibility(View.GONE);
        note.setText(hits.isEmpty() ? T.s("sr_none") : T.f("sr_count", hits.size(), q));
        for (Hit x : hits) list.addView(row(x), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
    }

    View row(Hit x) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(10), Ui.dp(8));
        r.setBackground(Ui.round(Pal.card, 14, Pal.stroke, 1));
        Ui.press(r, 14);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Pal.card2, 10));
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(10)); }
        });
        iv.setClipToOutline(true);
        r.addView(iv, Ui.lp(Ui.dp(120), Ui.dp(68)));
        loadThumb(iv, x.thumb);
        LinearLayout c = Ui.col(this);
        TextView t = Ui.text(this, x.title.isEmpty() ? x.url : x.title, 14, Pal.text, true);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(t);
        String meta = x.channel + (x.dur > 0 ? (x.channel.isEmpty() ? "" : " • ") + Fmt.dur(x.dur) : "");
        if (!meta.isEmpty()) c.addView(Ui.one(this, meta, 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 0));
        r.addView(c, Ui.margins(Ui.lpw(1), 10, 0, 6, 0));
        r.addView(Ui.icon(this, Icon.DOWNLOAD, Pal.accent, 24));
        r.setOnClickListener(v -> startActivity(new Intent(this, AddActivity.class).putExtra("url", x.url)));
        return r;
    }

    void loadThumb(ImageView iv, String url) {
        if (url == null || url.isEmpty()) return;
        Bitmap c = thumbs.get(url);
        if (c != null) { iv.setImageBitmap(c); return; }
        iv.setTag(url);
        pool.execute(() -> {
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
                con.setConnectTimeout(10000);
                con.setReadTimeout(15000);
                try (InputStream in = con.getInputStream()) {
                    Bitmap bm = BitmapFactory.decodeStream(in);
                    if (bm == null) return;
                    thumbs.put(url, bm);
                    h.post(() -> { if (url.equals(iv.getTag())) iv.setImageBitmap(bm); });
                } finally { con.disconnect(); }
            } catch (Exception ignored) { }
        });
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }
}
