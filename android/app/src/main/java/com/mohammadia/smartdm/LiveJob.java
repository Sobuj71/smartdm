package com.mohammadia.smartdm;

import android.content.Context;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoFormat;
import com.yausername.youtubedl_android.mapper.VideoInfo;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** লাইভ স্ট্রিম রেকর্ড: ffmpeg চলতে থাকা স্ট্রিম .ts ফাইলে ধরে; "রেকর্ড থামান" চাপলে MP4 হয়ে সেভ হয়। */
public class LiveJob implements Hub.Job {
    static final Pattern TIME = Pattern.compile("^out_time_us=(\\d+)");

    final Item it;
    final Context ctx;
    volatile boolean stop, cancel;
    volatile Process proc;
    Thread t;

    LiveJob(Context c, Item it) { this.ctx = c.getApplicationContext(); this.it = it; }

    static boolean isM3u8(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).matches("https?://[^?#]*\\.m3u8([?#].*)?");
    }

    /** .m3u8-এ শেষের চিহ্ন না থাকলে স্ট্রিমটা এখনও চলছে (নেটওয়ার্কের কাজ, আলাদা থ্রেডে ডাকতে হবে) */
    static boolean isLivePlaylist(String url, String referer, String cookies) {
        try {
            String text = read(url, referer, cookies);
            if (!text.startsWith("#EXTM3U")) return false;
            if (text.contains("#EXT-X-STREAM-INF")) {
                for (String l : text.split("\r?\n")) {
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    text = read(new URL(new URL(url), l).toString(), referer, cookies);
                    break;
                }
            }
            return text.contains("#EXTINF") && !text.contains("#EXT-X-ENDLIST") && !text.contains("#EXT-X-PLAYLIST-TYPE:VOD");
        } catch (Exception e) { return false; }
    }

    private static String read(String url, String referer, String cookies) throws Exception {
        HttpURLConnection c = Engine.connect(url, null, referer, cookies, null);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            StringBuilder b = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null && b.length() < 2_000_000) b.append(l).append('\n');
            return b.toString();
        } finally { c.disconnect(); }
    }

    @Override public void start() {
        stop = false; cancel = false;
        t = new Thread(this::run, "live-" + it.id);
        t.start();
    }

    /** থামানো মানে রেকর্ড শেষ করে সেভ করা; ffmpeg-কে 'q' পাঠালে ফাইল গুছিয়ে বন্ধ হয় */
    @Override public void pause() {
        stop = true;
        Process p = proc;
        if (p == null) return;
        try { OutputStream o = p.getOutputStream(); o.write('q'); o.write('\n'); o.flush(); } catch (Exception e) { p.destroy(); }
        new Thread(() -> {
            try { Thread.sleep(8000); p.exitValue(); }
            catch (IllegalThreadStateException still) { p.destroy(); }
            catch (InterruptedException ignored) { }
        }).start();
    }

    @Override public void cancel() { cancel = true; pause(); Process p = proc; if (p != null) p.destroy(); }
    @Override public boolean alive() { return t != null && t.isAlive(); }

    /** ভিডিও আর অডিও আলাদা হলে দুটো ঠিকানা */
    private List<String[]> inputs() throws Exception {
        List<String[]> out = new ArrayList<>();
        if (isM3u8(it.url)) { out.add(new String[]{it.url, headers(null)}); return out; }
        if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
        YoutubeDLRequest r = new YoutubeDLRequest(it.url);
        r.addOption("--no-playlist");
        r.addOption("-f", VideoJob.formatFor(it.format) + "/b");
        if (it.referer != null && !it.referer.isEmpty()) r.addOption("--referer", it.referer);
        VideoX.infoCookies(r, it.url);
        VideoInfo vi = YoutubeDL.getInstance().getInfo(r);
        if (vi.getRequestedFormats() != null) for (VideoFormat f : vi.getRequestedFormats()) if (f.getUrl() != null) out.add(new String[]{f.getUrl(), headers(f.getHttpHeaders() != null ? f.getHttpHeaders() : vi.getHttpHeaders())});
        if (out.isEmpty() && vi.getUrl() != null) out.add(new String[]{vi.getUrl(), headers(vi.getHttpHeaders())});
        if (out.isEmpty()) throw new Exception(T.s("gd_no_live"));
        return out;
    }

    private String headers(Map<String, String> h) {
        StringBuilder b = new StringBuilder();
        if (h != null) for (Map.Entry<String, String> e : h.entrySet()) b.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        else b.append("User-Agent: ").append(it.ua != null && !it.ua.isEmpty() ? it.ua : Engine.UA).append("\r\n");
        if (it.referer != null && !it.referer.isEmpty() && (h == null || !h.containsKey("Referer"))) b.append("Referer: ").append(it.referer).append("\r\n");
        if (it.cookies != null && !it.cookies.isEmpty() && (h == null || !h.containsKey("Cookie"))) b.append("Cookie: ").append(it.cookies).append("\r\n");
        return b.toString();
    }

    private void run() {
        it.status = Item.CONNECTING;
        it.stateText = T.s("st_preparing");
        it.error = null;
        File ts = null;
        try {
            // অ্যাপ হঠাৎ বন্ধ হয়ে থাকলে আগে ধরা অংশটাই সেভ করা, নতুন করে রেকর্ড নয়
            if (it.tempPath != null && new File(it.tempPath).length() > 0) { finish(new File(it.tempPath)); return; }
            ts = new File(Store.tempDir(ctx), "live_" + it.id + ".ts");
            it.tempPath = ts.getAbsolutePath();
            List<String[]> in = inputs();
            if (stop) { stopped(); return; }

            List<String> a = new ArrayList<>();
            for (String s : new String[]{"-hide_banner", "-loglevel", "error", "-nostats", "-progress", "pipe:1", "-y"}) a.add(s);
            for (String[] i : in) {
                for (String s : new String[]{"-reconnect", "1", "-reconnect_streamed", "1", "-reconnect_delay_max", "30", "-rw_timeout", "30000000", "-headers", i[1], "-i", i[0]}) a.add(s);
            }
            if (in.size() > 1) for (String s : new String[]{"-map", "0:v:0?", "-map", "1:a:0?"}) a.add(s);
            for (String s : new String[]{"-c", "copy", "-f", "mpegts", ts.getAbsolutePath()}) a.add(s);

            Hub.save(it);
            proc = Native.start(ctx, "libffmpeg.so", a, null);
            if (stop) pause();
            String last = "";
            long mark = 0, size = 0;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    Matcher m = TIME.matcher(line);
                    if (m.find()) {
                        it.status = Item.RUNNING;
                        it.stateText = T.f("gd_recording", Fmt.dur((int) (Long.parseLong(m.group(1)) / 1_000_000L)));
                        long now = System.currentTimeMillis(), len = ts.length();
                        if (now - mark >= 900) {
                            it.speed = mark == 0 ? 0 : Math.max(0, (len - size) * 1000 / (now - mark));
                            size = len; mark = now; it.done = len;
                        }
                    } else if (!line.contains("=")) { last = line; android.util.Log.i("SmartDM", "ffmpeg: " + line); }
                }
            }
            int code = proc.waitFor();
            if (cancel) { stopped(); return; }
            if (ts.length() == 0) {
                if (stop) { stopped(); return; }
                throw new Exception(last.isEmpty() ? T.s("gd_no_live") + " (" + code + ")" : last);
            }
            finish(ts);
        } catch (Throwable e) {
            if (stop) { stopped(); return; }
            if (ts != null && ts.length() == 0) { ts.delete(); it.tempPath = null; }
            it.status = Item.ERROR;
            it.error = VideoJob.friendly(e);
            it.stateText = it.error;
            it.speed = 0;
            Hub.save(it);
            Hub.onFailed(it);
        }
    }

    private void finish(File ts) throws Exception {
        it.status = Item.SAVING;
        it.stateText = T.s("st_saving");
        it.speed = 0;
        if (!Hub.waitYt(120_000)) throw new Exception(T.s("err_yt_init"));
        File mp4 = new File(ts.getParentFile(), ts.getName() + ".mp4");
        List<String> a = new ArrayList<>();
        for (String s : new String[]{"-hide_banner", "-loglevel", "error", "-y", "-i", ts.getAbsolutePath(), "-map", "0:v?", "-map", "0:a?", "-c", "copy", "-bsf:a", "aac_adtstoasc", "-movflags", "+faststart", mp4.getAbsolutePath()}) a.add(s);
        Process p = Native.start(ctx, "libffmpeg.so", a, null);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"))) { while (r.readLine() != null) { } }
        boolean ok = p.waitFor() == 0 && mp4.length() > 0;
        File out = ok ? mp4 : ts;
        if (ok) ts.delete(); else mp4.delete();
        String base = it.name == null || it.name.isEmpty() || it.name.startsWith("http") ? "live" : it.name.replaceAll("(?i)\\.(mp4|ts|m3u8)$", "").replaceAll(" \\[(লাইভ|live) [^\\]]*\\]$", "").replaceAll(" \\d{4}-\\d{2}-\\d{2} \\d{2}[:_]\\d{2}$", "");
        it.name = Store.clean(base + " [" + (T.bn ? "লাইভ " : "live ") + new SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(new Date()) + "]" + (ok ? ".mp4" : ".ts"));
        it.total = out.length();
        it.done = it.total;
        it.mime = ok ? "video/mp4" : "video/mp2t";
        it.finalUri = Store.publish(ctx, out, it);
        it.tempPath = null;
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
