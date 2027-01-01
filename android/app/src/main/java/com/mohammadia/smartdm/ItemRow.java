package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

/** তালিকার একটা সারি */
public class ItemRow {
    final Activity a;
    final long id;
    final LinearLayout view;
    final ThumbView thumb;
    final TextView name, info;
    final Views.Mini bar;
    final FrameLayout action;
    final ImageView actionIcon;
    int lastIconType = -1;
    private int lastLook = -1;
    private boolean zipShown;
    private int lastPick = -1;
    /** ডাউনলোড ট্যাবের সারি হলে: একসাথে বাছার অবস্থা এখান থেকে */
    TabDownloads tab;

    public ItemRow(Activity a, Item it) { this(a, it, null); }

    ItemRow(Activity a, Item it, TabDownloads tab) {
        this.tab = tab;
        this.a = a;
        this.id = it.id;
        view = Ui.row(a);
        view.setBackground(Ui.round(Pal.card, 20, Pal.stroke, 1));
        view.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(8), Ui.dp(12));
        Ui.press(view, 16);
        thumb = new ThumbView(a, 84, 62);
        view.addView(thumb);
        LinearLayout mid = Ui.col(a);
        name = Ui.text(a, it.name.isEmpty() ? it.url : it.name, 14.5f, Pal.text, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info = Ui.one(a, "", 12.5f, Pal.sub, false);
        bar = new Views.Mini(a);
        mid.addView(name);
        mid.addView(info, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 6));
        mid.addView(bar, Ui.lp(Ui.MATCH, Ui.dp(5)));
        view.addView(mid, Ui.margins(Ui.lpw(1), 12, 0, 6, 0));
        action = new FrameLayout(a);
        actionIcon = new ImageView(a);
        action.addView(actionIcon, new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
        action.setBackground(Ui.round(Pal.card2, 20));
        Ui.press(action, 20);
        view.addView(action, Ui.lp(Ui.dp(40), Ui.dp(40)));
        action.setOnClickListener(v -> onAction());
        view.setOnClickListener(v -> {
            if (tab != null && tab.selecting) tab.toggle(id);
            else a.startActivity(new Intent(a, DetailActivity.class).putExtra("id", id));
        });
        view.setOnLongClickListener(v -> { if (tab != null && tab.selecting) tab.toggle(id); else menu(v); return true; });
        update(it);
    }

    void onAction() {
        Item it = Hub.get(id);
        if (it == null) return;
        if (tab != null && tab.selecting) { tab.toggle(id); return; }
        if (it.status == Item.DONE) { if (!PlayerActivity.play(a, it)) open(a, it); }
        else if (it.isActive() || it.status == Item.QUEUED) Hub.pause(id);
        else Hub.resume(id);
    }

    static void open(Activity a, Item it) {
        if (Vault.has(it)) { Ui.toast(a, T.s("vault_only_inside")); return; }   // গোপন ফাইল বাইরের অ্যাপে যায় না
        try {
            Intent i = Store.openIntent(it);
            if (i != null) a.startActivity(i);
        } catch (Exception e) { Ui.toast(a, T.s("cant_open")); }
    }

    static void share(Activity a, Item it) {
        if (Vault.has(it)) { Ui.toast(a, T.s("vault_only_inside")); return; }
        try {
            Intent i = Store.shareIntent(it);
            if (i != null) a.startActivity(i);
        } catch (Exception e) { Ui.toast(a, T.s("cant_open")); }
    }

    void menu(View anchor) {
        Item it = Hub.get(id);
        if (it == null) return;
        PopupMenu pm = new PopupMenu(a, anchor);
        if (tab != null) pm.getMenu().add(0, 10, 0, T.s("sel_start"));
        if (Rename.can(it)) pm.getMenu().add(0, 11, 0, T.s("rn_menu"));
        if (ZipOpen.isZip(it)) pm.getMenu().add(0, 12, 0, T.s("zip_menu"));
        if (it.status == Item.DONE && PlayerActivity.playable(it)) pm.getMenu().add(0, 6, 0, T.s("play"));
        boolean inVault = Vault.has(it);
        if (it.status == Item.DONE && !inVault) pm.getMenu().add(0, 1, 0, PlayerActivity.playable(it) ? T.s("open_other") : T.s("open_file"));
        if (it.status == Item.DONE && !inVault && Store.shareIntent(it) != null) pm.getMenu().add(0, 9, 0, T.s("x_share"));
        if (it.status == Item.DONE) pm.getMenu().add(0, 8, 0, T.s(inVault ? "vault_out" : "vault_in"));
        boolean hasUrl = it.url != null && !it.url.isEmpty();   // তালিকায় ফেরানো পুরনো ফাইলের লিংক জানা নেই
        if (hasUrl && !PcLink.addr().isEmpty()) pm.getMenu().add(0, 7, 0, T.s("pc_send"));
        if (hasUrl) pm.getMenu().add(0, 2, 0, T.s("copy_link"));
        if (hasUrl) pm.getMenu().add(0, 3, 0, T.s("restart"));
        pm.getMenu().add(0, 4, 0, T.s("remove_list"));
        if (it.status == Item.DONE) pm.getMenu().add(0, 5, 0, T.s("delete_file"));
        pm.setOnMenuItemClickListener(m -> {
            switch (m.getItemId()) {
                case 1: open(a, it); break;
                case 9: share(a, it); break;
                case 2: copy(a, it.url); break;
                case 3: Hub.restart(id); break;
                case 4: Hub.remove(id, false); break;
                case 5: Hub.remove(id, true); break;
                case 6: PlayerActivity.play(a, it); break;
                case 10: if (tab != null) tab.startSelect(id); break;
                case 11: Rename.ask(a, it, () -> { if (tab != null) tab.rebuild(); }); break;
                case 12: ZipOpen.start(a, it); break;
                case 7: PcLink.sendAsync(a, it.url, it.name, it.kind == Item.KIND_VIDEO); break;
                case 8: { Runnable r = () -> { if (a instanceof MainActivity && ((MainActivity) a).tDl != null) ((MainActivity) a).tDl.rebuild(); };
                    if (Vault.has(it)) Vault.moveOut(a, it, r); else Vault.moveIn(a, it, r); break; }
            }
            return true;
        });
        pm.show();
    }

