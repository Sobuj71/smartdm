package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** এখন যে গান/ভিডিও চলছে: বড় ছবি, চালানো-থামানো, পরের গান, ভিডিও দেখা, গতি, ঘুমের টাইমার */
public class NowPlayingActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    FrameLayout root, media;
    ImageView art, playIc, repeatIc;
    SurfaceView surf;
    ProgressBar spin;
    TextView title, artist, pos, dur, errText, speedChip, sleepChip, modeChip;
    LinearLayout ytmBtn;
    ImageView bgArt;
    View bgShade;
    TextView repeatOne;
    SeekBar seek;
    LinearLayout queueBox;
    String shownKey = "", artKey = null;   // null: প্রথমবার ছবি না থাকলেও চিহ্ন বসে
    int shownQueue = -1, shownIndex = -2;
    boolean dragging;
    int baseColor;
    LinearLayout col;
    ScrollView sv;
    LinearLayout.LayoutParams mediaLp;
    long selfStart;
    boolean pipPlaying;

    static void open(Context c) {
        Intent i = new Intent(c, NowPlayingActivity.class);
        if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Pal.window(this);
        baseColor = Pal.dark ? 0xFF1E293B : 0xFFE2E8F0;
        root = new FrameLayout(this);
        paintBg(baseColor);
        // পেছনে গানের ছবিটাই ঝাপসা করে (Android 12 থেকে); তার ওপর হালকা রঙের পর্দা যাতে লেখা পড়া যায়
        bgArt = new ImageView(this);
        bgArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgArt.setAlpha(Pal.dark ? 0.55f : 0.4f);
        bgArt.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 31) {
            try { bgArt.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(Ui.dp(40), Ui.dp(40), android.graphics.Shader.TileMode.CLAMP)); } catch (Exception ignored) { }
        }
        root.addView(bgArt, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        bgShade = new View(this);
        root.addView(bgShade, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        sv = new ScrollView(this);
        sv.setFillViewport(true);
        col = Ui.col(this);
        col.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(28));
        sv.addView(col);
        root.addView(sv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ওপরের সারি
        LinearLayout top = Ui.row(this);
        top.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 42, v -> finish()));
        TextView lbl = Ui.one(this, T.s("mu_now"), 13, Pal.sub, true);
        lbl.setGravity(Gravity.CENTER);
        lbl.setLetterSpacing(0.08f);
        top.addView(lbl, Ui.lpw(1));
        top.addView(Ui.iconBtn(this, Icon.HISTORY, Pal.text, 42, v -> startActivity(new Intent(this, HistoryActivity.class).putExtra("kind", History.PLAY))));
        col.addView(top);

        // ছবি বা ভিডিও
        media = new FrameLayout(this);
        art = Img.round(this, 22);
        art.setElevation(Ui.dp(10));
        media.addView(art, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        surf = new SurfaceView(this);
        surf.setVisibility(View.GONE);
        surf.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder s) { PlayerService.attach(s); }
            @Override public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) { }
            @Override public void surfaceDestroyed(SurfaceHolder s) { PlayerService.attach(null); }
        });
        media.addView(surf, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH, Gravity.CENTER));
        spin = new ProgressBar(this);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        media.addView(spin, new FrameLayout.LayoutParams(Ui.dp(48), Ui.dp(48), Gravity.CENTER));
        // ছবির ওপর বাঁয়ে টানলে পরের গান, ডানে টানলে আগের গান
        Swipe.attach(media, () -> PlayerService.next(this), () -> PlayerService.prev(this), null);
        media.setOnClickListener(v -> { });
        int side = getResources().getDisplayMetrics().widthPixels - Ui.dp(40);
        mediaLp = Ui.margins(Ui.lp(Ui.MATCH, Math.min(side, Ui.dp(360))), 0, 14, 0, 22);
        col.addView(media, mediaLp);

        // নাম আর শিল্পী
        LinearLayout nr = Ui.row(this);
        LinearLayout nc = Ui.col(this);
        title = Ui.text(this, "", 20, Pal.text, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        nc.addView(title);
        artist = Ui.one(this, "", 14.5f, Pal.sub, false);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        nc.addView(artist, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 0));
        nr.addView(nc, Ui.lpw(1));
        col.addView(nr);
        errText = Ui.text(this, "", 12.5f, Pal.red, false);
        errText.setVisibility(View.GONE);
        col.addView(errText, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 0));
        // SmartDM-এর প্লেয়ার না পারলে: একই গান YouTube Music-এর নিজের পাতায়, আপনার অ্যাকাউন্টে
        ytmBtn = Ui.button(this, Icon.PLAY, T.s("mu_open_ytm"), 1, v -> YtAccount.openInBrowser(this, YtAccount.musicUrl(PlayerService.current())));
        ytmBtn.setVisibility(View.GONE);
        col.addView(ytmBtn, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        // চলার দাগ
        seek = new SeekBar(this);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) pos.setText(t(p)); }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) { dragging = false; PlayerService.seekTo(s.getProgress()); }
        });
        col.addView(seek, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), -12, 16, -12, 0));
        LinearLayout tr = Ui.row(this);
        pos = Ui.one(this, "0:00", 12, Pal.sub, false);
        dur = Ui.one(this, "0:00", 12, Pal.sub, false);
        tr.addView(pos, Ui.lpw(1));
        tr.addView(dur);
        col.addView(tr);

        // বোতাম
        LinearLayout ctl = Ui.row(this);
        ctl.setGravity(Gravity.CENTER);
        FrameLayout rp = Ui.iconBtn(this, Icon.REPEAT, Pal.sub, 44, v -> { PrefsX.repeat((PrefsX.repeat() + 1) % 3); refreshRepeat(); Ui.toast(this, T.s("mu_rep" + PrefsX.repeat())); });
        repeatIc = (ImageView) rp.getChildAt(0);
        repeatOne = Ui.one(this, "1", 9.5f, Pal.onAccent, true);   // একটা গান বারবার: ছোট "১" চিহ্ন
        repeatOne.setGravity(Gravity.CENTER);
        repeatOne.setBackground(Ui.round(Pal.accent, 8));
        rp.addView(repeatOne, new FrameLayout.LayoutParams(Ui.dp(15), Ui.dp(15), Gravity.END | Gravity.TOP));
        ctl.addView(rp);
        ctl.addView(Ui.iconBtn(this, Icon.PREV, Pal.text, 54, v -> PlayerService.prev(this)), Ui.margins(Ui.lp(Ui.dp(54), Ui.dp(54)), 10, 0, 6, 0));
        FrameLayout pb = new FrameLayout(this);
        pb.setBackground(Ui.grad(Pal.accent, Pal.accent2, 40));
        pb.setElevation(Ui.dp(8));
        playIc = new ImageView(this);
        playIc.setImageDrawable(new Icon(Icon.PLAY, Pal.onAccent));
        pb.addView(playIc, new FrameLayout.LayoutParams(Ui.dp(34), Ui.dp(34), Gravity.CENTER));
        Ui.press(pb, 40);
        pb.setOnClickListener(v -> PlayerService.toggle(this));
        ctl.addView(pb, Ui.margins(Ui.lp(Ui.dp(76), Ui.dp(76)), 6, 0, 6, 0));
        ctl.addView(Ui.iconBtn(this, Icon.NEXT, Pal.text, 54, v -> PlayerService.next(this)), Ui.margins(Ui.lp(Ui.dp(54), Ui.dp(54)), 6, 0, 10, 0));
        ctl.addView(Ui.iconBtn(this, Icon.SHUFFLE, Pal.sub, 44, v -> shuffle()));
        col.addView(ctl, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 18));

        // ভিডিও, গতি, টাইমার, নামানো
        LinearLayout chips = Ui.row(this);
        modeChip = chip(Icon.VIDEO, "", v -> {
            Music.Track t = PlayerService.current();
            if (t == null || t.isLocal()) { Ui.toast(this, T.s("mu_video_na")); return; }
            PlayerService.setVideo(this, !PlayerService.videoMode);
            refreshMode();
        });
        chips.addView(modeChip, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        speedChip = chip(Icon.GAUGE, "", v -> pickSpeed());
        chips.addView(speedChip, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        sleepChip = chip(Icon.TIMER, "", v -> pickSleep());
        chips.addView(sleepChip, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        chips.addView(chip(Icon.DOWNLOAD, T.s("download"), v -> {
            Music.Track t = PlayerService.current();
            if (t != null) Music.download(this, t);
        }), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        col.addView(hs);

        // পরের গানগুলো
        TextView ql = Ui.one(this, T.s("mu_up_next"), 15, Pal.text, true);
        col.addView(ql, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 22, 0, 8));
        queueBox = Ui.col(this);
        col.addView(queueBox);

        setContentView(root);
        refreshRepeat();
        refreshMode();
        h.post(tick);
    }

    TextView chip(int icon, String label, View.OnClickListener l) {
        TextView t = Ui.one(this, label, 13.5f, Pal.text, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(14), Ui.dp(9), Ui.dp(16), Ui.dp(9));
        t.setBackground(Ui.round(Pal.dark ? 0x22FFFFFF : 0x14000000, 22, Pal.dark ? 0x33FFFFFF : 0x22000000, 1));
        Icon ic = new Icon(icon, Pal.accent);
        ic.setBounds(0, 0, Ui.dp(18), Ui.dp(18));
        t.setCompoundDrawables(ic, null, null, null);
        t.setCompoundDrawablePadding(Ui.dp(7));
        Ui.press(t, 22);
        t.setOnClickListener(l);
        return t;
    }

    void paintBg(int c) {
        int top = blend(c, Pal.bg, Pal.dark ? 0.55f : 0.35f);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, Pal.bg, Pal.bg});
        root.setBackground(g);
        if (bgShade != null) {   // ঝাপসা ছবির ওপর: ওপরে গানের রং, নিচে অ্যাপের রং
            int bgA = Pal.bg & 0x00FFFFFF;
            bgShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{(top & 0x00FFFFFF) | 0x66000000, bgA | 0xB3000000, bgA | 0xF2000000}));
        }
        getWindow().setStatusBarColor(top);
    }

    static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * t + ((b >> 16) & 255) * (1 - t));
        int g = (int) (((a >> 8) & 255) * t + ((b >> 8) & 255) * (1 - t));
        int bl = (int) ((a & 255) * t + (b & 255) * (1 - t));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            try { update(); } catch (Exception ignored) { }
            h.postDelayed(this, 500);
        }
    };

    void update() {
        Music.Track t = PlayerService.current();
        if (t == null) {
            title.setText(T.s("mu_nothing"));
            artist.setText("");
            spin.setVisibility(View.GONE);
            playIc.setImageDrawable(new Icon(Icon.PLAY, Pal.onAccent));
            return;
        }
        if (!t.key().equals(shownKey) || !title.getText().toString().equals(t.title)) {
            shownKey = t.key();
            title.setText(t.title.isEmpty() ? (PlayerService.loading ? T.s("mu_loading") : Sites.siteName(t.url)) : t.title);
            java.util.List<String> src = MusicIndex.labels(MusicIndex.sources(t));
            String from = android.text.TextUtils.join(", ", src);
            artist.setText(t.artist + (from.isEmpty() ? "" : (t.artist.isEmpty() ? "" : "  •  ") + from));
            shownQueue = -1;   // নাম পরে এলে পরের গানের তালিকাতেও বসানো
        }
        if (!t.thumb.equals(artKey)) {
            artKey = t.thumb;
            if (t.thumb.isEmpty()) {   // ছবি নেই: খালি ঘরের বদলে গানের চিহ্ন
                art.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                art.setPadding(Ui.dp(70), Ui.dp(70), Ui.dp(70), Ui.dp(70));
                art.setImageDrawable(new Icon(Icon.MUSIC, Pal.accent));
            } else {
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setPadding(0, 0, 0, 0);
                Img.load(art, t.thumb);
            }
            Img.get(t.thumb, bm -> {
                paintBg(Img.average(bm, baseColor));
                if (Build.VERSION.SDK_INT >= 31) { bgArt.setImageBitmap(bm); bgArt.setVisibility(View.VISIBLE); }
            });
            if (t.thumb.isEmpty()) bgArt.setVisibility(View.GONE);
        }
        boolean video = PlayerService.videoMode && !t.isLocal();
        surf.setVisibility(video ? View.VISIBLE : View.GONE);
        if (video) fitSurface();
        if (Pip.inPip(this) && pipPlaying != PlayerService.playing()) {   // ছোট জানালার চালান/থামান বোতাম ঠিক রাখা
            pipPlaying = PlayerService.playing();
            int[] vs = PlayerService.videoSize();
            try { setPictureInPictureParams(Pip.params(this, vs[0], vs[1], true)); } catch (Exception ignored) { }
        }
        art.setVisibility(video ? View.INVISIBLE : View.VISIBLE);
        spin.setVisibility(PlayerService.loading ? View.VISIBLE : View.GONE);
        boolean pl = PlayerService.playing();
        playIc.setImageDrawable(new Icon(pl ? Icon.PAUSE : Icon.PLAY, Pal.onAccent));
        int d = PlayerService.duration(), p = PlayerService.position();
        if (d <= 0) d = t.dur * 1000;
        if (!dragging) {
            seek.setMax(Math.max(1, d));
            seek.setProgress(p);
            pos.setText(t(p));
        }
        dur.setText(t(d));
        String err = PlayerService.error;
        errText.setVisibility(err != null && !PlayerService.loading ? View.VISIBLE : View.GONE);
        if (err != null) errText.setText((err.equals(T.s("cant_play")) ? err : T.s("cant_play") + ": " + err) + " • " + T.s("mu_try_ytm"));
        ytmBtn.setVisibility(err != null && !PlayerService.loading && Music.ytId(t.url) != null ? View.VISIBLE : View.GONE);
        speedChip.setText(String.format(Locale.US, "%.2gx", PrefsX.speed()));
        long left = PlayerService.sleepAt - System.currentTimeMillis();
        sleepChip.setText(PlayerService.sleepEndOfTrack ? T.s("mu_sleep_end") : PlayerService.sleepAt > 0 && left > 0 ? T.f("mu_sleep_left", (int) Math.ceil(left / 60000.0)) : T.s("mu_sleep"));
        List<Music.Track> q = PlayerService.snapshot();
        if (q.size() != shownQueue || PlayerService.index != shownIndex) { shownQueue = q.size(); shownIndex = PlayerService.index; drawQueue(q); }
    }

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

    void drawQueue(List<Music.Track> q) {
        queueBox.removeAllViews();
        int at = PlayerService.index;
        int shown = 0;
        for (int i = 0; i < q.size() && shown < 40; i++) {
            if (i < at) continue;
            final int k = i;
            Music.Track t = q.get(i);
            LinearLayout r = trackRow(this, t, i == at, v -> PlayerService.jump(this, k), i == at ? null : v -> queueMenu(v, k));
            queueBox.addView(r, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 8));
            shown++;
        }
        if (q.size() <= 1) queueBox.addView(Ui.text(this, T.s("mu_queue_hint"), 13, Pal.sub, false));
    }

    /** পরের গানের তালিকা সাজানো: এর পরে চালান, ওপরে/নিচে সরান, সরিয়ে দিন */
    void queueMenu(View anchor, int k) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(this, anchor);
        int at = PlayerService.index;
        if (k != at + 1) pm.getMenu().add(0, 1, 0, T.s("mu_q_next"));
        if (k > at + 1) pm.getMenu().add(0, 2, 1, T.s("mu_q_up"));
        if (k < PlayerService.queue.size() - 1) pm.getMenu().add(0, 3, 2, T.s("mu_q_down"));
        pm.getMenu().add(0, 4, 3, T.s("mu_q_remove"));
        pm.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: PlayerService.move(k, PlayerService.index + 1); break;
                case 2: PlayerService.move(k, k - 1); break;
                case 3: PlayerService.move(k, k + 1); break;
                case 4: PlayerService.remove(k); break;
            }
            shownQueue = -1;
            update();
            return true;
        });
        pm.show();
    }

    void shuffle() {
        synchronized (PlayerService.queue) {
            int at = PlayerService.index;
            if (PlayerService.queue.size() - at > 2) Collections.shuffle(PlayerService.queue.subList(at + 1, PlayerService.queue.size()));
        }
        shownQueue = -1;
        Ui.toast(this, T.s("mu_shuffled"));
    }

    void refreshRepeat() {
        int r = PrefsX.repeat();
        repeatIc.setImageDrawable(new Icon(Icon.REPEAT, r == 0 ? Pal.muted : Pal.accent));
        repeatOne.setVisibility(r == 2 ? View.VISIBLE : View.GONE);
    }

    void refreshMode() {
        modeChip.setText(T.s(PlayerService.videoMode ? "mu_mode_video" : "mu_mode_audio"));
        Icon ic = new Icon(PlayerService.videoMode ? Icon.VIDEO : Icon.HEADPHONES, Pal.accent);
        ic.setBounds(0, 0, Ui.dp(18), Ui.dp(18));
        modeChip.setCompoundDrawables(ic, null, null, null);
    }

    void pickSpeed() {
        final float[] v = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        String[] n = new String[v.length];
        for (int i = 0; i < v.length; i++) n[i] = String.format(Locale.US, "%.2gx", v[i]);
        new AlertDialog.Builder(this).setTitle(T.s("mu_speed")).setItems(n, (d, w) -> PlayerService.speed(v[w])).show();
    }

    void pickSleep() {
        final int[] v = {0, 15, 30, 45, 60, 90, -1};
        String[] n = {T.s("mu_sleep_off"), T.f("mu_min", 15), T.f("mu_min", 30), T.f("mu_min", 45), T.f("mu_min", 60), T.f("mu_min", 90), T.s("mu_sleep_end")};
        new AlertDialog.Builder(this).setTitle(T.s("mu_sleep")).setItems(n, (d, w) -> {
            PlayerService.sleep(v[w]);
            Ui.toast(this, v[w] == 0 ? T.s("mu_sleep_off") : n[w]);
        }).show();
    }

    /** ভিডিওর আসল মাপ অনুযায়ী পর্দা বসানো (টেনে লম্বা না হয়) */
    void fitSurface() {
        int[] vs = PlayerService.videoSize();
        int W = media.getWidth(), H = media.getHeight();
        if (vs[0] <= 0 || vs[1] <= 0 || W <= 0 || H <= 0) return;
        float sc = Math.min((float) W / vs[0], (float) H / vs[1]);
        int w = Math.round(vs[0] * sc), hh = Math.round(vs[1] * sc);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surf.getLayoutParams();
        if (lp.width == w && lp.height == hh) return;
        lp.width = w;
        lp.height = hh;
        lp.gravity = Gravity.CENTER;
        surf.setLayoutParams(lp);
        media.setBackgroundColor(Color.BLACK);
    }

    // ---------------- ভাসমান ছোট ভিডিও ----------------

    @Override public void startActivity(Intent i, Bundle o) { selfStart = android.os.SystemClock.uptimeMillis(); super.startActivity(i, o); }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (android.os.SystemClock.uptimeMillis() - selfStart < 1500) return;
        Music.Track t = PlayerService.current();
        if (t == null || t.isLocal() || !PlayerService.videoMode || !PlayerService.playing()) return;   // শুধু গান হলে নোটিফিকেশনেই চলবে
        int[] vs = PlayerService.videoSize();
        pipPlaying = true;
        Pip.enter(this, vs[0], vs[1], true);
    }

    @Override public void onPictureInPictureModeChanged(boolean on, android.content.res.Configuration c) {
        super.onPictureInPictureModeChanged(on, c);
        for (int i = 0; i < col.getChildCount(); i++) { View v = col.getChildAt(i); if (v != media) v.setVisibility(on ? View.GONE : View.VISIBLE); }
        if (on) {
            col.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams lp = Ui.lp(Ui.MATCH, Ui.MATCH);
            media.setLayoutParams(lp);
            art.setVisibility(View.GONE);
        } else {
            col.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(28));
            media.setLayoutParams(mediaLp);
            errText.setVisibility(View.GONE);
        }
        android.util.Log.i("SmartDM", "PIP player " + on);
    }

    static String t(int ms) { int s = Math.max(0, ms / 1000); return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60); }

    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }
}
