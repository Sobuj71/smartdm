package com.mohammadia.smartdm;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** সব ডাউনলোড চালায়: কিউ থেকে শুরু করে, স্পিড মাপে, জমা রাখে আর নোটিফিকেশনের সার্ভিস চালু রাখে। */
public final class Hub {
    public interface Job { void start(); void pause(); void cancel(); boolean alive(); }

    static Context app;
    static Db db;
    static final ArrayList<Item> items = new ArrayList<>();
    static final HashMap<Long, Job> jobs = new HashMap<>();
    static Handler h;
    static volatile boolean ytReady;
    static volatile String ytError;
    static final Object ytLock = new Object();
    static long lastSave, lastHist;
    static String lastWhy = "";
    static volatile long totalSpeed;

    static void init(Context c) {
        app = c.getApplicationContext();
        db = new Db(app);
        List<Item> all = db.all();
        synchronized (items) {
            items.clear();
            for (Item it : all) {
                // অ্যাপ হঠাৎ বন্ধ হলে চলতে থাকা ডাউনলোড আবার কিউতে ফেরে, পরে নিজে থেকে চলবে
                if (it.status == Item.RUNNING || it.status == Item.CONNECTING || it.status == Item.SAVING) it.status = Item.QUEUED;
                it.done = it.kind == Item.KIND_FILE && !it.segs.isEmpty() ? it.segDone() : it.done;
                items.add(it);
            }
        }
        int doneN = 0;
        for (Item it : all) if (it.status == Item.DONE) doneN++;
        android.util.Log.i("SmartDM", "HUB loaded items=" + all.size() + " done=" + doneN);
        HandlerThread ht = new HandlerThread("smartdm-hub");
        ht.start();
        h = new Handler(ht.getLooper());
        h.postDelayed(Hub::tick, 500);
        // নেট ফিরলে অপেক্ষার ডাউনলোড সঙ্গে সঙ্গে আবার চালু
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network n) { h.postDelayed(Hub::netBack, 1500); }
                @Override public void onCapabilitiesChanged(android.net.Network n, NetworkCapabilities c) { h.post(Hub::schedule); }
            });
        } catch (Exception ignored) { }
    }

    /** নেট ফিরেছে বা ফোন জাগিয়েছে: অপেক্ষার ডাউনলোড এখনই আবার চেষ্টা */
    static void netBack() {
        for (Item it : snapshot()) if (it.status == Item.QUEUED) it.retryAt = 0;
        kick();
    }

    /** ইন্টারনেট চলে যাওয়ার মতো ত্রুটি কিনা: এগুলোতে "ব্যর্থ" না দেখিয়ে অপেক্ষা করা হয় */
    static boolean netFail(Item it) {
        if (!Gate.online()) return true;
        String e = it.error == null ? "" : it.error;
        if (e.equals(T.s("err_net")) || e.equals(T.s("err_timeout"))) return true;
        if (e.equals(T.s("err_frag"))) return it.netTries < 5;   // টুকরা আসেনি: কয়েকবার নিজে আবার চেষ্টা
        String l = e.toLowerCase(java.util.Locale.ROOT);
        String[] keys = {"unable to resolve host", "failed to connect", "connection reset", "connection closed early", "connection abort", "software caused",
                "timeout", "timed out", "network is unreachable", "econnreset", "etimedout", "enetunreach", "unexpected end of stream", "http error 50", "http 50",
                "unable to download webpage", "remote end closed", "incompleteread", "no address associated"};
        for (String k : keys) if (l.contains(k)) return true;
        return false;
    }

    public static List<Item> snapshot() {
        synchronized (items) { return new ArrayList<>(items); }
    }

    public static Item get(long id) {
        synchronized (items) { for (Item it : items) if (it.id == id) return it; }
        return null;
    }

    public static void save(Item it) { try { db.save(it); } catch (Exception ignored) { } }

    public static Item add(Item it) {
        it.created = System.currentTimeMillis();
        if (it.saveDir == null) it.saveDir = Prefs.saveDir();
        if (it.conns <= 0) it.conns = Prefs.conns();
        if (it.limit == 0) it.limit = Prefs.limit();
        it.openWhenDone = Prefs.openWhenDone();
        it.notifyWhenDone = Prefs.notifyWhenDone();
        db.insert(it);
        synchronized (items) { items.add(0, it); }
        kick();
        return it;
    }

    /** আগে নামানো ফাইল তালিকায় ফেরানো (Restore.java): আবার নামানো হয় না, শুধু সম্পন্ন হিসেবে জমা */
    static void addDone(Item it) {
        db.insert(it);
        synchronized (items) { items.add(0, it); }
    }

    public static boolean duplicate(String url) {
        synchronized (items) {
            for (Item it : items) if (url.equals(it.url) && it.status != Item.DONE) return true;
        }
        return false;
    }

    public static void pause(long id) {
        Item it = get(id);
        if (it == null) return;
        Job j;
        synchronized (jobs) { j = jobs.get(id); }
        it.autoHold = false;
        it.waitReason = null;
        if (j != null) j.pause();
        if (it.status == Item.QUEUED) { it.status = Item.PAUSED; it.stateText = T.s("st_paused"); save(it); }
    }

    public static void resume(long id) {
        Item it = get(id);
        if (it == null || it.status == Item.DONE || it.isActive()) return;
        it.status = Item.QUEUED;
        it.error = null;
        it.retryAt = 0;
        it.netTries = 0;
        it.stateText = T.s("st_queued");
        save(it);
        kick();
    }

    public static void cancel(long id) { remove(id, false); }

    /** মেয়াদ শেষ লিংকের জায়গায় নতুনটা; আগে নামানো অংশ থাকে। ভুল হলে বার্তা, ঠিক থাকলে null। নেটওয়ার্কের কাজ, আলাদা থ্রেডে ডাকতে হবে। */
    static String relink(long id, String url) {
        Item it = get(id);
        if (it == null || it.kind != Item.KIND_FILE || it.status == Item.DONE) return T.s("gd_relink_size");
        try {
            for (int i = 0; i < 50; i++) {   // আগের কানেকশনগুলো থামা পর্যন্ত অপেক্ষা
                Job j;
                synchronized (jobs) { j = jobs.get(id); }
                if (j == null || !j.alive()) break;
                Thread.sleep(100);
            }
            boolean sameHost = Sites.host(url).equals(Sites.host(it.url));
            String cookies = sameHost ? it.cookies : null;   // অন্য সাইটে লগইন কুকি নয়
            Engine.Probe p = Engine.probe(url, it.ua, it.referer, cookies);
            if (it.total > 0 && it.done > 0 && (p.total != it.total || !p.resumable)) return T.s("gd_relink_size");
            synchronized (it) { it.url = url; it.cookies = cookies; }
            save(it);
            h.post(() -> resume(id));
            return null;
        } catch (Exception e) { return Engine.friendly(e); }
    }

    public static void remove(long id, boolean deleteFile) {
        Item it = get(id);
        if (it == null) return;
        Job j;
        synchronized (jobs) { j = jobs.remove(id); }
        if (j != null) j.cancel();
        synchronized (items) { items.remove(it); }
        db.delete(id);
        ZipOpen.forget(id);
        new Thread(() -> {
            try { Thread.sleep(800); } catch (InterruptedException ignored) { }
            Store.deleteTemp(it);
            if (deleteFile) Store.deleteFinal(app, it);
            Thumbs.drop(it.id);
        }).start();
    }

    public static void restart(long id) {
        Item it = get(id);
        if (it == null) return;
        Job j;
        synchronized (jobs) { j = jobs.remove(id); }
        if (j != null) j.cancel();
        new Thread(() -> {
            try { Thread.sleep(600); } catch (InterruptedException ignored) { }
            Store.deleteTemp(it);
            Thumbs.drop(it.id);
            synchronized (it) { it.segs.clear(); }
            it.done = 0; it.total = it.kind == Item.KIND_VIDEO || it.kind == Item.KIND_LIVE ? -1 : it.total;
            it.tempPath = null; it.finalUri = null; it.error = null; it.status = Item.QUEUED;
            save(it);
            kick();
        }).start();
    }

    public static void setLimit(long id, long bps) {
        Item it = get(id);
        if (it == null) return;
        boolean changedVideo = (it.kind == Item.KIND_VIDEO || it.kind == Item.KIND_TORRENT) && it.isActive() && it.limit != bps;
        it.limit = bps;
        save(it);
        if (changedVideo) {   // yt-dlp চলার মাঝে লিমিট বদলায় না, তাই একবার থামিয়ে আবার চালায়
            pause(id);
            h.postDelayed(() -> resume(id), 1500);
        }
    }

    public static void pauseAll() { for (Item it : snapshot()) if (it.isActive() || it.status == Item.QUEUED) pause(it.id); }
    public static void resumeAll() { for (Item it : snapshot()) if (it.isWaiting()) resume(it.id); }

    public static int countActive() { int n = 0; for (Item it : snapshot()) if (it.isActive()) n++; return n; }
    public static int countQueued() { int n = 0; for (Item it : snapshot()) if (it.status == Item.QUEUED) n++; return n; }
    /** এখন কাজ আছে কিনা (অপেক্ষার ডাউনলোড চলতে না পারলে নেই, তখন নোটিফিকেশন সরে যায় আর ফোন পরে জাগায়) */
    public static boolean busy() {
        if (countActive() > 0 || ZipOpen.busy.get() > 0) return true;
        if (countQueued() == 0) return false;
        if (Gate.reason() != null) return false;
        long now = System.currentTimeMillis();
        for (Item it : snapshot()) if (it.status == Item.QUEUED && it.retryAt <= now) return true;
        return false;
    }

    /** সার্ভিস চালু করে, যাতে অ্যাপ বন্ধ করলেও ডাউনলোড চলে */
    public static void kick() {
        if (h != null) h.post(Hub::schedule);
        try {
            Intent i = new Intent(app, DownloadService.class);
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i); else app.startService(i);
        } catch (Exception ignored) { }
    }

    static boolean onWifi() {
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (Exception e) { return true; }
    }

    static void schedule() {
        // শেষ হওয়া কাজ সরানো
        synchronized (jobs) {
            ArrayList<Long> deadIds = new ArrayList<>();
            for (java.util.Map.Entry<Long, Job> e : jobs.entrySet()) if (!e.getValue().alive()) deadIds.add(e.getKey());
            for (Long id : deadIds) jobs.remove(id);
        }
        String why = Gate.reason();
        if (!java.util.Objects.equals(why, lastWhy)) { lastWhy = why; android.util.Log.i("SmartDM", "GATE " + (why == null ? "open" : why)); }
        long now = System.currentTimeMillis(), nextTry = Long.MAX_VALUE;
        int queued = 0;
        for (Item it : snapshot()) {
            // শর্তের কারণে থামানো ডাউনলোড আবার কিউতে (চালু হলে নিজে চলবে)
            if (it.autoHold && it.status == Item.PAUSED) { synchronized (jobs) { if (jobs.containsKey(it.id)) continue; } it.status = Item.QUEUED; it.autoHold = false; save(it); }
            if (it.status == Item.QUEUED) { queued++; if (it.retryAt > now) nextTry = Math.min(nextTry, it.retryAt); }
        }
        if (why != null) {
            for (Item it : snapshot()) {
                if (it.status == Item.QUEUED) it.waitReason = why;
                else if (it.isActive()) {   // চলতে থাকা ডাউনলোড থামিয়ে কিউতে ফেরত
                    Job j; synchronized (jobs) { j = jobs.get(it.id); }
                    if (!it.autoHold) android.util.Log.i("SmartDM", "HOLD id=" + it.id + " reason=" + why);
                    it.autoHold = true; it.waitReason = why;
                    if (j != null) j.pause();
                }
            }
            Gate.plan(queued > 0 || countActive() > 0, 0);
            return;
        }
        for (Item it : snapshot()) if (it.status == Item.QUEUED && it.retryAt <= now) it.waitReason = null;
        Gate.plan(nextTry != Long.MAX_VALUE, nextTry == Long.MAX_VALUE ? 0 : nextTry - now);
        int running = countActive();
        int max = Math.max(1, Prefs.parallel());
        List<Item> snap = snapshot();
        for (int i = snap.size() - 1; i >= 0 && running < max; i--) {   // পুরনোটা আগে
            Item it = snap.get(i);
            if (it.status != Item.QUEUED || it.retryAt > now) continue;
            synchronized (jobs) { if (jobs.containsKey(it.id)) continue; }
            Job j = it.kind == Item.KIND_VIDEO ? new VideoJob(app, it) : it.kind == Item.KIND_TORRENT ? new TorrentJob(app, it)
                    : it.kind == Item.KIND_ZIP ? new ZipJob(app, it) : it.kind == Item.KIND_LIVE ? new LiveJob(app, it) : new Engine(app, it);
            it.status = Item.CONNECTING;
            synchronized (jobs) { jobs.put(it.id, j); }
            j.start();
            running++;
        }
    }

    static void tick() {
        try {
            long now = System.currentTimeMillis();
            long sum = 0;
            boolean histTick = now - lastHist >= 1000;
            for (Item it : snapshot()) {
                if (it.kind == Item.KIND_FILE && it.isActive()) {
                    long dt = it.lastTick == 0 ? 0 : now - it.lastTick;
                    if (dt >= 900) {
                        long d = it.done - Math.max(0, it.lastDone);
                        long inst = it.lastDone < 0 ? 0 : Math.max(0, d * 1000 / dt);
                        it.speed = it.speed == 0 ? inst : (long) (it.speed * 0.6 + inst * 0.4);
                        int act = 0;
                        synchronized (it) {
                            for (Seg s : it.segs) {
                                if (s.owned && !s.finished()) {
                                    act++;
                                    long sd = s.lastPos < 0 ? 0 : Math.max(0, s.pos - s.lastPos);
                                    long si = sd * 1000 / dt;
                                    s.speed = s.speed == 0 ? si : (long) (s.speed * 0.6 + si * 0.4);
                                } else s.speed = 0;
                                s.lastPos = s.pos;
                            }
                        }
                        it.active = act;
                        it.lastDone = it.done;
                        it.lastTick = now;
                    } else if (it.lastTick == 0) {
                        it.lastTick = now;
                        it.lastDone = it.done;
                    }
                } else if (it.kind != Item.KIND_FILE && it.isActive()) {
                    // ভিডিও, টরেন্ট, ZIP আর লাইভ নিজেরাই স্পিড ও কানেকশন বসায়
                    if (it.kind != Item.KIND_TORRENT) it.active = 1;
                } else {
                    it.active = 0;
                    it.lastTick = 0;
                    it.lastDone = -1;
                    if (!it.isActive()) it.speed = 0;
                }
                if (histTick && it.isActive()) it.pushHist(it.speed);
                if (it.isActive()) sum += it.speed;
                // ডেটার হিসাব: আগের বারের পর কত নামল
                if (it.isActive()) {
                    long d = it.done;
                    if (it.counted >= 0) Usage.add(d >= it.counted ? d - it.counted : d, onWifi());
                    it.counted = d;
                } else it.counted = -1;
            }
            totalSpeed = sum;
            if (histTick) lastHist = now;
            if (now - lastSave > 3000) {
                lastSave = now;
                for (Item it : snapshot()) if (it.isActive()) save(it);
            }
            schedule();
        } catch (Throwable ignored) {
        } finally {
            h.postDelayed(Hub::tick, 500);
        }
    }

    static void onFinished(Item it) {
        it.netTries = 0; it.retryAt = 0; it.waitReason = null;
        android.util.Log.i("SmartDM", "DONE id=" + it.id + " kind=" + it.kind + " size=" + it.total + " name=" + it.name + " uri=" + it.finalUri);
        if (h != null) h.post(Hub::schedule);
        DownloadService.notifyDone(app, it);
        if (PrefsX.autoUnzip()) ZipOpen.start(app, it);
        if (Prefs.vibrate()) {
            try {
                Vibrator v = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null && Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
            } catch (Exception ignored) { }
        }
        if (it.openWhenDone) {
            try { Intent i = Store.openIntent(it); if (i != null) app.startActivity(i); } catch (Exception ignored) { }
        }
    }

    static void onFailed(Item it) {
        if (it.netTries < 60 && netFail(it)) {   // নেট গেছে: "ব্যর্থ" নয়, অপেক্ষা; নেট ফিরলে নিজে চালু
            it.netTries++;
            it.status = Item.QUEUED;
            it.retryAt = System.currentTimeMillis() + Math.min(5 * 60_000L, 10_000L << Math.min(5, it.netTries - 1));
            it.waitReason = T.s("w_net");
            it.stateText = it.waitReason;
            it.speed = 0;
            save(it);
            android.util.Log.i("SmartDM", "NETWAIT id=" + it.id + " tries=" + it.netTries + " error=" + it.error);
            if (h != null) h.post(Hub::schedule);
            return;
        }
        android.util.Log.w("SmartDM", "FAILED id=" + it.id + " kind=" + it.kind + " url=" + it.url + " error=" + it.error);
        if (h != null) h.post(Hub::schedule);
        DownloadService.notifyFailed(app, it);
    }

    // ---------------- yt-dlp ----------------
    static void ytInitDone(String err) {
        synchronized (ytLock) {
            ytDone = true;
            ytError = err;
            ytReady = err == null;
            ytLock.notifyAll();
        }
    }

    static volatile boolean ytDone;

    public static boolean waitYt(long ms) {
        long end = System.currentTimeMillis() + ms;
        synchronized (ytLock) {
            while (!ytDone && System.currentTimeMillis() < end) {
                try { ytLock.wait(500); } catch (InterruptedException e) { return false; }
            }
        }
        return ytReady;
    }
}
