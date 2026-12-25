package com.mohammadia.smartdm;

import android.app.Activity;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** নিচের ছোট প্লেয়ার: যেকোনো ট্যাবে থাকলেও এখনকার গান দেখা, থামানো, পরেরটা */
final class MiniPlayer {
    final Activity a;
    final LinearLayout view;
    final ImageView art, playIc;
    final TextView title, sub;
    final ProgressBar bar;
    String shownThumb;   // null: প্রথমবার ছবি না থাকলেও গানের চিহ্ন বসে
    boolean suppressed;   // ব্রাউজারে পুরো পর্দার সময় লুকানো

    MiniPlayer(Activity a) {
        this.a = a;
        view = Ui.col(a);
        view.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(4));
        LinearLayout card = Ui.col(a);
        card.setBackground(Ui.round(Pal.card2, 16, Pal.stroke, 1));
        card.setElevation(Ui.dp(3));
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(8), Ui.dp(7), Ui.dp(4), Ui.dp(5));
        art = Img.round(a, 10);
        r.addView(art, Ui.lp(Ui.dp(42), Ui.dp(42)));
        LinearLayout c = Ui.col(a);
        title = Ui.one(a, "", 14, Pal.text, true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        sub = Ui.one(a, "", 12, Pal.sub, false);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(title);
        c.addView(sub);
        r.addView(c, Ui.margins(Ui.lpw(1), 10, 0, 4, 0));
        FrameLayout pb = Ui.iconBtn(a, Icon.PLAY, Pal.text, 42, v -> PlayerService.toggle(a));
        playIc = (ImageView) pb.getChildAt(0);
        r.addView(pb);
        r.addView(Ui.iconBtn(a, Icon.NEXT, Pal.text, 40, v -> PlayerService.next(a)));
        r.addView(Ui.iconBtn(a, Icon.CLOSE, Pal.muted, 36, v -> { PlayerService.stop(a); view.setVisibility(View.GONE); }));
        card.addView(r);
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Pal.track));
        card.addView(bar, Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(3)), 12, 0, 12, 4));
        Ui.press(card, 16);
        card.setOnClickListener(v -> NowPlayingActivity.open(a));
        Swipe.attach(card, () -> PlayerService.next(a), () -> PlayerService.prev(a), () -> NowPlayingActivity.open(a));
        view.addView(card);
        view.setVisibility(View.GONE);
    }

    void refresh() {
        Music.Track t = PlayerService.current();
        if (suppressed || t == null || !PlayerService.active()) { view.setVisibility(View.GONE); return; }
        view.setVisibility(View.VISIBLE);
        title.setText(t.title.isEmpty() ? T.s("mu_loading") : t.title);
        sub.setText(PlayerService.loading ? T.s("mu_loading") : PlayerService.error != null ? PlayerService.error : t.artist);
        if (!t.thumb.equals(shownThumb)) {
            shownThumb = t.thumb;
            if (t.thumb.isEmpty()) {
                art.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
                art.setImageDrawable(new Icon(Icon.MUSIC, Pal.accent));
            } else {
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setPadding(0, 0, 0, 0);
                Img.load(art, t.thumb);
            }
        }
        playIc.setImageDrawable(new Icon(PlayerService.playing() ? Icon.PAUSE : Icon.PLAY, Pal.text));
        int d = PlayerService.duration();
        bar.setMax(Math.max(1, d));
        bar.setProgress(PlayerService.position());
    }
}
