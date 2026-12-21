package com.mohammadia.smartdm;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * চ্যানেল বা প্লেলিস্টে নজর: নতুন ভিডিও এলে নিজে নামানো।
 * ফোন ৬ ঘণ্টা পরপর (নেট থাকলে) সর্বশেষ ১৫টা ভিডিও দেখে; আগে দেখা ভিডিও আবার নামায় না।
 */
final class Watch {
    static final int JOB = 7703, LATEST = 15, KEEP = 400;
    static final long EVERY = 6 * 60 * 60 * 1000L;

    static class W { String url, title, q; long last; final HashSet<String> seen = new HashSet<>(); }

    static synchronized ArrayList<W> list() {
        ArrayList<W> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(PrefsX.sp().getString("watches", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                W w = new W();
                w.url = o.optString("url"); w.title = o.optString("title"); w.q = o.optString("q", "best"); w.last = o.optLong("last");
                JSONArray s = o.optJSONArray("seen");
                if (s != null) for (int k = 0; k < s.length(); k++) w.seen.add(s.optString(k));
                out.add(w);
            }
        } catch (Exception ignored) { }
        return out;
    }

    static synchronized void save(ArrayList<W> ws) {
        JSONArray a = new JSONArray();
        try {
            for (W w : ws) {
                JSONObject o = new JSONObject().put("url", w.url).put("title", w.title).put("q", w.q).put("last", w.last);
                JSONArray s = new JSONArray();
                int n = 0;
                for (String x : w.seen) { if (n++ >= KEEP) break; s.put(x); }
                o.put("seen", s);
                a.put(o);
            }
        } catch (Exception ignored) { }
        PrefsX.sp().edit().putString("watches", a.toString()).apply();
    }

    static boolean has(String url) { for (W w : list()) if (w.url.equals(url)) return true; return false; }

    /** নতুন নজর: এখনকার ভিডিওগুলো "দেখা হয়েছে" ধরা হয়, শুধু পরের নতুনগুলো নামবে */
    static void add(Context c, String url, String title, String q, ArrayList<Playlist.Entry> current) {
        ArrayList<W> ws = list();
        for (W w : ws) if (w.url.equals(url)) { w.q = q; save(ws); plan(c); return; }
        W w = new W();
        w.url = url; w.title = title == null ? "" : title; w.q = q; w.last = System.currentTimeMillis();
        for (Playlist.Entry e : current) w.seen.add(e.url);
        ws.add(w);
        save(ws);
        plan(c);
    }

    static void remove(Context c, String url) {
        ArrayList<W> ws = list();
        ws.removeIf(w -> w.url.equals(url));
        save(ws);
        plan(c);
    }

    /** ৬ ঘণ্টা পরপর দেখার কাজ ফোনে বসানো (নজর না থাকলে বাতিল) */
    static void plan(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (list().isEmpty()) { js.cancel(JOB); return; }
            if (js.getPendingJob(JOB) != null) return;
            js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, WakeJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(EVERY).setPersisted(true).build());
        } catch (Exception ignored) { }
    }

    /** সব নজর একবার দেখা; কয়টা নতুন ভিডিও যোগ হলো তা ফেরত দেয় */
    static int checkAll() {
        if (!Hub.waitYt(120_000)) return 0;
        int added = 0;
        ArrayList<W> ws = list();
        for (W w : ws) {
            try {
                ArrayList<Playlist.Entry> latest = Playlist.fetchLatest(w.url, LATEST);
                for (Playlist.Entry e : latest) {
                    if (w.seen.contains(e.url)) continue;
                    w.seen.add(e.url);
                    if (Hub.duplicate(e.url)) continue;
                    Item it = new Item();
                    it.url = e.url;
                    it.kind = Item.KIND_VIDEO;
                    it.format = w.q;
                    it.site = Sites.siteName(e.url);
                    it.conns = Prefs.conns();
                    it.name = Store.clean(e.title.isEmpty() ? "video" : e.title) + ("mp3".equals(w.q) ? ".mp3" : ".mp4");
                    it.status = Item.QUEUED;
                    Hub.add(it);
                    added++;
                }
                w.last = System.currentTimeMillis();
            } catch (Exception ignored) { }
        }
        save(ws);
        return added;
    }
}
