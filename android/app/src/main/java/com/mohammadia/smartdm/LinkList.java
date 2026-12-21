package com.mohammadia.smartdm;

import android.content.Intent;
import android.net.Uri;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;

/** অনেকগুলো লিংক একসাথে: পেস্ট বা শেয়ার করা লেখা, অথবা লিংকভরা .txt ফাইল থেকে */
final class LinkList {
    static final int PICK = 7711, MAX = 500;

    static ArrayList<String> all(String text) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (text == null) return new ArrayList<>();
        Matcher m = Sites.URL.matcher(text);
        while (m.find() && out.size() < MAX) {
            String u = m.group(1);
            while (u.endsWith(".") || u.endsWith(",") || u.endsWith(")") || u.endsWith("]")) u = u.substring(0, u.length() - 1);
            out.add(u);
        }
        return new ArrayList<>(out);
    }

    /** ভিডিওর সাইট, বা ফাইলের নাম ছাড়া পাতার লিংক (ভেতরের ভিডিও খোঁজা হবে); .zip, .apk, .mp4-এর মতো সরাসরি ফাইল হলে ফাইল */
    static boolean isVideo(String u) {
        if (Sites.isVideoSite(u)) return true;
        String p = android.net.Uri.parse(u).getPath();
        p = p == null ? "" : p.toLowerCase(java.util.Locale.ROOT);
        int slash = p.lastIndexOf('/'), dot = p.lastIndexOf('.');
        boolean fileLike = dot > slash && p.length() - dot <= 6 && !p.matches(".*\\.(html?|php|aspx?|jsp)$");
        return !fileLike;
    }

    static void pickFile(AddActivity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/*");
        try { a.startActivityForResult(i, PICK); } catch (Exception e) { Ui.toast(a, T.s("cant_open")); }
    }

    /** ফাইল বাছার পর: লেখা পড়ে লিংক বের করা */
    static void onPicked(AddActivity a, Uri uri) {
        StringBuilder b = new StringBuilder();
        try (InputStream in = a.getContentResolver().openInputStream(uri); BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null && b.length() < 2_000_000) b.append(line).append('\n');
        } catch (Exception e) { a.msg(T.s("ll_read_fail"), Pal.red); return; }
        ArrayList<String> urls = all(b.toString());
        if (urls.isEmpty()) { a.msg(T.s("ll_none"), Pal.red); return; }
        show(a, urls);
    }

    static void show(AddActivity a, ArrayList<String> urls) {
        a.job++;
        a.busy(false);
        a.actions.setVisibility(android.view.View.GONE);
        a.result.removeAllViews();
        int vids = 0;
        for (String u : urls) if (isVideo(u)) vids++;
        a.msg(T.f("ll_found", urls.size(), vids), Pal.sub);
        LinearLayout card = Ui.card(a);
        card.addView(Ui.text(a, T.f("ll_title", urls.size()), 15, Pal.text, true));
        for (int i = 0; i < Math.min(8, urls.size()); i++) card.addView(Ui.one(a, (i + 1) + ". " + urls.get(i), 12.5f, Pal.sub, false));
        if (urls.size() > 8) card.addView(Ui.one(a, "…", 13, Pal.sub, false));
        a.result.addView(card);
        final String[] sel = {"best"};
        if (vids > 0) {
            a.result.addView(Ui.one(a, T.s("ll_quality"), 13, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 14, 0, 8));
            String[] keys = {"best", "720", "480", "360", "mp3"};
            String[] names = {T.s("q_best"), "720p", "480p", "360p", T.s("q_mp3")};
            LinearLayout r = Ui.row(a);
            TextView[] chips = new TextView[keys.length];
            for (int i = 0; i < keys.length; i++) {
                final int k = i;
                chips[i] = Ui.chip(a, names[i], i == 0, v -> {
                    sel[0] = keys[k];
                    for (int j = 0; j < chips.length; j++) {
                        boolean on = j == k;
                        chips[j].setTextColor(on ? Pal.onAccent : Pal.text);
                        chips[j].setBackground(on ? Ui.round(Pal.accent, 20) : Ui.round(Pal.card2, 20, Pal.stroke, 1));
                    }
                });
                r.addView(chips[i], Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 8, 0));
            }
            HorizontalScrollView hs = new HorizontalScrollView(a);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(r);
            a.result.addView(hs);
        }
        LinearLayout act = Ui.row(a);
        act.addView(Ui.button(a, Icon.DOWNLOAD, T.f("pl_add", urls.size()), 0, v -> addAll(a, urls, sel[0], true)), Ui.lpw(1.4f));
        act.addView(Ui.button(a, Icon.QUEUE, T.s("pl_later"), 2, v -> addAll(a, urls, sel[0], false)), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        a.result.addView(act, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 16, 0, 0));
    }

    static void addAll(AddActivity a, ArrayList<String> urls, String q, boolean now) {
        for (String u : urls) {
            Item it = new Item();
            it.url = u;
            it.conns = Prefs.conns();
            if (isVideo(u)) {
                it.kind = Item.KIND_VIDEO;
                it.format = q;
                it.site = Sites.siteName(u);
                it.name = "";
            } else {
                it.kind = Item.KIND_FILE;
                it.name = "";
            }
            it.status = now ? Item.QUEUED : Item.PAUSED;
            if (!now) it.stateText = T.s("st_paused");
            Hub.add(it);
        }
        Ui.toast(a, T.f("ll_added", urls.size()));
        a.finish();
    }
}
