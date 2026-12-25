package com.mohammadia.smartdm;

import java.util.ArrayList;
import java.util.Locale;

/** একটা ডাউনলোড। ডাটাবেসে যা থাকে আর চলার সময় যা হিসাব হয়, দুটোই এখানে। */
public class Item {
    public static final int QUEUED = 0, RUNNING = 1, PAUSED = 2, DONE = 3, ERROR = 4, CONNECTING = 6, SAVING = 7;
    public static final int KIND_FILE = 0, KIND_VIDEO = 1, KIND_TORRENT = 2, KIND_ZIP = 3, KIND_LIVE = 4;

    public long id;
    public String url = "", name = "", mime = "", referer, cookies, ua, tempPath, finalUri, error, format, site;
    /** সাইটের থাম্বনেইলের ঠিকানা; আর কোন ফোল্ডারে সেভ হবে (null = যোগ করার সময় সেটিংস থেকে, "" = Download/SmartDM) */
    public String thumbUrl, saveDir;
    public long total = -1, done, created, finished, limit;
    public int status = QUEUED, conns = 8, kind = KIND_FILE;
    public boolean resumable;
    public boolean openWhenDone, notifyWhenDone = true;
    public final ArrayList<Seg> segs = new ArrayList<>();

    // চলার সময়ের হিসাব (ডাটাবেসে রাখা হয় না)
    public volatile long speed;
    public final float[] hist = new float[48];
    public int histN;
    public volatile String stateText = "";
    public volatile int active;
    long lastDone = -1;
    long lastTick;
    // নতুন সুবিধা: কেন অপেক্ষায় (নেট নেই, ডেটা সীমা, রাতের সময়…), আর নেট ফিরলে আবার চেষ্টার সময়
    public volatile String waitReason;
    volatile boolean autoHold;
    long retryAt, counted = -1;
    int netTries;

    public boolean isActive() { return status == RUNNING || status == CONNECTING || status == SAVING; }
    public boolean isWaiting() { return status == QUEUED || status == PAUSED || status == ERROR; }

    public float frac() {
        if (status == DONE) return 1f;
        return total > 0 ? Math.min(1f, done / (float) total) : 0f;
    }

    public long eta() {
        if (speed <= 0 || total <= 0) return -1;
        long e = Math.max(0, (total - done) / speed);
        return e > 99L * 3600 ? -1 : e;   // খুব ধীর হলে আজগুবি সময় না দেখানো
    }

    public String ext() {
        String n = name == null ? "" : name;
        int i = n.lastIndexOf('.');
        if (i > 0 && i < n.length() - 1 && n.length() - i <= 6) return n.substring(i + 1).toUpperCase(Locale.ROOT);
        if (kind == KIND_VIDEO || kind == KIND_LIVE) return "MP4";
        return "FILE";
    }

    public void pushHist(float v) {
        System.arraycopy(hist, 1, hist, 0, hist.length - 1);
        hist[hist.length - 1] = v;
        if (histN < hist.length) histN++;
    }

    public synchronized String segsToString() {
        StringBuilder b = new StringBuilder();
        for (Seg s : segs) {
            if (b.length() > 0) b.append(';');
            b.append(s.start).append(':').append(s.end).append(':').append(s.pos);
        }
        return b.toString();
    }

    public synchronized void segsFromString(String v) {
        segs.clear();
        if (v == null || v.isEmpty()) return;
        for (String p : v.split(";")) {
            String[] a = p.split(":");
            if (a.length != 3) continue;
            try {
                Seg s = new Seg();
                s.start = Long.parseLong(a[0]);
                s.end = Long.parseLong(a[1]);
                s.pos = Long.parseLong(a[2]);
                segs.add(s);
            } catch (NumberFormatException ignored) { }
        }
    }

    /** কানেকশনগুলো মিলে কত নামল (স্বাধীনভাবে হিসাব, যাতে done ঠিক থাকে) */
    public synchronized long segDone() {
        long d = 0;
        for (Seg s : segs) d += Math.max(0, s.pos - s.start);
        return d;
    }
}