    static void copy(Context c, String s) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("link", s));
        Prefs.lastClip(s);
        Ui.toast(c, T.s("copied"));
    }

    public static String statusLine(Item it) {
        switch (it.status) {
            case Item.DONE: return T.s("x_done") + " • " + Fmt.size(it.total);
            case Item.ERROR: return T.s("st_error") + ": " + (it.error == null ? "" : it.error);
            case Item.PAUSED: return (it.total > 0 ? Fmt.pct0(it.frac()) + " • " + Fmt.size(it.done) + " / " + Fmt.size(it.total) : Fmt.size(it.done)) + " • " + T.s("st_paused");
            case Item.QUEUED:
                if (it.waitReason != null) return (it.total > 0 ? Fmt.pct0(it.frac()) + " • " : "") + it.waitReason;   // নেট নেই, ডেটা সীমা, রাতের সময়…
                return T.s("st_queued") + (it.total > 0 ? " • " + Fmt.size(it.total) : "");
            case Item.CONNECTING: return it.stateText == null || it.stateText.isEmpty() ? T.s("st_connecting") : it.stateText;
            case Item.SAVING: return T.s("st_saving");
            default:
                String s = T.s("x_running") + " • " + (it.total > 0 ? Fmt.pct0(it.frac()) + " • " : Fmt.size(it.done) + " • ");
                s += Fmt.speed(it.speed);
                if (it.eta() >= 0) s += " • " + Fmt.time(it.eta()) + " " + T.s("left");
                return s;
        }
    }

    public void update(Item it) {
        String title = it.name.isEmpty() ? it.url : it.name;
        if (!name.getText().toString().equals(title)) name.setText(title);
        thumb.bind(it);
        // যেটা এখন নামছে তার সারি আলাদা রঙে, যাতে এক নজরে ধরা যায়
        int look = it.isActive() ? 1 : 0;
        if (look != lastLook) {
            lastLook = look;
            view.setBackground(look == 1 ? Ui.round(Pal.tint(Pal.accent, 0x1F), 20, Pal.tint(Pal.accent, 0x99), 1.4f) : Ui.round(Pal.card, 20, Pal.stroke, 1));
            Ui.press(view, 20);
        }
        String zip = it.status == Item.DONE ? ZipOpen.line(it.id) : "";
        info.setText(zip.isEmpty() ? statusLine(it) : statusLine(it) + " • " + zip);
        // প্রতি আধ সেকেন্ডে নতুন করে না বসিয়ে শুধু বদলালে (নাহলে পর্দা বারবার নতুন করে সাজে)
        if (zip.isEmpty() == zipShown) {
            zipShown = !zip.isEmpty();
            info.setSingleLine(!zipShown);
            info.setMaxLines(zipShown ? 3 : 1);
        }
        info.setTextColor(it.status == Item.ERROR ? Pal.red : it.status == Item.DONE ? Pal.green : it.isActive() ? Pal.accent : Pal.sub);
        bar.setVisibility(it.status == Item.DONE ? View.GONE : View.VISIBLE);
        bar.set(it.frac(), it.status == Item.PAUSED ? Pal.amber : it.status == Item.ERROR ? Pal.red : 0);
        int type = it.status == Item.DONE ? Icon.OPEN : (it.isActive() || it.status == Item.QUEUED) ? Icon.PAUSE : Icon.PLAY;
        if (tab != null && tab.selecting) {
            boolean on = tab.picked.contains(id);
            if (lastPick == (on ? 1 : 0)) return;
            lastPick = on ? 1 : 0;
            actionIcon.setImageDrawable(on ? new Icon(Icon.CHECK, Pal.onAccent) : null);
            action.setBackground(on ? Ui.round(Pal.accent, 20) : Ui.round(Pal.card2, 20, Pal.stroke, 2));
            action.setContentDescription(T.s("sel_start"));
            lastIconType = -1;
            return;
        }
        if (type != lastIconType) {
            action.setBackground(Ui.round(Pal.card2, 20));
            Ui.press(action, 20);
            lastIconType = type;
            actionIcon.setImageDrawable(new Icon(type, type == Icon.PLAY ? Pal.accent : Pal.text));
        }
    }
}
