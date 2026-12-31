package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** ডাউনলোড ট্যাব: সব ডাউনলোডের তালিকা */
public class TabDownloads {
    final Activity a;
    final ScrollView view;
    final LinearLayout list, clipCard, empty;
    final TextView counts, clipUrl;
    final LinearLayout hero, over, days, tiles;
    final TextView heroState, heroName, heroPct, heroSpeed, monthBig;
    final Views.Mini heroBar;
    final Glass.Bars bars;
    final Glass.Round playAll;
    final TextView[] tileCount = new TextView[3];
    private long heroId = -1, lastStats;
    private boolean anyRunning, anyWaiting;
    final LinkedHashMap<Long, ItemRow> rows = new LinkedHashMap<>();
    static final int QUEUE = 1;
    int filter;   // 0 সব, 1 কিউ (চলছে, অপেক্ষায়, থেমে), 2 সম্পন্ন
    final LinearLayout queueCard, parRow;   // শুধু "কিউ"-তে: সব চালু, সব থামান, একসাথে কয়টা
    final TextView emptyTitle, emptyHint;
    final TextView[] chips = new TextView[3];
    final ListFilter types;   // ফাইলের ধরন আর নাম দিয়ে খোঁজা (ListFilter.java)
    String clipLink;
    View restoreBtn;
    final LinearLayout notifCard;
    private String shownShape = "";
    // একসাথে বাছা
    boolean selecting;
    final java.util.HashSet<Long> picked = new java.util.HashSet<>();
    final LinearLayout toolRow, selRow;
    final TextView sortChip, clearChip, selCount;

    public TabDownloads(Activity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        LinearLayout root = Ui.col(a);
        root.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(24));
        view.addView(root);

        // মাথা
        LinearLayout head = Ui.row(a);
        head.addView(Ui.one(a, "SmartDM", 28, Pal.text, true), Ui.lpw(1));
        FrameLayout add = new FrameLayout(a);
        ImageView plus = new ImageView(a);
        plus.setImageDrawable(new Icon(Icon.PLUS, Pal.text));
        add.addView(plus, new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
        add.setBackground(Ui.round(Pal.card2, 24, Pal.stroke, 1));
        Ui.press(add, 24);
        add.setContentDescription(T.s("add"));
        add.setOnClickListener(v -> a.startActivity(new Intent(a, AddActivity.class)));
        head.addView(add, Ui.lp(Ui.dp(48), Ui.dp(48)));
        root.addView(head, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 16));

