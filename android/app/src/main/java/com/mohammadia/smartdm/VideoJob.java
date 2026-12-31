package com.mohammadia.smartdm;

import android.content.Context;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import kotlin.Unit;

/**
 * Facebook, Instagram, TikTok, YouTube-এর মতো সাইটের ভিডিও yt-dlp দিয়ে নামায়।
 * শুধু পাবলিক পোস্ট; লগইন বা DRM পার হওয়ার চেষ্টা করে না।
 */
public class VideoJob implements Hub.Job {
    static final Pattern SPEED = Pattern.compile("at\\s+~?\\s*([\\d.]+)\\s*([KMG]i?B)/s");
    static final Pattern TOTAL = Pattern.compile("of\\s+~?\\s*([\\d.]+)\\s*([KMG]i?B)");
    static final Pattern FRAG = Pattern.compile("\\(frag\\s+(\\d+)/(\\d+)\\)");

    final Item it;
    final Context ctx;
    volatile boolean stop, cancel;
    Thread t;

    public VideoJob(Context c, Item it) { this.ctx = c.getApplicationContext(); this.it = it; }

    String pid() { return "smartdm-" + it.id; }

    @Override public void start() {
        stop = false; cancel = false;
        t = new Thread(this::run, "yt-" + it.id);
        t.start();
    }

    @Override public void pause() { stop = true; try { YoutubeDL.getInstance().destroyProcessById(pid()); } catch (Exception ignored) { } }
    @Override public void cancel() { cancel = true; pause(); }
    @Override public boolean alive() { return t != null && t.isAlive(); }

    /** মানের বাছাই থেকে yt-dlp-এর -f লেখা বানায় */
    public static String formatFor(String q) {
        q = base(q);
        if (q == null || q.isEmpty() || "best".equals(q)) return "bv*+ba/b";
        if ("audio".equals(q)) return "ba[ext=m4a]/ba/b";
        if ("mp3".equals(q)) return "ba/b";
        if (q.matches("\\d+")) return "bv*[height<=" + q + "]+ba/b[height<=" + q + "]/b";
        return q;
    }

    /** format-এ মান আর বাড়তি চাওয়া একসাথে থাকে, যেমন "720|subs" (ডাটাবেস না বদলাতে) */
    static String base(String f) { if (f == null) return null; int i = f.indexOf('|'); return i < 0 ? f : f.substring(0, i); }
    static boolean wantsSubs(String f) { return f != null && f.contains("|subs"); }
    static final Pattern SUB_LANGS = Pattern.compile("\\|subs=([A-Za-z0-9,-]+)");
    static final Pattern AUDIO_LANG = Pattern.compile("\\|alang=([A-Za-z0-9-]+)");

    /** বাছাই করা সাবটাইটেলের ভাষা; বাছা না থাকলে বাংলা আর ইংরেজি */
    static String subLangs(String f) {
        Matcher m = f == null ? null : SUB_LANGS.matcher(f);
        return m != null && m.find() ? m.group(1) : "bn.*,en.*,-live_chat";
    }

    /** বাছাই করা ভাষার অডিও আগে চাওয়া, না পেলে আগের নিয়ম */
    static String withAudioLang(String format, String spec) {
        Matcher m = spec == null ? null : AUDIO_LANG.matcher(spec);
        if (m == null || !m.find()) return format;
        String lang = "[language=" + m.group(1) + "]";
        int slash = format.indexOf('/');
        String first = slash < 0 ? format : format.substring(0, slash);
        String pick = first.startsWith("ba") ? "ba" + lang : first.contains("+ba") ? first.replace("+ba", "+ba" + lang) : "b" + lang;
        return pick + "/" + format;
    }

