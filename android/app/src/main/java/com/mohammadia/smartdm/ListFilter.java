package com.mohammadia.smartdm;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** ডাউনলোড তালিকায় ফাইলের ধরন (ভিডিও, গান, অ্যাপ, ডকুমেন্ট, ছবি) আর নাম দিয়ে খোঁজা */
final class ListFilter {
    static final String[] KEYS = {"ty_all", "ty_video", "ty_music", "ty_apk", "ty_doc", "ty_image", "ty_other", "ty_vault"};
    static final int VAULT = 7;   // তালাবদ্ধ গোপন ফোল্ডার (Vault.java)
    static final String VIDEO = " mp4 mkv webm avi mov flv 3gp m4v ts wmv ", MUSIC = " mp3 m4a aac wav flac ogg opus amr wma ",
            APK = " apk xapk apks ", DOC = " pdf doc docx xls xlsx ppt pptx txt epub csv ", IMAGE = " jpg jpeg png gif webp bmp heic ";

    final LinearLayout view;
    final TextView[] chips = new TextView[KEYS.length];
    final EditText search;
    final TextView none;
    final Activity a;
    final Runnable changed;
    int type = PrefsX.typeFilter() == VAULT ? 0 : PrefsX.typeFilter();   // গোপন ফোল্ডার প্রতিবার PIN চায়
    String q = "";

    ListFilter(Activity a, Runnable changed) {
        this.a = a;
        this.changed = changed;
        view = Ui.col(a);
        search = new EditText(a);
        search.setSingleLine(true);
        search.setHint(T.s("search_hint"));
        search.setHintTextColor(Pal.muted);
        search.setTextColor(Pal.text);
        search.setTextSize(14);
        search.setBackground(Ui.round(Pal.card2, 14, Pal.stroke, 1));
        search.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { q = e.toString().trim().toLowerCase(Locale.ROOT); changed.run(); }
        });
        view.addView(search, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(8), 0, Ui.dp(2));
        for (int i = 0; i < KEYS.length; i++) {
            final int k = i;
            chips[i] = Ui.chip(a, T.s(KEYS[i]), i == type, v -> { if (k == VAULT) { Vault.unlock(a, () -> pick(k)); return; } pick(k); });
            r.addView(chips[i], Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
        }
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(r);
        view.addView(h);
        none = Ui.one(a, T.s("no_match"), 13.5f, Pal.sub, false);
        none.setVisibility(View.GONE);
        view.addView(none, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 10, 0, 0));
    }

    void pick(int k) { if (k != VAULT) Vault.unlocked = false; type = k; PrefsX.typeFilter(k == VAULT ? 0 : k); restyle(); changed.run(); }

    void restyle() {
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == type;
            chips[i].setTextColor(on ? Pal.onAccent : Pal.text);
            chips[i].setBackground(on ? Ui.round(Pal.accent, 20) : Ui.round(Pal.card2, 20, Pal.stroke, 1));
            Ui.press(chips[i], 20);
        }
    }

    boolean idle() { return type == 0 && q.isEmpty(); }
    void noMatch(boolean show) { none.setVisibility(show ? View.VISIBLE : View.GONE); }

    static int typeOf(Item it) {
        String n = it.name == null ? "" : it.name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String e = " " + (dot >= 0 ? n.substring(dot + 1) : "") + " ";
        if (e.trim().isEmpty() && it.kind == Item.KIND_VIDEO) return 1;
        if (VIDEO.contains(e)) return 1;
        if (MUSIC.contains(e)) return 2;
        if (APK.contains(e)) return 3;
        if (DOC.contains(e)) return 4;
        if (IMAGE.contains(e)) return 5;
        return 6;
    }

    boolean match(Item it) {
        boolean v = Vault.has(it);
        if (type == VAULT) { if (!v || !Vault.unlocked) return false; }
        else if (v) return false;   // গোপন ফাইল শুধু তালা খুললে
        else if (type != 0 && typeOf(it) != type) return false;
        if (q.isEmpty()) return true;
        String n = (it.name == null ? "" : it.name).toLowerCase(Locale.ROOT);
        String u = (it.url == null ? "" : it.url).toLowerCase(Locale.ROOT);
        return n.contains(q) || u.contains(q);
    }
}
