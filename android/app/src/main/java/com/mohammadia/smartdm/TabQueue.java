package com.mohammadia.smartdm;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** কিউ ট্যাব: যেগুলো চলছে, অপেক্ষায় বা থেমে আছে */
public class TabQueue {
    final Activity a;
    final ScrollView view;
    final LinearLayout list, empty;
    final TextView summary;
    final LinkedHashMap<Long, ItemRow> rows = new LinkedHashMap<>();
    final LinearLayout parRow;

    public TabQueue(Activity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        LinearLayout root = Ui.col(a);
        root.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(24));
        view.addView(root);
        root.addView(Ui.one(a, T.s("tab_queue"), 22, Pal.text, true));
        summary = Ui.one(a, "", 13, Pal.sub, false);
        root.addView(summary, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 14));

        LinearLayout btns = Ui.row(a);
        btns.addView(Ui.button(a, Icon.PLAY, T.s("start_all"), 0, v -> Hub.resumeAll()), Ui.lpw(1));
        btns.addView(Ui.button(a, Icon.PAUSE, T.s("pause_all"), 2, v -> Hub.pauseAll()), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        root.addView(btns, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));

        LinearLayout pc = Ui.card(a);
        pc.addView(Ui.one(a, T.s("parallel"), 14.5f, Pal.text, true));
        pc.addView(Ui.text(a, T.s("parallel_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 10));
        parRow = Ui.row(a);
        pc.addView(parRow);
        root.addView(pc, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 14));
        drawPar();

        list = Ui.col(a);
        root.addView(list);
        empty = Ui.col(a);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(0, Ui.dp(30), 0, 0);
        empty.addView(Ui.icon(a, Icon.QUEUE, Pal.muted, 42));
        TextView e = Ui.text(a, T.s("queue_empty"), 14.5f, Pal.sub, false);
        e.setGravity(Gravity.CENTER);
        empty.addView(e, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 10, 0, 0));
        root.addView(empty);
    }

    void drawPar() {
        parRow.removeAllViews();
        for (int i = 1; i <= 5; i++) {
            final int k = i;
            parRow.addView(Ui.chip(a, String.valueOf(i), Prefs.parallel() == i, v -> { Prefs.parallel(k); drawPar(); Hub.kick(); }),
                    Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
    }

    List<Item> visible() {
        ArrayList<Item> act = new ArrayList<>(), wait = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (it.isActive()) act.add(it); else if (it.status != Item.DONE) wait.add(0, it);
        }
        act.addAll(wait);
        return act;
    }

    public void refresh() {
        List<Item> vis = visible();
        boolean same = vis.size() == rows.size();
        if (same) {
            int i = 0;
            Long[] keys = rows.keySet().toArray(new Long[0]);
            for (Item it : vis) { if (keys[i++] != it.id) { same = false; break; } }
        }
        if (!same) {
            list.removeAllViews();
            rows.clear();
            for (Item it : vis) {
                ItemRow r = new ItemRow(a, it);
                rows.put(it.id, r);
                list.addView(r.view, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
            }
        } else for (Item it : vis) { ItemRow r = rows.get(it.id); if (r != null) r.update(it); }
        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        summary.setText(T.f("queue_summary", Hub.countActive(), Hub.countQueued()));
    }
}