    private void run() {
        it.status = Item.CONNECTING;
        it.stateText = T.s("st_preparing");
        it.error = null;
        Seg seg;
        synchronized (it) {
            if (it.segs.isEmpty()) { Seg s = new Seg(); s.start = 0; s.end = Long.MAX_VALUE; it.segs.add(s); }
            seg = it.segs.get(0);
        }
        try {
            if (!Hub.waitYt(120_000)) throw new Exception(Hub.ytError != null ? Hub.ytError : T.s("err_yt_init"));
            if (it.tempPath == null) it.tempPath = new File(Store.tempDir(ctx), "yt_" + it.id).getAbsolutePath();
            File dir = new File(it.tempPath);
            dir.mkdirs();

            boolean mp3 = "mp3".equals(base(it.format));
            boolean audio = mp3 || "audio".equals(base(it.format));
            boolean subs = wantsSubs(it.format) && !audio;
            YoutubeDLRequest r = request(audio, mp3, subs, dir);
            it.status = Item.RUNNING;
            it.stateText = T.s("st_receiving");
            seg.owned = true;
            seg.state = T.s("st_receiving");
            it.resumable = true;

            try {
                YoutubeDL.getInstance().execute(r, pid(), (Float progress, Long eta, String line) -> {
                    onLine(seg, progress == null ? 0f : progress, line == null ? "" : line);
                    return Unit.INSTANCE;
                });
            } catch (Throwable first) {
                // সাবটাইটেলে সমস্যা হলে (যেমন বেশি অনুরোধ) শুধু ভিডিওটা নামানো
                if (!subs || stop || Hub.netFail(withError(first))) throw first;
                android.util.Log.i("SmartDM", "subs failed, retry without: " + first.getMessage());
                YoutubeDL.getInstance().execute(request(audio, mp3, false, dir), pid(), (Float progress, Long eta, String line) -> {
                    onLine(seg, progress == null ? 0f : progress, line == null ? "" : line);
                    return Unit.INSTANCE;
                });
            }
            if (stop) { stopped(); return; }
            finish(dir, seg);
        } catch (Throwable e) {
            if (stop) { stopped(); return; }
            it.status = Item.ERROR;
            it.error = friendly(e);
            it.stateText = it.error;
            it.speed = 0;
            seg.owned = false;
            seg.state = T.s("st_failed");
            Hub.save(it);
            Hub.onFailed(it);
        }
    }

    private Item withError(Throwable e) { it.error = friendly(e); return it; }

    private YoutubeDLRequest request(boolean audio, boolean mp3, boolean subs, File dir) {
            YoutubeDLRequest r = new YoutubeDLRequest(it.url);
            r.addOption("-f", withAudioLang(formatFor(it.format), it.format));
            if (mp3) { r.addOption("-x"); r.addOption("--audio-format", "mp3"); r.addOption("--audio-quality", "0"); }
            if (subs) {   // বাংলা আর ইংরেজি সাবটাইটেল, ভিডিওর পাশে আলাদা .srt
                r.addOption("--write-subs");
                r.addOption("--write-auto-subs");
                r.addOption("--sub-langs", subLangs(it.format));
                r.addOption("--convert-subs", "srt");
            }
            r.addOption("-o", dir.getAbsolutePath() + "/%(title).80B [%(id)s].%(ext)s");
            r.addOption("--no-playlist");
            r.addOption("--no-mtime");
            r.addOption("--newline");
            if (!audio) r.addOption("--merge-output-format", "mp4");
            r.addOption("-N", String.valueOf(Math.max(1, Math.min(16, it.conns))));
            r.addOption("--retries", "10");
            r.addOption("--fragment-retries", "10");
            // কোনো টুকরা না এলে yt-dlp নিজে থেকে সেটা বাদ দিয়ে ছোট ভিডিও বানায়; তার বদলে থামুক, পরে সেখান থেকেই আবার ধরবে
            r.addOption("--abort-on-unavailable-fragments");
            if (it.limit > 0) r.addOption("-r", String.valueOf(it.limit));
            if (it.referer != null && !it.referer.isEmpty()) r.addOption("--referer", it.referer);
            VideoX.apply(r, it, mp3, audio, dir);   // লগইন, গানের কভার, অংশ কাটা (VideoX.java)
            return r;
    }

