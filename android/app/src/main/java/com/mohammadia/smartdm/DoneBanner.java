package com.mohammadia.smartdm;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashSet;

/** অ্যাপ খোলা থাকতে কোনো ডাউনলোড শেষ হলে নিচে ছবি-নামসহ ব্যানার (পিসির "ডাউনলোড শেষ" জানালার মতো) */
final class DoneBanner {
    final Activity a;
    final LinearLayout view;
    private final ThumbView thumb;
    private final TextView name;
    private final HashSet<Long> pending = new HashSet<>();
    private long showing, hideAt;

    DoneBanner(Activity a) {
        this.a = a;
        view = Ui.col(a);
        view.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(4));
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.round(Pal.dark ? 0xFF10261F : 0xFFE8F8EE, 20, Pal.tint(Pal.green, 0x99), 1.2f));
        r.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        thumb = new ThumbView(a, 58, 44);
        r.addView(thumb);
        LinearLayout c = Ui.col(a);
        c.addView(Ui.one(a, T.s("x_done"), 13, Pal.green, true));
        name = Ui.one(a, "", 13.5f, Pal.text, false);
        c.addView(name);
        r.addView(c, Ui.margins(Ui.lpw(1), 10, 0, 6, 0));
        TextView open = Ui.chip(a, T.s("x_open"), true, v -> {
            Item it = Hub.get(showing);
            if (it != null && !PlayerActivity.play(a, it)) ItemRow.open(a, it);
            hide();
        });
        r.addView(open);
        r.addView(Ui.iconBtn(a, Icon.CLOSE, Pal.muted, 36, v -> hide()));
        r.setOnClickListener(v -> {
            a.startActivity(new android.content.Intent(a, DetailActivity.class).putExtra("id", showing));
            hide();
        });
        view.addView(r);
        view.setVisibility(View.GONE);
    }

    void detach() { if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view); }

    private void hide() { view.setVisibility(View.GONE); hideAt = 0; }

    void refresh() {
        for (Item it : Hub.snapshot()) {
            if (it.status != Item.DONE) pending.add(it.id);
            else if (pending.remove(it.id)) {
                showing = it.id;
                hideAt = System.currentTimeMillis() + 12_000;
                name.setText(it.name);
                view.setVisibility(View.VISIBLE);
            }
        }
        if (view.getVisibility() != View.VISIBLE) return;
        Item it = Hub.get(showing);
        if (it == null || System.currentTimeMillis() > hideAt) hide();
        else thumb.bind(it);
    }
}