        // কপি করা লিংক
        clipCard = Ui.card(a);
        clipCard.setBackground(Ui.round(Pal.tint(Pal.accent, 0x1F), 24, Pal.tint(Pal.accent, 0x66), 1));
        LinearLayout cr = Ui.row(a);
        cr.addView(Ui.icon(a, Icon.LINK, Pal.accent, 20));
        cr.addView(Ui.one(a, T.s("clip_found"), 14, Pal.text, true), Ui.margins(Ui.lpw(1), 8, 0, 0, 0));
        clipCard.addView(cr);
        clipUrl = Ui.one(a, "", 12.5f, Pal.sub, false);
        clipCard.addView(clipUrl, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 10));
        LinearLayout cb = Ui.row(a);
        cb.addView(Ui.button(a, Icon.DOWNLOAD, T.s("download"), 0, v -> {
            if (clipLink != null) a.startActivity(new Intent(a, AddActivity.class).putExtra("url", clipLink));
            Prefs.lastClip(clipLink);
            clipCard.setVisibility(View.GONE);
        }), Ui.lpw(1));
        cb.addView(Ui.button(a, 0, T.s("no_thanks"), 2, v -> {
            Prefs.lastClip(clipLink);
            clipCard.setVisibility(View.GONE);
        }), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        clipCard.addView(cb);
        clipCard.setVisibility(View.GONE);
        root.addView(clipCard, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        // নোটিফিকেশন বন্ধ থাকলে জানানো
        notifCard = Ui.card(a);
        notifCard.addView(Ui.text(a, T.s("x_notif_off"), 13, Pal.amber, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        notifCard.addView(Ui.button(a, 0, T.s("x_notif_on"), 2, v -> openNotifSettings()), Ui.lp(Ui.MATCH, Ui.WRAP));
        notifCard.setVisibility(View.GONE);
        root.addView(notifCard, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        // এখন যা চলছে
        hero = Ui.card(a);
        hero.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(16));
        heroState = Ui.one(a, "", 12.5f, Pal.sub, false);
        heroName = Ui.one(a, "", 17, Pal.text, true);
        heroBar = new Views.Mini(a);
        LinearLayout hr = Ui.row(a);
        hr.setGravity(Gravity.BOTTOM);
        heroPct = Ui.one(a, "", 30, Pal.text, true);
        heroSpeed = Ui.one(a, "", 14, Pal.sub, false);
        hr.addView(heroPct, Ui.lpw(1));
        hr.addView(heroSpeed, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 0, 6));
        counts = Ui.one(a, "", 12.5f, Pal.sub, false);
        hero.addView(heroState);
        hero.addView(heroName, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 12));
        hero.addView(heroBar, Ui.lp(Ui.MATCH, Ui.dp(8)));
        hero.addView(hr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 2));
        hero.addView(counts);
        Ui.press(hero, 24);
        hero.setOnClickListener(v -> { if (heroId >= 0) a.startActivity(new Intent(a, DetailActivity.class).putExtra("id", heroId)); });
        root.addView(hero, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));

        over = Ui.col(a);
        LinearLayout acts = Ui.row(a);
        acts.setGravity(Gravity.TOP);
        playAll = new Glass.Round(a, Icon.PAUSE, T.s("pause"), 56, v -> {
            if (anyRunning) Hub.pauseAll(); else if (anyWaiting) Hub.resumeAll(); else a.startActivity(new Intent(a, AddActivity.class));
        });
        acts.addView(playAll.view, Ui.lpw(1));
        acts.addView(new Glass.Round(a, Icon.SHARE, T.s("sh_send"), 56, v -> { if (a instanceof MainActivity) ((MainActivity) a).select(5); }).view, Ui.lpw(1));
        acts.addView(new Glass.Round(a, Icon.GEAR, T.s("tab_settings"), 56, v -> { if (a instanceof MainActivity) ((MainActivity) a).select(3); }).view, Ui.lpw(1));
        over.addView(acts, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 20));
        over.addView(Ui.one(a, T.s("gl_month"), 12.5f, Pal.sub, false));
        monthBig = Ui.one(a, "0 B", 36, Pal.text, true);
        over.addView(monthBig);
        days = Ui.col(a);
        bars = new Glass.Bars(a);
        days.addView(bars, Ui.margins(Ui.lp(Ui.MATCH, Ui.dp(48)), 0, 8, 0, 4));
        days.addView(Ui.one(a, T.s("gl_days"), 11.5f, Pal.muted, false));
        over.addView(days);
        tiles = Ui.row(a);
        int[] ti = {Icon.VIDEO, Icon.MUSIC, Icon.DOWNLOAD};
        int[] tc = {0xFFFF7A59, 0xFF8B6CF6, 0xFF10A871};
        for (int i = 0; i < 3; i++) {
            final int kind = i + 1;   // ListFilter: ভিডিও, গান, অ্যাপ
            LinearLayout t = Ui.col(a);
            t.setBackground(Ui.round(Pal.card, 20, Pal.stroke, 1));
            t.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(8), Ui.dp(10));
            FrameLayout dot = new FrameLayout(a);
            dot.setBackground(Ui.round(tc[i], 10));
            ImageView iv = new ImageView(a);
            iv.setImageDrawable(new Icon(ti[i], 0xFFFFFFFF));
            dot.addView(iv, new FrameLayout.LayoutParams(Ui.dp(17), Ui.dp(17), Gravity.CENTER));
            t.addView(dot, Ui.lp(Ui.dp(30), Ui.dp(30)));
            t.addView(Ui.one(a, T.s(ListFilter.KEYS[kind]), 13.5f, Pal.text, true), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 8, 0, 0));
            tileCount[i] = Ui.one(a, "", 11.5f, Pal.sub, false);
            t.addView(tileCount[i]);
            Ui.press(t, 20);
            t.setOnClickListener(v -> pickType(kind));
            tiles.addView(t, Ui.margins(Ui.lpw(1), 0, 0, i < 2 ? 8 : 0, 0));
        }
        over.addView(tiles, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        root.addView(over, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 16));

        // সব / কিউ / সম্পন্ন
        LinearLayout fr = Ui.row(a);
        String[] fl = {T.s("f_all"), T.s("tab_queue"), T.s("f_done")};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            chips[i] = Ui.chip(a, fl[i], i == filter, v -> setFilter(k));
            chips[i].setGravity(Gravity.CENTER);
            fr.addView(chips[i], Ui.margins(Ui.lpw(1), 0, 0, i < 2 ? 8 : 0, 0));
        }
        root.addView(fr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        queueCard = Ui.card(a);
        LinearLayout btns = Ui.row(a);
        btns.addView(Ui.button(a, Icon.PLAY, T.s("start_all"), 0, v -> Hub.resumeAll()), Ui.lpw(1));
        btns.addView(Ui.button(a, Icon.PAUSE, T.s("pause_all"), 2, v -> Hub.pauseAll()), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        queueCard.addView(btns);
        queueCard.addView(Ui.one(a, T.s("parallel"), 14.5f, Pal.text, true), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));
        queueCard.addView(Ui.text(a, T.s("parallel_hint"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 10));
        parRow = Ui.row(a);
        queueCard.addView(parRow);
        queueCard.setVisibility(filter == QUEUE ? View.VISIBLE : View.GONE);
        root.addView(queueCard, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));
        drawPar();


        types = new ListFilter(a, this::rebuild);
        root.addView(types.view, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));

        // সাজানো, সম্পন্ন পরিষ্কার, একসাথে বাছা
        toolRow = Ui.row(a);
        sortChip = Ui.chip(a, "", false, this::sortMenu);
        clearChip = Ui.chip(a, T.s("clear_done"), false, v -> clearDone());
        toolRow.addView(Ui.chip(a, T.s("sel_start"), false, v -> startSelect(-1)), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        toolRow.addView(sortChip, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        toolRow.addView(clearChip);
        android.widget.HorizontalScrollView th = new android.widget.HorizontalScrollView(a);
        th.setHorizontalScrollBarEnabled(false);
        th.addView(toolRow);
        root.addView(th, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        selRow = Ui.row(a);
        selCount = Ui.one(a, "", 14, Pal.text, true);
        selRow.addView(selCount, Ui.lpw(1));
        selRow.addView(Ui.chip(a, T.s("sel_all"), false, v -> pickAll()), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        selRow.addView(Ui.chip(a, T.s("sel_remove"), false, v -> removePicked()), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        selRow.addView(Ui.chip(a, T.s("cancel"), false, v -> stopSelect()));
        selRow.setVisibility(View.GONE);
        root.addView(selRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));

        list = Ui.col(a);
        root.addView(list);

        empty = Ui.col(a);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(Ui.dp(20), Ui.dp(36), Ui.dp(20), Ui.dp(20));
        empty.addView(Ui.icon(a, Icon.DOWNLOAD, Pal.muted, 46));
        TextView e1 = emptyTitle = Ui.text(a, T.s("empty_title"), 16, Pal.text, true);
        e1.setGravity(Gravity.CENTER);
        empty.addView(e1, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 12, 0, 6));
        TextView e2 = emptyHint = Ui.text(a, T.s("empty_hint"), 13.5f, Pal.sub, false);
        e2.setGravity(Gravity.CENTER);
        empty.addView(e2);
        // অ্যাপ আবার বসালে তালিকা খালি হয়, ফাইল ফোনেই থাকে: সেগুলো ফেরানোর বোতাম (Restore.java)
        restoreBtn = Ui.button(a, Icon.FOLDER, T.s("rs_btn"), 2, v -> Restore.ask(a));
        empty.addView(restoreBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 18, 0, 0));
        root.addView(empty);
    }

    void setFilter(int k) {
        filter = k;
        queueCard.setVisibility(k == QUEUE ? View.VISIBLE : View.GONE);
        restyleChips();
        rebuild();
    }

    void drawPar() {
        parRow.removeAllViews();
        for (int i = 1; i <= 5; i++) {
            final int k = i;
            parRow.addView(Ui.chip(a, String.valueOf(i), Prefs.parallel() == i, v -> { Prefs.parallel(k); drawPar(); Hub.kick(); }),
                    Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
    }

    private void pickType(int kind) { types.pick(kind); }

    void restyleChips() {
        String[] fl = {T.s("f_all"), T.s("tab_queue"), T.s("f_done")};
        for (int i = 0; i < 3; i++) {
            boolean on = i == filter;
            chips[i].setText(fl[i]);
            chips[i].setTextColor(on ? Pal.onAccent : Pal.text);
            chips[i].setBackground(on ? Ui.round(Pal.accent, 20) : Ui.round(Pal.card2, 20, Pal.stroke, 1));
            Ui.press(chips[i], 20);
        }
    }

    List<Item> visible() {
        ArrayList<Item> out = new ArrayList<>();
        for (Item it : Hub.snapshot()) {
            if (filter == 1 && it.status == Item.DONE) continue;
            if (filter == 2 && it.status != Item.DONE) continue;
            if (!types.match(it)) continue;
            out.add(it);
        }
        // কিউতে আগে যোগ হওয়াটা আগে নামে, তাই সেটা ওপরে
        if (filter == QUEUE && PrefsX.sort().equals("date-desc")) java.util.Collections.reverse(out);
        // আগে যা নামছে, তারপর অপেক্ষার, তারপর শেষ হওয়া (নতুন শেষ হওয়াটা ওপরে)
        java.util.Collections.sort(out, (x, y) -> {
            int g = group(x) - group(y);
            if (g != 0) return g;
            String key = PrefsX.sort();
            if (key.equals("date-desc")) return group(x) == 2 ? Long.compare(y.finished, x.finished) : 0;
            return ListSort.compare(key, x.name.isEmpty() ? x.url : x.name, x.total, group(x) == 2 ? x.finished : x.created,
                    y.name.isEmpty() ? y.url : y.name, y.total, group(y) == 2 ? y.finished : y.created);
        });
        return out;
    }

    static int group(Item it) { return it.isActive() ? 0 : it.status == Item.DONE ? 2 : 1; }

    static String shape(List<Item> l) {
        StringBuilder b = new StringBuilder();
        for (Item it : l) b.append(it.id).append(':').append(group(it)).append(',');
        return b.toString();
    }

    void openNotifSettings() {
        Intent i = android.os.Build.VERSION.SDK_INT >= 26
                ? new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName())
                : new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + a.getPackageName()));
        try { a.startActivity(i); } catch (Exception ignored) { }
    }

    void rebuild() {
        list.removeAllViews();
        rows.clear();
        List<Item> vis = visible();
        shownShape = shape(vis);
        // পর্দায় নেই এমন কিছু বাছা থাকে না, যাতে না-দেখা ফাইল মুছে না যায়
        java.util.HashSet<Long> here = new java.util.HashSet<>();
        for (Item it : vis) here.add(it.id);
        picked.retainAll(here);
        toolbar(vis);
        int[] n = new int[3];
        for (Item it : vis) n[group(it)]++;
        int last = -1;
        for (Item it : vis) {
            int g = group(it);
            if (g != last) {
                last = g;
                String head = T.f(g == 0 ? "x_sec_active" : g == 1 ? "x_sec_wait" : "x_sec_done", n[g]);
                list.addView(Ui.one(a, head, 13, g == 0 ? Pal.accent : g == 2 ? Pal.green : Pal.sub, true), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 2, 0, 8));
            }
            ItemRow r = new ItemRow(a, it, this);
            rows.put(it.id, r);
            list.addView(r.view, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 10));
        }
        empty.setVisibility(rows.isEmpty() && types.idle() ? View.VISIBLE : View.GONE);
        emptyTitle.setText(T.s(filter == QUEUE ? "queue_empty" : "empty_title"));
        emptyHint.setVisibility(filter == QUEUE ? View.GONE : View.VISIBLE);
        if (restoreBtn != null) restoreBtn.setVisibility(filter != QUEUE && Restore.noneDone() ? View.VISIBLE : View.GONE);
        types.noMatch(rows.isEmpty() && !types.idle());
        lastStats = 0;
        overview();
    }

    // ---------------- একসাথে বাছা, সাজানো ----------------
    void toolbar(List<Item> vis) {
        sortChip.setText(T.f("sort_by", T.s("sort_" + PrefsX.sort())));
        boolean anyDone = false;
        for (Item it : vis) if (it.status == Item.DONE && !Vault.has(it)) anyDone = true;
        clearChip.setVisibility(anyDone ? View.VISIBLE : View.GONE);
        ((View) toolRow.getParent()).setVisibility(!selecting && !vis.isEmpty() ? View.VISIBLE : View.GONE);
        selRow.setVisibility(selecting ? View.VISIBLE : View.GONE);
        selCount.setText(T.f("sel_count", picked.size()));
    }

    void startSelect(long id) {
        selecting = true;
        picked.clear();
        if (id >= 0) picked.add(id);
        rebuild();
    }

    void stopSelect() {
        selecting = false;
        picked.clear();
        rebuild();
    }

    void toggle(long id) {
        if (!picked.remove(id)) picked.add(id);
        selCount.setText(T.f("sel_count", picked.size()));
        ItemRow r = rows.get(id);
        Item it = Hub.get(id);
        if (r != null && it != null) r.update(it);
    }

    void pickAll() {
        picked.addAll(rows.keySet());
        rebuild();
    }

    void sortMenu(View anchor) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(a, anchor);
        for (int i = 0; i < ListSort.KEYS.length; i++) pm.getMenu().add(0, i, i, T.s("sort_" + ListSort.KEYS[i]));
        pm.setOnMenuItemClickListener(m -> { PrefsX.sort(ListSort.KEYS[m.getItemId()]); rebuild(); return true; });
        pm.show();
    }

    void removePicked() {
        if (picked.isEmpty()) return;
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>(picked);
        new android.app.AlertDialog.Builder(a)
                .setTitle(T.f("sel_q", ids.size()))
                .setMessage(T.s("sel_q_hint"))
                .setPositiveButton(T.s("sel_list_only"), (d, w) -> removeMany(ids, false))
                .setNegativeButton(T.s("sel_with_files"), (d, w) -> removeMany(ids, true))
                .setNeutralButton(T.s("cancel"), null)
                .show();
    }

    void clearDone() {
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
        for (Item it : visible()) if (it.status == Item.DONE && !Vault.has(it)) ids.add(it.id);
        if (ids.isEmpty()) return;
        new android.app.AlertDialog.Builder(a)
                .setMessage(T.f("clear_q", ids.size()))
                .setPositiveButton(T.s("ok"), (d, w) -> removeMany(ids, false))
                .setNegativeButton(T.s("cancel"), null)
                .show();
    }

    void removeMany(List<Long> ids, boolean files) {
        // আগে যেগুলো চলছে না, যাতে মাঝে অপেক্ষার কোনোটা চালু না হয়ে যায়
        for (int pass = 0; pass < 2; pass++) for (long id : ids) {
            Item it = Hub.get(id);
            if (it == null || it.isActive() != (pass == 1)) continue;
            if (!files && Vault.has(it)) continue;   // গোপন ফাইল তালিকা থেকে সরালে আর পাওয়া যেত না
            Hub.remove(id, files);
        }
        stopSelect();
    }

    public void showClip(String link) {
        clipLink = link;
        if (link == null) { clipCard.setVisibility(View.GONE); return; }
        clipUrl.setText(link);
        clipCard.setVisibility(View.VISIBLE);
    }

    public void refresh() {
        List<Item> vis = visible();
        if (!shape(vis).equals(shownShape)) rebuild();
        else for (Item it : vis) { ItemRow r = rows.get(it.id); if (r != null) r.update(it); }
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            android.app.NotificationManager nm = a.getSystemService(android.app.NotificationManager.class);
            notifCard.setVisibility(nm.areNotificationsEnabled() ? View.GONE : View.VISIBLE);
        }

        overview();
    }

    /** ওপরের বড় কার্ড আর মাসের হিসাব: সবই তালিকার আসল তথ্য থেকে */
    private void overview() {
        boolean idle = !selecting && types.idle();
        hero.setVisibility(selecting ? View.GONE : View.VISIBLE);
        over.setVisibility(idle && filter == 0 ? View.VISIBLE : View.GONE);

        List<Item> all = Hub.snapshot();
        int act = 0, wait = 0, done = 0;
        boolean running = false, waiting = false;
        Item top = null;
        for (Item it : all) {
            if (it.isWaiting()) waiting = true;
            if (it.isActive() || it.status == Item.QUEUED) running = true;
            if (it.isActive()) { act++; if (top == null && !Vault.has(it)) top = it; }
            else if (it.status == Item.DONE) done++; else wait++;
        }
        anyRunning = running;
        anyWaiting = waiting;
        String[] p = Fmt.speedParts(Hub.totalSpeed);
        heroId = top == null ? -1 : top.id;
        heroBar.setVisibility(top == null ? View.GONE : View.VISIBLE);
        // কিছু না নামলে কার্ডে শুধু সেই কথা আর মোট হিসাব, ফাঁকা "0 B/s" নয়
        heroState.setVisibility(top == null ? View.GONE : View.VISIBLE);
        ((View) heroPct.getParent()).setVisibility(top == null ? View.GONE : View.VISIBLE);
        heroState.setText(T.s("x_running"));
        heroName.setText(top == null ? T.s("gl_idle") : top.name.isEmpty() ? top.url : top.name);
        if (top != null) {
            heroBar.set(top.frac(), 0);
            heroPct.setText(top.total > 0 ? Fmt.pct0(top.frac()) : Fmt.size(top.done));
        }
        heroSpeed.setText(p[0] + " " + p[1]);
        counts.setText(T.f("counts", act, wait, done) + "  •  " + Usage.shortLine());
        playAll.set(running ? Icon.PAUSE : waiting ? Icon.PLAY : Icon.PLUS, T.s(running ? "pause" : waiting ? "resume" : "add"));

        long now = System.currentTimeMillis();
        if (now - lastStats < 2000) return;
        lastStats = now;
        Usage.load();
        monthBig.setText(Fmt.size(Usage.monMobile + Usage.monWifi));
        float[] d = new float[10];
        int[] n = new int[3];
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0); c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        long midnight = c.getTimeInMillis();
        boolean any = false;
        for (Item it : all) {
            if (it.status != Item.DONE || Vault.has(it)) continue;
            int t = ListFilter.typeOf(it);
            if (t >= 1 && t <= 3) n[t - 1]++;
            long ago = it.finished >= midnight ? 0 : (midnight - it.finished) / 86_400_000L + 1;
            if (ago < d.length && it.total > 0) { d[d.length - 1 - (int) ago] += it.total; any = true; }
        }
        days.setVisibility(any ? View.VISIBLE : View.GONE);
        bars.set(d);
        tiles.setVisibility(n[0] + n[1] + n[2] > 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 3; i++) tileCount[i].setText(T.f("gl_files", n[i]));
    }
}
