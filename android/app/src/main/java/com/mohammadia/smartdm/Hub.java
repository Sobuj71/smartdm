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
        HandlerThread ht = new HandlerThread("smartdm-hub");
        ht.start();
        h = new Handler(ht.getLooper());
        h.postDelayed(Hub::tick, 500);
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
        if (it.conns <= 0) it.conns = Prefs.conns();
        if (it.limit == 0) it.limit = Prefs.limit();
        it.openWhenDone = Prefs.openWhenDone();
        it.notifyWhenDone = Prefs.notifyWhenDone();
        db.insert(it);
        synchronized (items) { items.add(0, it); }
        kick();
        return it;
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
        if (j != null) j.pause();
        if (it.status == Item.QUEUED) { it.status = Item.PAUSED; it.stateText = T.s("st_paused"); save(it); }
    }

    public static void resume(long id) {
        Item it = get(id);
        if (it == null || it.status == Item.DONE || it.isActive()) return;
        it.status = Item.QUEUED;
        it.error = null;
        it.stateText = T.s("st_queued");
        save(it);
        kick();
    }

    public static void cancel(long id) { remove(id, false); }

    public static void remove(long id, boolean deleteFile) {
        Item it = get(id);
        if (it == null) return;
        Job j;
        synchronized (jobs) { j = jobs.remove(id); }
        if (j != null) j.cancel();
        synchronized (items) { items.remove(it); }
        db.delete(id);
        new Thread(() -> {
            try { Thread.sleep(800); } catch (InterruptedException ignored) { }
            Store.deleteTemp(it);
            if (deleteFile) Store.deleteFinal(app, it);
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
            synchronized (it) { it.segs.clear(); }
            it.done = 0; it.total = it.kind == Item.KIND_VIDEO ? -1 : it.total;
            it.tempPath = null; it.finalUri = null; it.error = null; it.status = Item.QUEUED;
            save(it);
            kick();
        }).start();
    }

    public static void setLimit(long id, long bps) {
        Item it = get(id);
        if (it == null) return;
        boolean changedVideo = it.kind == Item.KIND_VIDEO && it.isActive() && it.limit != bps;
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
    public static boolean busy() { return countActive() > 0 || countQueued() > 0; }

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
        if (Prefs.wifiOnly() && !onWifi()) return;
        int running = countActive();
        int max = Math.max(1, Prefs.parallel());
        List<Item> snap = snapshot();
        for (int i = snap.size() - 1; i >= 0 && running < max; i--) {   // পুরনোটা আগে
            Item it = snap.get(i);
            if (it.status != Item.QUEUED) continue;
            synchronized (jobs) { if (jobs.containsKey(it.id)) continue; }
            Job j = it.kind == Item.KIND_VIDEO ? new VideoJob(app, it) : new Engine(app, it);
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
                } else if (it.kind == Item.KIND_VIDEO && it.isActive()) {
                    it.active = 1;
                } else {
                    it.active = 0;
                    it.lastTick = 0;
                    it.lastDone = -1;
                    if (!it.isActive()) it.speed = 0;
                }
                if (histTick && it.isActive()) it.pushHist(it.speed);
                if (it.isActive()) sum += it.speed;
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
        android.util.Log.i("SmartDM", "DONE id=" + it.id + " kind=" + it.kind + " size=" + it.total + " name=" + it.name + " uri=" + it.finalUri);
        if (h != null) h.post(Hub::schedule);
        DownloadService.notifyDone(app, it);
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
