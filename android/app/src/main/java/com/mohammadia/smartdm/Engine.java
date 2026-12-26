package com.mohammadia.smartdm;

import android.content.Context;
import android.net.Uri;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * IDM-এর মতো মাল্টি-কানেকশন ডাউনলোড ইঞ্জিন।
 * ফাইলটা কয়েক ভাগে ভাগ হয়, প্রতিটা ভাগ আলাদা কানেকশনে নামে। কোনো কানেকশন আগে শেষ হলে
 * সবচেয়ে বড় বাকি অংশের অর্ধেক নিজে নিয়ে নেয় (ডায়নামিক সেগমেন্টেশন)। থামালে প্রতিটা ভাগ
 * কোথায় ছিল তা জমা থাকে, তাই পরে সেখান থেকেই আবার শুরু হয়।
 */
public class Engine implements Hub.Job {
    public static final String UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    static final int BUF = 64 * 1024;
    static final long MIN_SPLIT = 1024 * 1024;
    static final int MAX_TRIES = 6;

    final Item it;
    final Context ctx;
    volatile boolean stop, cancel;
    final ArrayList<HttpURLConnection> open = new ArrayList<>();
    final Throttle throttle = new Throttle();
    Thread main;
    String liveUrl;
    File file;
    volatile String lastError;

    public Engine(Context c, Item it) { this.ctx = c.getApplicationContext(); this.it = it; }

    @Override public void start() {
        stop = false; cancel = false;
        main = new Thread(this::run, "dl-" + it.id);
        main.start();
    }

    @Override public void pause() { stop = true; closeAll(); }
    @Override public void cancel() { cancel = true; stop = true; closeAll(); }
    @Override public boolean alive() { return main != null && main.isAlive(); }

    private void closeAll() {
        synchronized (open) {
            for (HttpURLConnection c : open) { try { c.disconnect(); } catch (Exception ignored) { } }
            open.clear();
        }
    }

    // ---------------- সার্ভার যাচাই ----------------
    public static class Probe {
        public String finalUrl, name, mime;
        public long total = -1;
        public boolean resumable;
        public int code;
    }

    static HttpURLConnection connect(String url, String ua, String referer, String cookies, String range) throws IOException {
        String cur = Links.mirror(url);
        for (int hop = 0; hop < 10; hop++) {
            boolean mirrored = Links.isMirror(cur);
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            String chosen = PrefsX.profileUa();
            c.setRequestProperty("User-Agent", !chosen.isEmpty() ? chosen : ua != null && !ua.isEmpty() ? ua : UA);
            c.setRequestProperty("Accept", "*/*");
            c.setRequestProperty("Accept-Encoding", "identity");
            if (!mirrored && referer != null && !referer.isEmpty()) c.setRequestProperty("Referer", referer);
            if (!mirrored && cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
            if (range != null) c.setRequestProperty("Range", range);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && code != 304) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("HTTP " + code);
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            return c;
        }
        throw new IOException("too many redirects");
    }

