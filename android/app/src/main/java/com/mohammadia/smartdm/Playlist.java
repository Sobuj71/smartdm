package com.mohammadia.smartdm;

import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/** YouTube প্লেলিস্ট বা চ্যানেলের সব ভিডিও একসাথে নামানো */
final class Playlist {
    static final int MAX = 300;

    static boolean any(String url) {
        try {
            Uri u = Uri.parse(url);
            String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!(h.endsWith("youtube.com") || h.endsWith("youtu.be"))) return false;
            String p = u.getPath() == null ? "" : u.getPath();
            return u.getQueryParameter("list") != null || p.startsWith("/playlist") || p.startsWith("/channel/") || p.startsWith("/c/")
                    || p.matches("^/@[^/]+(/(videos|shorts|streams))?/?$");
        } catch (Exception e) { return false; }
    }

    static boolean only(String url) {
        try {
            Uri u = Uri.parse(url);
            return any(url) && u.getQueryParameter("v") == null && !String.valueOf(u.getHost()).endsWith("youtu.be");
        } catch (Exception e) { return false; }
    }

    static class Entry { String url, title; }

    static ArrayList<Entry> fetch(String url, String[] titleOut, int[] totalOut) throws Exception {
        YoutubeDLRequest r = new YoutubeDLRequest(url);
        r.addOption("-J");
        r.addOption("--flat-playlist");
        r.addOption("--yes-playlist");
        r.addOption("-I", "1:" + MAX);
        YoutubeDLResponse res = YoutubeDL.getInstance().execute(r, "smartdm-pl", null);
        JSONObject j = new JSONObject(res.getOut());
        titleOut[0] = j.optString("title", "");
        ArrayList<Entry> out = new ArrayList<>();
        walk(j.optJSONArray("entries"), out);
        totalOut[0] = Math.max(out.size(), j.optInt("playlist_count", out.size()));
        return out;
    }

    /** চ্যানেল বা প্লেলিস্টের প্রথম n-টা (নজরের জন্য) */
    static ArrayList<Entry> fetchLatest(String url, int n) throws Exception {
        YoutubeDLRequest r = new YoutubeDLRequest(url);
        r.addOption("-J");
        r.addOption("--flat-playlist");
        r.addOption("--yes-playlist");
        r.addOption("-I", "1:" + n);
        YoutubeDLResponse res = YoutubeDL.getInstance().execute(r, "smartdm-watch", null);
        ArrayList<Entry> out = new ArrayList<>();
        walk(new JSONObject(res.getOut()).optJSONArray("entries"), out);
        return out;
    }

    static void walk(JSONArray arr, ArrayList<Entry> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length() && out.size() < MAX; i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e == null) continue;
            if ("playlist".equals(e.optString("_type")) || (e.has("entries") && !e.has("url"))) { walk(e.optJSONArray("entries"), out); continue; }
            String u = e.optString("url", "");
            if (!u.startsWith("http") && !e.optString("id", "").isEmpty()) u = "https://www.youtube.com/watch?v=" + e.optString("id");
            if (!u.startsWith("http")) continue;
            Entry x = new Entry();
            x.url = u;
            x.title = e.optString("title", "");
            out.add(x);
        }
    }

    /** নতুন ডাউনলোডের পাতায় প্লেলিস্ট দেখানো */
    static void show(AddActivity a, int my, String url) {
        a.result.removeAllViews();
        a.actions.setVisibility(View.GONE);
        a.busy(true);
        a.msg(Hub.ytDone ? T.s("pl_loading") : T.s("yt_loading"), Pal.sub);
        new Thread(() -> {
            try {
                if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
                String[] title = {""};
                int[] total = {0};
                ArrayList<Entry> list = fetch(url, title, total);
                if (list.isEmpty()) throw new Exception(T.s("pl_failed"));
                a.post(my, () -> render(a, list, title[0], total[0], url));
            } catch (Throwable e) {
                String m = VideoJob.friendly(e);
                a.post(my, () -> { a.busy(false); a.msg(T.s("pl_failed") + ": " + m, Pal.red); });
            }
        }, "playlist").start();
    }

    static void render(AddActivity a, ArrayList<Entry> list, String title, int total, String srcUrl) {
        a.busy(false);
        a.msg("", Pal.sub);
        a.result.removeAllViews();
        LinearLayout card = Ui.card(a);
        card.addView(Ui.text(a, title.isEmpty() ? T.f("pl_title", list.size()) : title, 15, Pal.text, true));
        String sub = T.f("pl_title", list.size()) + (total > list.size() ? " • " + T.f("pl_more", list.size(), total) : "");
        card.addView(Ui.one(a, sub, 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 2, 0, 8));
        for (int i = 0; i < Math.min(8, list.size()); i++) {
            TextView t = Ui.one(a, (i + 1) + ". " + (list.get(i).title.isEmpty() ? list.get(i).url : list.get(i).title), 13, Pal.sub, false);
            card.addView(t);
        }
        if (list.size() > 8) card.addView(Ui.one(a, "…", 13, Pal.sub, false));
        a.result.addView(card);

        a.result.addView(Ui.one(a, T.s("pl_quality"), 13, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 14, 0, 8));
        String[] keys = {"best", "720", "480", "360", "mp3"};
        String[] names = {T.s("q_best"), "720p", "480p", "360p", T.s("q_mp3")};
        final String[] sel = {"best"};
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
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(r);
        a.result.addView(hs);

        LinearLayout act = Ui.row(a);
        act.addView(Ui.button(a, Icon.DOWNLOAD, T.f("pl_add", list.size()), 0, v -> addAll(a, list, sel[0], true)), Ui.lpw(1.4f));
        act.addView(Ui.button(a, Icon.QUEUE, T.s("pl_later"), 2, v -> addAll(a, list, sel[0], false)), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        a.result.addView(act, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 16, 0, 0));
        // নতুন ভিডিও এলে নিজে নামানো (Watch.java)
        a.result.addView(Ui.button(a, Icon.REFRESH, T.s(Watch.has(srcUrl) ? "wa_on" : "wa_add"), 2, v -> {
            Watch.add(a, srcUrl, title, sel[0], list);
            Ui.toast(a, T.s("wa_added"));
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        a.result.addView(Ui.text(a, T.s("wa_hint"), 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 6, 0, 0));
    }

    static void addAll(AddActivity a, ArrayList<Entry> list, String q, boolean now) {
        for (Entry e : list) {
            Item it = new Item();
            it.url = e.url;
            it.kind = Item.KIND_VIDEO;
            it.format = q;
            it.site = "YouTube";
            it.conns = Prefs.conns();
            it.name = Store.clean(e.title.isEmpty() ? "video" : e.title) + ("mp3".equals(q) ? ".mp3" : ".mp4");
            it.status = now ? Item.QUEUED : Item.PAUSED;
            if (!now) it.stateText = T.s("st_paused");
            Hub.add(it);
        }
        Ui.toast(a, T.f("pl_added", list.size()));
        a.finish();
    }
}
