package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** পাঠানোর ফাইল বাছার পাতা: ফাইল, ভিডিও, অ্যাপ, ছবি, গান — থাম্বনেইলসহ। বাছা ফাইল Share.picked-এ যায়। */
public class PickActivity extends Activity {
    private static final String[] KINDS = {Media.PHOTOS, Media.VIDEOS, Media.MUSIC, Media.APPS, Media.FILES};
    private static final String[] NAMES = {"sh_photos", "sh_videos", "sh_music", "sh_apps", "sh_files"};
    private static final int REQ_DOC = 11;

    private String kind = Media.PHOTOS;
    private List<Media.Entry> items = new ArrayList<>();
    private final LinkedHashMap<String, Share.Xfer> chosen = new LinkedHashMap<>();
    private LinearLayout tabs, note;
    private GridView grid;
    private TextView count, next, all;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> thumbs = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap v) { return v.getByteCount(); }
    };
    private int loading;
    private boolean asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        for (Share.Xfer x : Share.picked) if (x.state != 2) chosen.put(x.uri != null ? x.uri.toString() : x.file.getPath(), x);
        String k = getIntent().getStringExtra("kind");
        if (k != null) kind = k;

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Pal.bg);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(12), Ui.dp(4));
        bar.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 40, v -> finish()));
        bar.addView(Ui.one(this, T.s("sh_pick_title"), 19, Pal.text, true), Ui.margins(Ui.lpw(1), 6, 0, 0, 0));
        all = Ui.chip(this, T.s("sel_all"), false, v -> selectAll());
        bar.addView(all);
        root.addView(bar);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = Ui.row(this);
        tabs.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(8));
        hs.addView(tabs);
        root.addView(hs);

        note = Ui.col(this);
        note.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
        root.addView(note);

        grid = new GridView(this);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(Ui.dp(4));
        grid.setVerticalSpacing(Ui.dp(4));
        grid.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(8));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, i, id) -> toggle(items.get(i)));
        root.addView(grid, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        LinearLayout foot = Ui.row(this);
        foot.setBackgroundColor(Pal.card);
        foot.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(12), Ui.dp(12));
        count = Ui.one(this, "", 14, Pal.text, true);
        foot.addView(count, Ui.lpw(1));
        next = Ui.chip(this, T.s("sh_next"), true, v -> done());
        next.setTextSize(15);
        foot.addView(next);
        root.addView(foot);
        setContentView(root);
        load();
    }

    private void load() {
        tabs.removeAllViews();
        for (int i = 0; i < KINDS.length; i++) {
            final String k = KINDS[i];
            tabs.addView(Ui.chip(this, T.s(NAMES[i]), k.equals(kind), v -> { if (!k.equals(kind)) { kind = k; asked = false; load(); } }),
                    Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        note.removeAllViews();
        boolean images = kind.equals(Media.PHOTOS) || kind.equals(Media.VIDEOS);
        grid.setNumColumns(images ? 3 : kind.equals(Media.APPS) ? 4 : 1);
        if (kind.equals(Media.FILES)) {
            note.addView(Ui.button(this, Icon.FOLDER, T.s("sh_other_file"), 2, v -> browse()), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 6));
            note.addView(Ui.text(this, T.s("sh_files_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 0, 2, 6));
        }
        if (!Media.allowed(this, kind)) {
            note.addView(Ui.text(this, T.s("sh_need_perm"), 14, Pal.text, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 8, 2, 8));
            note.addView(Ui.button(this, 0, T.s("sh_allow"), 0, v -> ask()));
            if (!asked) ask();
        }
        items = new ArrayList<>();
        adapter.notifyDataSetChanged();
        final int turn = ++loading;
        final String k = kind;
        pool.execute(() -> {
            List<Media.Entry> l = Media.list(getApplicationContext(), k);
            l.removeIf(e -> e.splits != null);   // কয়েক টুকরোর অ্যাপ শুধু যুক্ত পিসি নিতে পারে
            runOnUiThread(() -> {
                if (turn != loading) return;
                items = l;
                adapter.notifyDataSetChanged();
                if (l.isEmpty() && Media.allowed(this, k)) note.addView(Ui.text(this, T.s("sh_nothing"), 13.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 8, 2, 8));
                android.util.Log.i("SmartDM", "PICK " + k + " count=" + l.size());
                foot();
            });
        });
        foot();
    }

    private void ask() {
        asked = true;
        requestPermissions(Media.permissions(kind), 1);
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        if (Media.allowed(this, kind)) load();
        else if (r.length > 0) Ui.toast(this, T.s("sh_perm_denied"));
    }

    private void toggle(Media.Entry e) {
        if (chosen.remove(e.key()) == null) chosen.put(e.key(), Media.xfer(this, e));
        adapter.notifyDataSetChanged();
        foot();
    }

    private void selectAll() {
        boolean every = !items.isEmpty();
        for (Media.Entry e : items) every &= chosen.containsKey(e.key());
        for (Media.Entry e : items) {
            if (every) chosen.remove(e.key());
            else if (!chosen.containsKey(e.key()) && chosen.size() < 2000) chosen.put(e.key(), Media.xfer(this, e));
        }
        adapter.notifyDataSetChanged();
        foot();
    }

    private void foot() {
        long total = 0;
        for (Share.Xfer x : chosen.values()) total += Math.max(0, x.size);
        count.setText(chosen.isEmpty() ? T.s("sh_pick_first") : T.f("sh_picked", chosen.size(), Fmt.size(total)));
        next.setAlpha(chosen.isEmpty() ? 0.45f : 1f);
    }

    private void done() {
        if (chosen.isEmpty()) { Ui.toast(this, T.s("sh_pick_first")); return; }
        Share.picked.clear();
        Share.picked.addAll(chosen.values());
        for (Share.Xfer x : Share.picked) x.state = 0;
        setResult(RESULT_OK);
        finish();
    }

    /** ফোনের অন্য যেকোনো ফাইল: Android-এর নিজের বাছার পাতা */
    private void browse() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_DOC); } catch (Exception e) { Ui.toast(this, e.getMessage()); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_DOC || res != RESULT_OK || data == null) return;
        ArrayList<Uri> got = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) got.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) got.add(data.getData());
        for (Uri u : got) chosen.put(u.toString(), Share.item(this, u, null));
        foot();
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    // ---------- তালিকা ----------

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            Media.Entry e = items.get(i);
            boolean on = chosen.containsKey(e.key());
            if (kind.equals(Media.PHOTOS) || kind.equals(Media.VIDEOS)) return tile(e, on);
            if (kind.equals(Media.APPS)) return app(e, on);
            return line(e, on);
        }
    };

    private ImageView picture(Media.Entry e, ImageView.ScaleType scale) {
        ImageView v = new ImageView(this);
        v.setScaleType(scale);
        String key = kind + ":" + e.id;
        v.setTag(key);
        Bitmap b = thumbs.get(key);
        if (b != null) v.setImageBitmap(b);
        else {
            final String k = kind;
            pool.execute(() -> {
                Bitmap t = Media.thumb(getApplicationContext(), k, e, 256);
                if (t == null) return;
                thumbs.put(key, t);
                v.post(() -> { if (key.equals(v.getTag())) v.setImageBitmap(t); });
            });
        }
        return v;
    }

    private TextView tick(boolean on) {
        TextView t = Ui.one(this, on ? "✔" : "", 13, Pal.onAccent, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(on ? Pal.accent : 0x55000000, 11, 0xFFFFFFFF, 1.4f));
        return t;
    }

    private View tile(Media.Entry e, boolean on) {
        final int side = (getResources().getDisplayMetrics().widthPixels - Ui.dp(16) - Ui.dp(8)) / 3;
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Pal.card2);
        f.addView(picture(e, ImageView.ScaleType.CENTER_CROP), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        if (on) { View dim = new View(this); dim.setBackgroundColor(0x5522D3EE); f.addView(dim); }
        if (kind.equals(Media.VIDEOS)) {
            TextView s = Ui.one(this, "▶ " + Fmt.size(e.size), 11, 0xFFFFFFFF, true);
            s.setBackgroundColor(0x88000000);
            s.setPadding(Ui.dp(5), Ui.dp(2), Ui.dp(5), Ui.dp(2));
            f.addView(s, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.START));
        }
        f.addView(tick(on), new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.TOP | Gravity.END));
        f.setLayoutParams(new android.widget.AbsListView.LayoutParams(Ui.MATCH, side));
        f.setContentDescription(e.name);
        return f;
    }

    private View app(Media.Entry e, boolean on) {
        LinearLayout c = Ui.col(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        if (on) c.setBackground(Ui.round(Pal.glow, 14, Pal.accent, 1.4f));
        c.addView(picture(e, ImageView.ScaleType.FIT_CENTER), Ui.lp(Ui.dp(48), Ui.dp(48)));
        TextView n = Ui.one(this, e.name.replaceFirst("\\.apk$", ""), 12, Pal.text, on);
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setGravity(Gravity.CENTER);
        c.addView(n, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 0));
        TextView size = Ui.one(this, Fmt.size(e.size), 11, Pal.sub, false);
        size.setGravity(Gravity.CENTER);
        c.addView(size, Ui.lp(Ui.MATCH, Ui.WRAP));
        return c;
    }

    private View line(Media.Entry e, boolean on) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(8), Ui.dp(9), Ui.dp(8), Ui.dp(9));
        if (on) r.setBackground(Ui.round(Pal.glow, 12));
        FrameLayout f = new FrameLayout(this);
        String ext = e.name.contains(".") ? e.name.substring(e.name.lastIndexOf('.') + 1).toUpperCase(java.util.Locale.ROOT) : "?";
        f.addView(Ui.badge(this, ext, 44), new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));
        f.addView(picture(e, ImageView.ScaleType.CENTER_CROP), new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));
        r.addView(f, Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout t = Ui.col(this);
        t.addView(Ui.one(this, e.name, 14, Pal.text, false));
        t.addView(Ui.one(this, Fmt.size(e.size), 12, Pal.sub, false));
        r.addView(t, Ui.margins(Ui.lpw(1), 12, 0, 8, 0));
        r.addView(tick(on), Ui.lp(Ui.dp(22), Ui.dp(22)));
        return r;
    }
}