    public static Probe probe(String url, String ua, String referer, String cookies) throws IOException {
        HttpURLConnection c = connect(url, ua, referer, cookies, "bytes=0-");
        Probe p = new Probe();
        try {
            p.code = c.getResponseCode();
            p.finalUrl = c.getURL().toString();
            if (p.code == 206) {
                String cr = c.getHeaderField("Content-Range");
                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash > 0) {
                        try { p.total = Long.parseLong(cr.substring(slash + 1).trim()); } catch (NumberFormatException ignored) { }
                    }
                }
                p.resumable = p.total > 0;
            } else if (p.code == 200) {
                p.total = c.getContentLengthLong();
                p.resumable = false;
            } else {
                throw new IOException("HTTP " + p.code);
            }
            p.mime = c.getContentType();
            String n = cdName(c.getHeaderField("Content-Disposition"));
            if (n == null || n.isEmpty()) n = urlName(p.finalUrl);
            if (n == null || n.isEmpty()) n = urlName(url);
            if (n == null || n.isEmpty()) n = "download";
            p.name = withExt(Store.clean(n), p.mime);
        } finally {
            c.disconnect();
        }
        return p;
    }

    static String cdName(String cd) {
        if (cd == null) return null;
        Matcher m = Pattern.compile("filename\\*\\s*=\\s*([^']*)'[^']*'([^;]+)", Pattern.CASE_INSENSITIVE).matcher(cd);
        if (m.find()) {
            try {
                String cs = m.group(1).trim();
                return URLDecoder.decode(m.group(2).trim().replace("+", "%2B"), cs.isEmpty() ? "UTF-8" : cs);
            } catch (Exception ignored) { }
        }
        m = Pattern.compile("filename\\s*=\\s*\"?([^\";]+)\"?", Pattern.CASE_INSENSITIVE).matcher(cd);
        if (m.find()) return m.group(1).trim();
        return null;
    }

    static String urlName(String url) {
        try {
            String s = Uri.parse(url).getLastPathSegment();
            return s == null ? null : s.trim();
        } catch (Exception e) { return null; }
    }

    static String withExt(String name, String mime) {
        if (name.lastIndexOf('.') > 0) return name;
        if (mime == null) return name;
        int i = mime.indexOf(';');
        String m = (i > 0 ? mime.substring(0, i) : mime).trim().toLowerCase(Locale.ROOT);
        String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(m);
        return ext == null ? name : name + "." + ext;
    }

    // ---------------- মূল কাজ ----------------
    private void run() {
        it.status = Item.CONNECTING;
        it.stateText = T.s("st_connecting");
        it.error = null;
        try {
            if (it.tempPath == null) it.tempPath = new File(Store.tempDir(ctx), "dl_" + it.id + ".part").getAbsolutePath();
            file = new File(it.tempPath);

            Probe p = probe(it.url, it.ua, it.referer, it.cookies);
            liveUrl = p.finalUrl;
            if (it.name == null || it.name.isEmpty()) it.name = p.name;
            if (it.mime == null || it.mime.isEmpty()) it.mime = p.mime;
            boolean fresh;
            synchronized (it) {
                fresh = it.segs.isEmpty() || !p.resumable || !it.resumable || p.total != it.total || !file.exists();
                it.resumable = p.resumable;
                it.total = p.total;
                if (fresh) {
                    it.segs.clear();
                    if (p.resumable && p.total > 0) {
                        int n = (int) Math.max(1, Math.min(it.conns, p.total / (512 * 1024)));
                        long part = p.total / n;
                        for (int i = 0; i < n; i++) {
                            Seg s = new Seg();
                            s.start = i * part;
                            s.end = i == n - 1 ? p.total - 1 : (i + 1) * part - 1;
                            s.pos = s.start;
                            it.segs.add(s);
                        }
                    } else {
                        Seg s = new Seg();
                        s.start = 0; s.pos = 0;
                        s.end = p.total > 0 ? p.total - 1 : Long.MAX_VALUE;
                        it.segs.add(s);
                    }
                    it.done = 0;
                }
                for (Seg s : it.segs) s.owned = false;
                it.done = it.segDone();
            }
            if (fresh && file.exists()) file.delete();
            if (p.total > 0) {
                try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                    if (raf.length() != p.total) raf.setLength(p.total);
                }
            } else {
                file.createNewFile();
            }
            Hub.save(it);

            if (stop) { finishStopped(); return; }
            it.status = Item.RUNNING;
            it.stateText = T.s("st_receiving");

            int workers = it.resumable ? Math.max(1, it.conns) : 1;
            ArrayList<Thread> ts = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                Thread t = new Thread(this::worker, "dl-" + it.id + "-" + i);
                ts.add(t);
                t.start();
            }
            for (Thread t : ts) { try { t.join(); } catch (InterruptedException ignored) { } }

            if (stop) { finishStopped(); return; }

            boolean all = true;
            synchronized (it) {
                for (Seg s : it.segs) if (!s.finished()) { all = false; break; }
                if (all && it.total <= 0) it.total = it.done;
            }
            if (!all) throw new IOException(lastError != null ? lastError : "incomplete");

            it.status = Item.SAVING;
            it.stateText = T.s("st_saving");
            it.speed = 0;
            if (it.total > 0) {
                try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                    if (raf.length() > it.total) raf.setLength(it.total);
                }
            }
            it.finalUri = Store.publish(ctx, file, it);
            it.done = it.total > 0 ? it.total : it.done;
            it.status = Item.DONE;
            it.finished = System.currentTimeMillis();
            it.stateText = T.s("st_done");
            Hub.save(it);
            Hub.onFinished(it);
        } catch (Exception e) {
            if (stop) { finishStopped(); return; }
            it.status = Item.ERROR;
            it.error = friendly(e);
            it.stateText = it.error;
            it.speed = 0;
            Hub.save(it);
            Hub.onFailed(it);
        }
    }

    private void finishStopped() {
        it.speed = 0;
        if (cancel) {
            if (file != null) file.delete();
            return;
        }
        it.status = Item.PAUSED;
        it.stateText = T.s("st_paused");
        Hub.save(it);
        android.util.Log.i("SmartDM", "PAUSED id=" + it.id + " done=" + it.done + " total=" + it.total + " segs=" + it.segs.size());
    }

    static String friendly(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (m.contains("HTTP 403") || m.contains("HTTP 410")) return T.s("err_expired") + " (" + m + ")";
        if (m.contains("HTTP 404")) return T.s("err_404");
        if (e instanceof java.net.UnknownHostException) return T.s("err_net");
        if (e instanceof java.net.SocketTimeoutException) return T.s("err_timeout");
        if (m.contains("ENOSPC") || m.contains("No space")) return T.s("err_space");
        return m;
    }

    private Seg claim() {
        synchronized (it) {
            for (Seg s : it.segs) {
                if (!s.owned && !s.finished()) { s.owned = true; return s; }
            }
            if (!it.resumable) return null;
            Seg big = null;
            int idx = -1;
            for (int i = 0; i < it.segs.size(); i++) {
                Seg s = it.segs.get(i);
                if (s.owned && !s.finished() && (big == null || s.remaining() > big.remaining())) { big = s; idx = i; }
            }
            if (big != null && big.end != Long.MAX_VALUE && big.remaining() > 2 * MIN_SPLIT) {
                long mid = big.pos + big.remaining() / 2;
                Seg n = new Seg();
                n.start = mid; n.pos = mid; n.end = big.end;
                big.end = mid - 1;
                n.owned = true;
                it.segs.add(idx + 1, n);
                return n;
            }
            return null;
        }
    }

    private void worker() {
        Seg s;
        while (!stop && (s = claim()) != null) {
            download(s);
            synchronized (it) { s.owned = false; }
            if (!s.finished() && !stop) break;   // এই ভাগটা বারবার ব্যর্থ হলো; অন্য কানেকশন পরে চেষ্টা করবে
        }
    }

    private void download(Seg s) {
        int tries = 0;
        byte[] buf = new byte[BUF];
        while (!stop && !s.finished()) {
            HttpURLConnection c = null;
            try {
                s.state = T.s("st_connecting");
                if (!it.resumable && s.pos > 0) {
                    synchronized (it) { it.done -= (s.pos - s.start); s.pos = s.start; }
                }
                String range = null;
                if (it.resumable) range = "bytes=" + s.pos + "-" + (s.end == Long.MAX_VALUE ? "" : String.valueOf(s.end));
                c = connect(liveUrl != null ? liveUrl : it.url, it.ua, it.referer, it.cookies, range);
                synchronized (open) { open.add(c); }
                int code = c.getResponseCode();
                if (it.resumable) {
                    if (code != 206) throw new IOException("HTTP " + code + " (range)");
                } else if (code != 200 && code != 206) {
                    throw new IOException("HTTP " + code);
                }
                InputStream in = c.getInputStream();
                try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                    s.state = T.s("st_receiving");
                    while (!stop) {
                        int want;
                        synchronized (it) {
                            long rem = s.end - s.pos + 1;
                            if (rem <= 0) break;
                            want = (int) Math.min(BUF, rem);
                        }
                        int n = in.read(buf, 0, want);
                        if (n < 0) {
                            if (s.end == Long.MAX_VALUE) {
                                synchronized (it) { s.end = s.pos - 1; it.total = s.pos; }
                                break;
                            }
                            throw new IOException("connection closed early");
                        }
                        if (n == 0) continue;
                        throttle.take(it.limit, n);
                        raf.seek(s.pos);
                        raf.write(buf, 0, n);
                        synchronized (it) { s.pos += n; it.done += n; }
                        tries = 0;
                    }
                }
            } catch (Exception e) {
                if (stop) break;
                tries++;
                lastError = friendly(e);
                if (tries > MAX_TRIES) { s.state = T.s("st_failed"); return; }
                s.state = T.f("st_retry", tries);
                try { Thread.sleep(Math.min(8000, 1000L << (tries - 1))); } catch (InterruptedException ignored) { }
                liveUrl = it.url;   // মেয়াদি লিংক বদলে থাকলে মূল লিংক থেকে নতুন করে নেয়
            } finally {
                if (c != null) {
                    synchronized (open) { open.remove(c); }
                    c.disconnect();
                }
            }
        }
        s.speed = 0;
        s.state = s.finished() ? T.s("st_done") : (stop ? T.s("st_paused") : s.state);
    }

    /** স্পিড লিমিট: সব কানেকশন মিলে সেকেন্ডে limit বাইটের বেশি নামবে না */
    static class Throttle {
        long winStart, bytes;
        synchronized void take(long limit, int n) {
            if (limit <= 0) { winStart = 0; return; }
            long now = System.nanoTime();
            if (winStart == 0 || now - winStart > 2_000_000_000L) { winStart = now; bytes = 0; }
            bytes += n;
            long allowedNs = bytes * 1_000_000_000L / limit;
            long ahead = allowedNs - (now - winStart);
            if (ahead > 0) {
                try { Thread.sleep(ahead / 1_000_000L, (int) (ahead % 1_000_000L)); } catch (InterruptedException ignored) { }
            }
        }
    }
}
