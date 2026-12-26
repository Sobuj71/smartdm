package com.mohammadia.smartdm;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * টরেন্ট ও ম্যাগনেট: aria2c (GPL-2.0, https://aria2.github.io) আলাদা প্রোগ্রাম হিসেবে চলে।
 * নামা শেষ হলে আর শেয়ার (seed) করা হয় না।
 */
public class TorrentJob implements Hub.Job {
    static final Pattern STAT = Pattern.compile("\\[#\\w+ ([\\d.]+)([KMGT]i)?B/([\\d.]+)([KMGT]i)?B.*?\\]");
    static final Pattern DL = Pattern.compile(" DL:([\\d.]+)([KMGT]i)?B");
    static final Pattern CN = Pattern.compile(" CN:(\\d+)");

    final Item it;
    final Context ctx;
    volatile boolean stop, cancel;
    volatile Process proc;
    Thread t;

    TorrentJob(Context c, Item it) { this.ctx = c.getApplicationContext(); this.it = it; }

    static boolean isTorrent(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);
        return u.startsWith("magnet:?") || u.matches("(?s).*\\.torrent([?#].*)?$");
    }

    static final String MIME = "application/x-bittorrent";

    static String magnetName(String url) {
        Matcher m = Pattern.compile("[?&]dn=([^&]+)").matcher(url);
        if (!m.find()) return "";
        try { return java.net.URLDecoder.decode(m.group(1), "UTF-8"); } catch (Exception e) { return ""; }
    }

    private static final Pattern SD = Pattern.compile(" SD:(\\d+)");

    @Override public void start() {
        stop = false; cancel = false;
        t = new Thread(this::run, "bt-" + it.id);
        t.start();
    }

    @Override public void pause() { stop = true; Process p = proc; if (p != null) p.destroy(); }
    @Override public void cancel() { cancel = true; pause(); }
    @Override public boolean alive() { return t != null && t.isAlive(); }

    static long bytes(String num, String unit) {
        double v;
        try { v = Double.parseDouble(num); } catch (NumberFormatException e) { return 0; }
        if (unit != null) {
            char k = unit.charAt(0);
            v *= k == 'K' ? 1024.0 : k == 'M' ? 1048576.0 : k == 'G' ? 1073741824.0 : 1099511627776.0;
        }
        return (long) v;
    }

    private void run() {
        final boolean ftp = Links.isFtp(it.url);
        it.status = Item.CONNECTING;
        it.stateText = T.s(ftp ? "st_connecting" : "gd_peers");
        it.error = null;
        try {
            if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
            com.yausername.aria2c.Aria2c.getInstance().init(ctx);
            if (it.tempPath == null) it.tempPath = new File(Store.tempDir(ctx), "bt_" + it.id).getAbsolutePath();
            File dir = new File(it.tempPath);
            dir.mkdirs();

            List<String> a = new ArrayList<>();
            a.add("--no-conf=true");
            a.add("--dir=" + dir.getAbsolutePath());
            a.add("--seed-time=0");
            a.add("--summary-interval=1");
            a.add("--console-log-level=warn");
            a.add("--enable-color=false");
            a.add("--file-allocation=none");
            a.add("--auto-save-interval=5");
            a.add("--continue=true");
            a.add("--follow-torrent=mem");
            a.add("--enable-dht=true");
            a.add("--dht-file-path=" + new File(ctx.getFilesDir(), "dht.dat").getAbsolutePath());
            a.add("--bt-max-peers=55");                  // বেশি কানেকশন হলে বাকি ডাউনলোড আর ব্রাউজিং ধীর হয়
            a.add("--bt-request-peer-speed-limit=500K");
            a.add("--max-overall-upload-limit=100K");     // সীমা ছাড়া আপলোড চললে পুরো লাইন আটকে যায়
            a.add("--async-dns=false");
            String entry = ftp ? null : DhtEntry.find(4000);
            if (ftp) { a.add("--split=8"); a.add("--min-split-size=1M"); }
            if (entry != null) a.add("--dht-entry-point=" + entry);
            a.add("--max-connection-per-server=8");
            a.add("--download-result=hide");
            if (Native.cert(ctx).exists()) a.add("--ca-certificate=" + Native.cert(ctx).getAbsolutePath());
            if (it.limit > 0) a.add("--max-overall-download-limit=" + it.limit);
            if (it.cookies != null && !it.cookies.isEmpty() && it.cookies.indexOf('\n') < 0) a.add("--header=Cookie: " + it.cookies);
            if (it.referer != null && !it.referer.isEmpty()) a.add("--referer=" + it.referer);
            a.add("--");
            a.add(it.url);

            if (stop) { stopped(); return; }
            proc = Native.start(ctx, "libaria2c.so", a, dir);
            if (stop) proc.destroy();
            String err = null;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (stop) break;
                    Matcher m = STAT.matcher(line);
                    if (m.find()) {
                        long done = bytes(m.group(1), m.group(2)), total = bytes(m.group(3), m.group(4));
                        Matcher d = DL.matcher(line), c = CN.matcher(line);
                        it.status = Item.RUNNING;
                        it.speed = d.find() ? bytes(d.group(1), d.group(2)) : 0;
                        int cn = c.find() ? Integer.parseInt(c.group(1)) : 0;
                        it.active = cn;
                        Matcher sd = SD.matcher(line);
                        int seeds = sd.find() ? Integer.parseInt(sd.group(1)) : 0;
                        it.stateText = ftp ? T.f("gd_ftp_state", cn) : total > 0 && it.speed > 0 ? T.f("gd_bt_state", cn, seeds) : T.s("gd_peers");
                        if (total > 0) { it.total = total; it.done = done; it.resumable = true; }
                        continue;
                    }
                    if (line.startsWith("FILE: ") && !line.contains("[METADATA]")) {
                        String path = line.substring(6).replaceAll(" \\(\\d+more\\)$", "");
                        String base = dir.getAbsolutePath() + "/";
                        if (path.startsWith(base)) {
                            String rel = path.substring(base.length());
                            int slash = rel.indexOf('/');
                            if (!rel.endsWith(".torrent")) it.name = Store.clean(slash > 0 ? rel.substring(0, slash) : rel);
                        }
                    } else if (line.contains("Exception:") || line.contains("[ERROR]")) {
                        err = line.replaceAll("^.*?(Exception: (\\[[^\\]]*\\] )?|\\[ERROR\\] )", "").trim();
                        android.util.Log.w("SmartDM", "aria2: " + line);
                    }
                }
            }
            int code = proc.waitFor();
            if (stop) { stopped(); return; }
            if (code != 0) throw new Exception(T.s(ftp ? "gd_ftp_failed" : "gd_bt_failed") + (err != null ? ": " + err : " (" + code + ")"));
            finish(dir);
        } catch (Throwable e) {
            if (stop) { stopped(); return; }
            it.status = Item.ERROR;
            it.error = e.getMessage() == null ? e.toString() : e.getMessage();
            it.stateText = it.error;
            it.speed = 0;
            Hub.save(it);
            Hub.onFailed(it);
        }
    }

    private static void collect(File f, List<File> out) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) collect(k, out);
        } else if (!f.getName().endsWith(".aria2") && !f.getName().endsWith(".torrent")) out.add(f);
    }

    private void finish(File dir) throws Exception {
        List<File> files = new ArrayList<>();
        collect(dir, files);
        if (files.isEmpty()) throw new Exception(T.s("err_no_output"));
        it.status = Item.SAVING;
        it.stateText = T.s("st_saving");
        it.speed = 0;
        long total = 0, biggest = -1;
        String uri = null, mime = null, name = it.name;
        StringBuilder others = new StringBuilder();
        for (File f : files) {
            long len = f.length();
            total += len;
            Item one = new Item();
            one.name = Store.clean(f.getName());
            one.saveDir = it.saveDir;
            String u = Store.publish(ctx, f, one);
            others.append(u).append('\n');
            if (len > biggest) { biggest = len; uri = u; mime = Store.mimeOf(one.name, null); if (files.size() == 1) name = one.name; }
        }
        it.finalUri = uri;
        it.mime = mime;
        if (name != null && !name.isEmpty()) it.name = name;
        if (files.size() > 1) it.format = "uris:" + others;   // মুছলে সব ফাইলই যেন মোছা যায়
        it.total = total;
        it.done = total;
        Store.rm(dir);
        it.status = Item.DONE;
        it.finished = System.currentTimeMillis();
        it.stateText = T.s("st_done");
        Hub.save(it);
        Hub.onFinished(it);
    }

    private void stopped() {
        it.speed = 0;
        if (cancel) { Store.deleteTemp(it); return; }
        it.status = Item.PAUSED;
        it.stateText = T.s("st_paused");
        Hub.save(it);
    }
}