    private void finish(File dir, Seg seg) throws Exception {
            File out = newest(dir);
            if (out == null) throw new Exception(T.s("err_no_output"));
            it.status = Item.SAVING;
            it.stateText = T.s("st_saving");
            it.speed = 0;
            it.name = Store.clean(out.getName());
            it.total = out.length();
            it.done = it.total;
            synchronized (it) { seg.end = Math.max(0, it.total - 1); seg.pos = it.total; seg.owned = false; seg.state = T.s("st_done"); }
            it.mime = Store.mimeOf(it.name, null);
            it.finalUri = Store.publish(ctx, out, it);
            File[] subsFiles = dir.listFiles();   // সাবটাইটেল ফাইলও একই ফোল্ডারে
            if (subsFiles != null) for (File f : subsFiles) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (f.isFile() && (n.endsWith(".srt") || n.endsWith(".vtt"))) {
                    try {
                        String type = n.endsWith(".srt") ? "application/x-subrip" : "text/vtt";
                        if (it.saveDir != null && !it.saveDir.isEmpty()) SaveDir.write(ctx, it.saveDir, f, Store.clean(f.getName()), type);
                        else Store.publish(ctx, f, Store.clean(f.getName()), type);
                    } catch (Exception ignored) { }
                }
            }
            Store.rm(dir);
            it.status = Item.DONE;
            it.finished = System.currentTimeMillis();
            it.stateText = T.s("st_done");
            Hub.save(it);
            Hub.onFinished(it);
    }

    private void stopped() {
        it.speed = 0;
        synchronized (it) { for (Seg s : it.segs) { s.owned = false; s.speed = 0; } }
        if (cancel) { Store.deleteTemp(it); return; }
        it.status = Item.PAUSED;
        it.stateText = T.s("st_paused");
        Hub.save(it);
    }

    private void onLine(Seg seg, float progress, String line) {
        if (line.contains("[download] Destination:")) {
            String n = line.substring(line.indexOf(':') + 1).trim();
            int slash = n.lastIndexOf('/');
            if (slash >= 0) n = n.substring(slash + 1);
            if (!n.isEmpty() && (it.name == null || it.name.isEmpty() || it.name.startsWith("http"))) it.name = n;
        }
        Matcher m = TOTAL.matcher(line);
        long total = -1;
        if (m.find()) total = bytes(m.group(1), m.group(2));
        Matcher sp = SPEED.matcher(line);
        if (sp.find()) it.speed = bytes(sp.group(1), sp.group(2));
        if (total > 0) {
            it.total = total;
            long d = (long) (total * Math.max(0f, Math.min(100f, progress)) / 100f);
            synchronized (it) {
                it.done = d;
                seg.end = total - 1;
                seg.pos = d;
                seg.speed = it.speed;
            }
        }
        Matcher fr = FRAG.matcher(line);
        if (fr.find()) seg.state = T.s("st_receiving") + " (" + fr.group(1) + "/" + fr.group(2) + ")";
        if (line.contains("[Merger]") || line.contains("[ExtractAudio]") || line.contains("[FixupM3u8]")) {
            it.stateText = T.s("st_merging");
            seg.state = T.s("st_merging");
        }
    }

    static long bytes(String num, String unit) {
        double v;
        try { v = Double.parseDouble(num); } catch (NumberFormatException e) { return -1; }
        String u = unit.toUpperCase(Locale.ROOT);
        double mul = u.startsWith("K") ? 1024 : u.startsWith("M") ? 1024 * 1024 : u.startsWith("G") ? 1024.0 * 1024 * 1024 : 1;
        return (long) (v * mul);
    }

    static File newest(File dir) {
        File[] fs = dir.listFiles();
        File best = null;
        if (fs == null) return null;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;   // লগইনের অস্থায়ী ফাইল
            if (!f.isFile() || n.endsWith(".part") || n.endsWith(".ytdl") || n.contains(".part-Frag") || n.endsWith(".temp")) continue;
            if (n.matches(".*\\.f\\d+\\.[A-Za-z0-9]+$")) continue;   // আলাদা ভিডিও/অডিও টুকরা, মেশানোর আগের
            String ln = n.toLowerCase(Locale.ROOT);
            if (ln.endsWith(".srt") || ln.endsWith(".vtt")) continue;   // সাবটাইটেল
            if (best == null || f.length() > best.length()) best = f;
        }
        return best;
    }

    static String friendly(Throwable e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        String low = m.toLowerCase(Locale.ROOT);
        if (low.contains("ip address is blocked") || low.contains("not a bot") || low.contains("rate-limit") || low.contains("too many requests") || low.contains("http error 429")) return T.s("err_blocked");
        if (low.contains("unable to continue")) return T.s("err_frag");
        if (low.contains("login") || low.contains("log in") || low.contains("private") || low.contains("cookies")) return T.s(PrefsX.useLogin() ? "err_private_login" : "err_private");
        if (low.contains("unsupported url")) return T.s("err_unsupported");
        if (low.contains("unable to download webpage") || low.contains("network") || low.contains("resolve")) return T.s("err_net");
        if (low.contains("http error 404")) return T.s("err_404");
        String[] lines = m.trim().split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            if (lines[i].contains("ERROR")) return lines[i].replace("ERROR:", "").trim();
        }
        return lines[lines.length - 1];
    }
}
