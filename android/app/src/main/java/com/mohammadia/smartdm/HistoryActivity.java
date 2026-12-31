package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** হিস্টরি: ব্রাউজারে খোলা পাতা আর শোনা গান/দেখা ভিডিও; খোঁজা, একটা মোছা, সব মোছা */
public class HistoryActivity extends Activity {
    int kind;
    LinearLayout list;
    EditText box;
    TextView[] tabs = new TextView[2];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        kind = getIntent().getIntExtra("kind", History.WEB);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Pal.bg);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(6));
        bar.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 40, v -> finish()));
        bar.addView(Ui.one(this, T.s("hi_title"), 19, Pal.text, true), Ui.margins(Ui.lpw(1), 6, 0, 0, 0));
        bar.addView(Ui.iconBtn(this, Icon.TRASH, Pal.sub, 40, v -> clearAll()));
        root.addView(bar);

        LinearLayout seg = Ui.row(this);
        seg.setBackground(Ui.round(Pal.card2, 14, Pal.stroke, 1));
        seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        String[] n = {T.s("hi_web"), T.s("hi_play")};
        for (int i = 0; i < 2; i++) {
            final int k = i;
            TextView t = Ui.one(this, n[i], 14, Pal.text, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            t.setOnClickListener(v -> { kind = k; draw(); });
            tabs[i] = t;
            seg.addView(t, Ui.lpw(1));
        }
        root.addView(seg, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 14, 4, 14, 10));

        box = new EditText(this);
        box.setSingleLine(true);
        box.setHint(T.s("hi_search"));
        box.setHintTextColor(Pal.muted);
        box.setTextColor(Pal.text);
        box.setTextSize(14.5f);
        box.setBackground(Ui.round(Pal.card2, 16, Pal.stroke, 1));
        box.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        Icon si = new Icon(Icon.SEARCH, Pal.sub);
        si.setBounds(0, 0, Ui.dp(18), Ui.dp(18));
        box.setCompoundDrawables(si, null, null, null);
        box.setCompoundDrawablePadding(Ui.dp(8));
        box.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { draw(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        root.addView(box, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 14, 0, 14, 10));

        ScrollView sv = new ScrollView(this);
        list = Ui.col(this);
        list.setPadding(Ui.dp(14), 0, Ui.dp(14), Ui.dp(24));
        sv.addView(list);
        root.addView(sv, Ui.lp(Ui.MATCH, 0));
        ((LinearLayout.LayoutParams) sv.getLayoutParams()).weight = 1;
        setContentView(root);
        draw();
    }

    void draw() {
        for (int i = 0; i < 2; i++) {
            boolean on = i == kind;
            tabs[i].setBackground(on ? Ui.round(Pal.accent, 11) : Ui.round(0x00000000, 11));
            tabs[i].setTextColor(on ? Pal.onAccent : Pal.text);
            Ui.press(tabs[i], 11);
        }
        list.removeAllViews();
        if (!PrefsX.keepHistory()) list.addView(note(T.s("hi_off")));
        List<History.Entry> l = History.of(kind, box.getText().toString());
        if (l.isEmpty()) { list.addView(note(T.s("hi_empty"))); return; }
        String lastDay = "";
        SimpleDateFormat df = new SimpleDateFormat("d MMMM yyyy", T.bn ? new Locale("bn", "BD") : Locale.US);
        for (History.Entry e : l) {
            String day = df.format(new Date(e.time));
            if (!day.equals(lastDay)) {
                lastDay = day;
                TextView d = Ui.one(this, dayName(e.time, day), 12.5f, Pal.accent, true);
                list.addView(d, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 10, 0, 6));
            }
            list.addView(row(e), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 6));
        }
    }

    LinearLayout row(History.Entry e) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(10), Ui.dp(9), Ui.dp(2), Ui.dp(9));
        r.setBackground(Ui.round(Pal.card, 14, Pal.stroke, 1));
        ImageView iv = Img.round(this, 10);
        if (e.kind == History.PLAY && e.thumb != null && !e.thumb.isEmpty()) {
            Img.load(iv, e.thumb);
            r.addView(iv, Ui.lp(Ui.dp(64), Ui.dp(40)));
        } else {
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
            Img.load(iv, Logos.url(Sites.host(e.url), 64));
            r.addView(iv, Ui.lp(Ui.dp(36), Ui.dp(36)));
        }
        LinearLayout c = Ui.col(this);
        TextView t = Ui.text(this, e.title, 14, Pal.text, true);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t);
        String sub = e.kind == History.PLAY ? (e.sub == null || e.sub.isEmpty() ? Sites.siteName(e.url) : e.sub) : Sites.host(e.url);
        c.addView(Ui.one(this, time(e.time) + " • " + sub, 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 0));
        r.addView(c, Ui.margins(Ui.lpw(1), 10, 0, 4, 0));
        FrameLayout x = Ui.iconBtn(this, Icon.CLOSE, Pal.muted, 36, v -> { History.remove(e); draw(); });
        r.addView(x);
        Ui.press(r, 14);
        r.setOnClickListener(v -> open(e));
        return r;
    }

    void open(History.Entry e) {
        if (e.kind == History.PLAY) {
            Music.Track t = new Music.Track();
            t.url = e.url; t.title = e.title; t.artist = e.sub == null ? "" : e.sub; t.thumb = e.thumb == null ? "" : e.thumb;
            String id = Music.ytId(e.url);
            t.id = id == null ? "" : id;
            ArrayList<Music.Track> l = new ArrayList<>();
            l.add(t);
            Music.play(this, l, 0);
        } else {
            startActivity(new Intent(this, MainActivity.class).putExtra("open_url", e.url).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        }
    }

    void clearAll() {
        new AlertDialog.Builder(this).setMessage(T.s(kind == History.WEB ? "hi_clear_web" : "hi_clear_play"))
                .setPositiveButton(T.s("delete"), (d, w) -> { History.clear(kind); draw(); })
                .setNegativeButton(T.s("cancel"), null).show();
    }

    TextView note(String s) {
        TextView t = Ui.text(this, s, 13.5f, Pal.sub, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(10), Ui.dp(30), Ui.dp(10), Ui.dp(10));
        return t;
    }

    static String time(long t) { return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(t)); }

    static String dayName(long t, String fallback) {
        long d0 = startOfDay(System.currentTimeMillis());
        if (t >= d0) return T.s("hi_today");
        if (t >= d0 - 86400_000L) return T.s("hi_yesterday");
        return fallback;
    }

    static long startOfDay(long now) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0); c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** কতক্ষণ আগে */
    static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return T.s("hi_now");
        if (s < 3600) return T.f("hi_min_ago", s / 60);
        if (s < 86400) return T.f("hi_hour_ago", s / 3600);
        return T.f("hi_day_ago", s / 86400);
    }
}
