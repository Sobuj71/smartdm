package com.mohammadia.smartdm;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * পাঠান / নিন: একই Wi-Fi বা হটস্পটের ফোন আর পিসির মধ্যে ফাইল। ইন্টারনেট লাগে না।
 * নেওয়ার দিকে ছোট সার্ভার (পোর্ট 6801) আর খোঁজার উত্তর (UDP 6803); পিসির src/phone.js-এর সঙ্গে একই নিয়ম।
 * জোড়া দেওয়ার কোড ছাড়া কিছু নেওয়া হয় না।
 */
final class Share {
    static final int PORT = 6801, FIND_PORT = 6803;
    private static final String ALPHA = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    /** একটা ফাইলের অবস্থা: 0 অপেক্ষায়, 1 চলছে, 2 হয়েছে, 3 হয়নি */
    static final class Xfer {
        String name;
        long size;
        volatile long done;
        volatile int state;
        volatile String savedUri;
        Uri uri;      // পাঠানোর ফাইল
        File file;
        Xfer(String name, long size) { this.name = name; this.size = size; }
        /** একই ফাইল আরেকটা যন্ত্রে পাঠাতে আলাদা অগ্রগতি */
        Xfer copy() { Xfer x = new Xfer(name, size); x.uri = uri; x.file = file; return x; }
    }

    /** একবারে পাঠানো বা নেওয়া ফাইলগুলো: অগ্রগতি, গতি আর বাকি সময়ের হিসাব */
    static final class Session {
        final boolean in;
        final String id;
        volatile String peer;
        final CopyOnWriteArrayList<Xfer> files = new CopyOnWriteArrayList<>();
        long startedAt, endedAt;
        volatile long touched = System.currentTimeMillis();
        volatile boolean cancel;
        boolean offered;   // প্রেরক আগে পুরো তালিকা দিয়েছে
        volatile HttpURLConnection current;
        private final java.util.ArrayDeque<long[]> samples = new java.util.ArrayDeque<>();
        Session(boolean in, String id, String peer) {
            this.in = in;
            this.id = id;
            this.peer = peer;
            startedAt = System.currentTimeMillis();
        }

        long total() { long t = 0; for (Xfer x : files) t += Math.max(0, x.size); return t; }
        long done() { long t = 0; for (Xfer x : files) t += x.state == 2 ? Math.max(0, x.size) : x.done; return t; }
        int count(int state) { int n = 0; for (Xfer x : files) if (x.state == state) n++; return n; }
        /** প্রেরক মাঝপথে থেমে গেলে বাকিগুলো চিরকাল "অপেক্ষায়" না থাকে */
        void expire() {
            if (in && count(1) == 0 && count(0) > 0 && System.currentTimeMillis() - touched > 20000)
                for (Xfer x : files) if (x.state == 0) x.state = 3;
        }
        boolean finished() { return endedAt > 0 || (!files.isEmpty() && count(0) == 0 && count(1) == 0); }
        float frac() { long t = total(); return t > 0 ? Math.min(1f, done() / (float) t) : finished() ? 1f : 0f; }

        /** শেষ ৩ সেকেন্ডের গড় গতি (বাইট/সেকেন্ড); UI থ্রেড থেকে ডাকা হয় */
        long speed() {
            long now = System.currentTimeMillis(), d = done();
            samples.add(new long[]{now, d});
            while (samples.size() > 2 && now - samples.peekFirst()[0] > 3000) samples.pollFirst();
            long[] a = samples.peekFirst();
            return now - a[0] >= 300 ? Math.max(0, (d - a[1]) * 1000 / (now - a[0])) : 0;
        }

        /** শেষ হলে মোট সময় ধরে রাখা */
        long millis() {
            if (finished() && endedAt == 0) endedAt = System.currentTimeMillis();
            return (endedAt > 0 ? endedAt : System.currentTimeMillis()) - startedAt;
        }
    }

    static final CopyOnWriteArrayList<Session> sessions = new CopyOnWriteArrayList<>();   // নতুনটা আগে

    private static void addSession(Session s) {
        sessions.add(0, s);
        while (sessions.size() > 12) sessions.remove(sessions.size() - 1);
    }

    private static Session incomingSession(String id) {
        if (id != null) for (Session s : sessions) if (s.in && id.equals(s.id)) return s;
        return null;
    }

    static final class Peer {
        final String addr, name, kind;
        Peer(String addr, String name, String kind) { this.addr = addr; this.name = name; this.kind = kind; }
    }

    static final ArrayList<Xfer> picked = new ArrayList<>();   // শুধু UI থ্রেডে বদলায়
    static volatile boolean sending;
    static String code = "";

    private static ServerSocket server;
    private static DatagramSocket finder;
    private static final HashMap<String, long[]> bad = new HashMap<>();   // ভুল কোড: {শুরুর সময়, কতবার}

    static boolean receiving() { return server != null; }
    /** এক দফা ফাইল এসে যাওয়ায় সংযোগ নিজে বন্ধ হয়েছে */
    static volatile boolean closed;

    static String newCode() {
        SecureRandom r = new SecureRandom();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 8; i++) s.append(ALPHA.charAt(r.nextInt(ALPHA.length())));
        return s.toString();
    }

    /** মডেলের নামের সাথে এই ফোনের নিজের চারটা অক্ষর: একই মডেলের কয়েকটা ফোন যেন তালিকায় মিশে না যায় */
    static String deviceName() {
        String n = Build.MODEL == null ? "Phone" : Build.MODEL;
        return (n.length() > 35 ? n.substring(0, 35) : n) + "-" + Prefs.installId().substring(0, 4).toUpperCase(Locale.ROOT);
    }

    /** "নিন"-এর কোড একই থাকে, যাতে আগের যন্ত্র আবার কোড না চেয়ে পাঠাতে পারে; বদলানো যায় */
    static String savedCode() {
        String c = PrefsX.sp().getString("share_code", "");
        if (c.length() != 8) PrefsX.sp().edit().putString("share_code", c = newCode()).apply();
        return c;
    }

    static void changeCode() {
        PrefsX.sp().edit().putString("share_code", code = newCode()).apply();
    }

    /** কেটে যাওয়া ফাইলের অংশ সাত দিন রাখা */
    private static void sweepParts(Context c) {
        File[] l = Store.tempDir(c).listFiles();
        if (l == null) return;
        for (File f : l) if (f.getName().startsWith("share-") && System.currentTimeMillis() - f.lastModified() > 7L * 86400000) f.delete();
    }

    // ---------- নেওয়া ----------

    static synchronized void start(Context c, String withCode) throws IOException {
        if (server != null) return;
        Context app = c.getApplicationContext();
        code = withCode == null ? savedCode() : PcLink.norm(withCode);
        sweepParts(app);
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(PORT));
        server = s;
        closed = false;
        new Thread(() -> {
            while (!s.isClosed()) {
                try {
                    Socket k = s.accept();
                    new Thread(() -> serve(app, k), "share-conn").start();
                } catch (IOException e) {
                    if (!s.isClosed()) Log.w("SmartDM", "SHARE accept " + e);
                }
            }
        }, "share-server").start();
        try {
            DatagramSocket d = new DatagramSocket(null);
            d.setReuseAddress(true);
            d.bind(new InetSocketAddress(FIND_PORT));
            finder = d;
            new Thread(() -> {
                byte[] buf = new byte[64];
                while (!d.isClosed()) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        d.receive(p);
                        if (!"SMARTDM?1".equals(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8))) continue;
                        byte[] out = ("SMARTDM!1\n" + PORT + "\n" + deviceName() + "\nphone").getBytes(StandardCharsets.UTF_8);
                        d.send(new DatagramPacket(out, out.length, p.getSocketAddress()));
                    } catch (IOException ignored) { }
                }
            }, "share-find").start();
        } catch (IOException e) {
            Log.w("SmartDM", "SHARE find port busy " + e);
        }
        Keep.start(app);
        Log.i("SmartDM", "SHARE receiving on " + PORT);
    }

    // ---------- "নেব কিনা" ----------

    static final class Ask {
        final String key, from, first;
        final int count;
        final long size;
        private final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        private volatile boolean yes;
        Ask(String key, String from, int count, long size, String first) { this.key = key; this.from = from; this.count = count; this.size = size; this.first = first; }
    }

    static final CopyOnWriteArrayList<Ask> pending = new CopyOnWriteArrayList<>();
    private static final HashMap<String, Ask> asked = new HashMap<>();
    /** শুধু পরীক্ষায় (debug অ্যাপ): না জিজ্ঞেস করে নেওয়া */
    static volatile boolean autoTake;

    static void answer(Ask a, boolean yes) {
        if (!pending.remove(a)) return;
        a.yes = yes;
        a.latch.countDown();
    }

    /** একটা দফার জন্য একবার জিজ্ঞেস; ৬০ সেকেন্ডে উত্তর না পেলে "না" */
    private static boolean gate(Context app, String key, String from, int count, long size, String first) {
        if (autoTake) return true;
        Ask a;
        boolean fresh = false;
        synchronized (asked) {
            a = asked.get(key);
            if (a == null) {
                if (pending.size() >= 5) return false;
                asked.put(key, a = new Ask(key, from, count, size, first));
                pending.add(a);
                fresh = true;
            }
        }
        if (fresh) {
            Log.i("SmartDM", "SHARE asked files=" + count);
            Access.alert(app, T.f("sh_take_title", from), count + " × " + Fmt.size(size) + "  •  " + first);
        }
        try {
            if (!a.latch.await(60, java.util.concurrent.TimeUnit.SECONDS)) answer(a, false);
        } catch (InterruptedException e) {
            return false;
        }
        return a.yes;
    }

    static synchronized void stop() {
        for (Ask a : pending) answer(a, false);
        synchronized (asked) { asked.clear(); }
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        if (finder != null) finder.close();
        server = null;
        finder = null;
        closed = false;
    }

    /** আগে তালিকা পাঠানো এক দফার সব ফাইল এসে গেলে নেওয়া বন্ধ হয়, যাতে সংযোগ ঝুলে না থাকে */
    private static synchronized void closeIfDone(String batch) {
        Session s = incomingSession(batch);
        if (server == null || s == null || !pending.isEmpty() || !s.offered || s.count(2) != s.files.size()) return;
        for (Session o : sessions) if (o != s && o.in && o.offered && !o.finished()) return;   // আরেকজনের ফাইল তখনো আসছে
        stop();
        closed = true;
        Log.i("SmartDM", "SHARE closed after files=" + s.files.size());
    }

    private static synchronized void finishReceiving() {
        stop();
        closed = true;
        Log.i("SmartDM", "SHARE closed after linked transfer");
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int ch;
        while ((ch = in.read()) >= 0 && ch != '\n') {
            if (ch != '\r') sb.append((char) ch);
            if (sb.length() > 4000) throw new IOException("header too long");
        }
        return sb.toString();
    }

    private static void reply(OutputStream out, int status, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 " + status + " X\r\nContent-Type: application/json\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(b);
        out.flush();
    }

    private static void serve(Context app, Socket k) {
        try (Socket sock = k) {
            sock.setSoTimeout(60000);
            InputStream in = new BufferedInputStream(sock.getInputStream(), 65536);
            OutputStream out = sock.getOutputStream();
            String[] first = line(in).split(" ");
            HashMap<String, String> h = new HashMap<>();
            for (int i = 0; i < 40; i++) {
                String l = line(in);
                if (l.isEmpty()) break;
                int c = l.indexOf(':');
                if (c > 0) h.put(l.substring(0, c).trim().toLowerCase(Locale.ROOT), l.substring(c + 1).trim());
            }
            if (first.length < 2) return;
            String ip = sock.getInetAddress().getHostAddress();
            // যুক্ত পিসি: এই সংযোগের গোপন টোকেন, আর একই ঠিকানা থেকে
            Link.Pc pc = Link.on() ? Link.pc : null;
            boolean linked = pc != null && pc.token.equals(PcLink.norm(h.get("x-smartdm-code")))
                    && (ip.equals(pc.host()) || sock.getInetAddress().isLoopbackAddress());
            if (linked) pc.seen = System.currentTimeMillis();
            synchronized (bad) {
                long[] b = bad.get(ip);
                if (!linked && b != null && System.currentTimeMillis() - b[0] < 60000 && b[1] > 10) { reply(out, 429, "{\"ok\":false}"); return; }
                if (!linked && !code.equals(PcLink.norm(h.get("x-smartdm-code")))) {
                    if (b == null || System.currentTimeMillis() - b[0] >= 60000) bad.put(ip, b = new long[]{System.currentTimeMillis(), 0});
                    b[1]++;
                    reply(out, 403, "{\"ok\":false,\"error\":\"wrong code\"}");
                    return;
                }
            }
            if (first[0].equals("GET") && first[1].equals("/hello")) {
                reply(out, 200, new JSONObject().put("ok", true).put("app", "SmartDM").put("pc", deviceName()).put("kind", "phone").put("files", true).put("v", 2).put("text", true).toString());
            } else if (first[0].equals("GET") && first[1].startsWith("/have?")) {
                String key = Uri.parse("http://x" + first[1]).getQueryParameter("key");
                long n = validKey(key) ? partOf(app, key).length() : 0;
                reply(out, 200, new JSONObject().put("ok", true).put("size", n).toString());
            } else if (first[0].equals("POST") && first[1].equals("/text")) {
                long size = Long.parseLong(h.containsKey("content-length") ? h.get("content-length") : "-1");
                if (size < 0 || size > 70 * 1024) { reply(out, 413, "{\"ok\":false}"); return; }
                byte[] body = new byte[(int) size];
                new java.io.DataInputStream(in).readFully(body);
                JSONObject o = new JSONObject(new String(body, StandardCharsets.UTF_8));
                String text = o.optString("text", ""), from = o.optString("from", "");
                if (text.trim().isEmpty()) { reply(out, 400, "{\"ok\":false}"); return; }
                if (text.length() > 20000) text = text.substring(0, 20000);
                if (from.length() > 40) from = from.substring(0, 40);
                gotText(app, from, text);
                reply(out, 200, "{\"ok\":true}");
            } else if (linked && first[0].equals("POST") && first[1].equals("/bye")) {
                reply(out, 200, "{\"ok\":true}");
                Link.drop(pc);
                // পিসি থেকে ফাইল এসে থাকলে নেওয়াও বন্ধ, "আবার নিন" চাপা পর্যন্ত
                if (pc.got) finishReceiving();
            } else if (linked && first[0].equals("GET") && (first[1].startsWith("/list?") || first[1].startsWith("/thumb?") || first[1].startsWith("/get?"))) {
                browse(app, out, Uri.parse("http://x" + first[1]), pc);
            } else if (first[0].equals("POST") && first[1].equals("/offer")) {
                // পাঠানো শুরুর আগে পুরো তালিকা: যাতে এদিকে মোট কত আসবে আর কোনটা বাকি তা দেখানো যায়
                long size = Long.parseLong(h.containsKey("content-length") ? h.get("content-length") : "-1");
                if (size < 0 || size > 512 * 1024) { reply(out, 413, "{\"ok\":false}"); return; }
                byte[] body = new byte[(int) size];
                new java.io.DataInputStream(in).readFully(body);
                JSONObject o = new JSONObject(new String(body, StandardCharsets.UTF_8));
                org.json.JSONArray list = o.getJSONArray("files");
                long total = 0;
                for (int i = 0; i < list.length(); i++) total += Math.max(0, list.getJSONObject(i).optLong("size", 0));
                String from = o.optString("from", "");
                // ফাইল আসার আগে ব্যবহারকারীর "নেব"; যুক্ত পিসিকে আর জিজ্ঞেস করা হয় না
                if (!linked && !gate(app, ip + "|" + o.getString("batch"), from.isEmpty() ? ip : from, list.length(), total,
                        list.length() > 0 ? Store.clean(list.getJSONObject(0).optString("name", "file")) : "")) {
                    reply(out, 403, "{\"ok\":false,\"error\":\"declined\"}");
                    return;
                }
                offered(o);
                reply(out, 200, "{\"ok\":true}");
            } else if (first[0].equals("POST") && first[1].startsWith("/file?")) {
                long size = Long.parseLong(h.containsKey("content-length") ? h.get("content-length") : "-1");
                if (size < 0) { reply(out, 411, "{\"ok\":false}"); return; }
                Uri u = Uri.parse("http://x" + first[1]);
                String raw = u.getEncodedQuery(), name = "file", rel = "";
                for (String kv : raw.split("&")) {
                    if (kv.startsWith("name=")) name = URLDecoder.decode(kv.substring(5), "UTF-8");
                    if (kv.startsWith("rel=")) rel = URLDecoder.decode(kv.substring(4), "UTF-8");
                }
                // তালিকা ছাড়া আসা ফাইল (পুরনো ভার্সন): ফাইল ধরে জিজ্ঞেস
                String batch = u.getQueryParameter("batch");
                String askKey = ip + "|" + (batch == null ? "one:" + name : batch);
                if (!linked) {
                    boolean yes = gate(app, askKey, ip, 1, size, Store.clean(name));
                    if (batch == null) synchronized (asked) { asked.remove(askKey); }
                    if (!yes) { reply(out, 403, "{\"ok\":false,\"error\":\"declined\"}"); return; }
                }
                String key = u.getQueryParameter("key");
                if (!validKey(key)) key = null;
                long off = 0;
                try { if (key != null) off = Math.max(0, Long.parseLong(u.getQueryParameter("off"))); } catch (Exception ignored) { }
                if (key != null) {
                    synchronized (busy) { if (!busy.add(key)) { reply(out, 423, "{\"ok\":false}"); return; } }
                }
                int at = -1;
                try { at = Integer.parseInt(u.getQueryParameter("i")); } catch (Exception ignored) { }
                boolean ok;
                try {
                    if (off > 0 && partOf(app, key).length() != off) { reply(out, 409, "{\"ok\":false,\"error\":\"offset\"}"); return; }
                    ok = take(app, in, Store.clean(name), safeRel(rel), size + off, off, key, u.getQueryParameter("batch"), at);
                } finally {
                    if (key != null) synchronized (busy) { busy.remove(key); }
                }
                reply(out, ok ? 200 : 500, "{\"ok\":true}");
                // যুক্ত থাকলে কখন সব শেষ তা পিসি জানে; শেষ হলে সে-ই /bye পাঠায়
                if (ok && linked) pc.got = true;
                else if (ok && !Link.on()) closeIfDone(u.getQueryParameter("batch"));
            } else {
                reply(out, 404, "{\"ok\":false}");
            }
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE serve " + e);
        }
    }

    /** যুক্ত পিসির ফোন দেখা: তালিকা, ছোট ছবি, ফাইল। শুধু পড়া যায়। */
    private static void browse(Context app, OutputStream out, Uri u, Link.Pc pc) throws Exception {
        String kind = u.getQueryParameter("kind"), path = u.getPath();
        if (kind == null) { reply(out, 400, "{\"ok\":false}"); return; }
        if (!Media.allowed(app, kind)) { reply(out, 200, "{\"ok\":true,\"denied\":true,\"total\":0,\"items\":[]}"); return; }
        if ("/list".equals(path)) {
            int from = 0;
            try { from = Math.max(0, Integer.parseInt(u.getQueryParameter("offset"))); } catch (Exception ignored) { }
            List<Media.Entry> all = Media.list(app, kind);
            synchronized (listed) { listed.put(kind, all); }
            org.json.JSONArray a = new org.json.JSONArray();
            for (int i = from; i < all.size() && i < from + 120; i++) {
                Media.Entry e = all.get(i);
                a.put(new JSONObject().put("id", e.id).put("name", e.name).put("size", e.size));
            }
            reply(out, 200, new JSONObject().put("ok", true).put("total", all.size()).put("items", a).toString());
            return;
        }
        Media.Entry e = entry(app, kind, u.getQueryParameter("id"));
        if (e == null) { reply(out, 404, "{\"ok\":false}"); return; }
        if ("/thumb".equals(path)) {
            android.graphics.Bitmap b = Media.thumb(app, kind, e, 200);
            if (b == null) { reply(out, 404, "{\"ok\":false}"); return; }
            java.io.ByteArrayOutputStream jpg = new java.io.ByteArrayOutputStream();
            b.compress(Media.APPS.equals(kind) ? android.graphics.Bitmap.CompressFormat.PNG : android.graphics.Bitmap.CompressFormat.JPEG, 80, jpg);
            header(out, Media.APPS.equals(kind) ? "image/png" : "image/jpeg", jpg.size());
            jpg.writeTo(out);
            out.flush();
            return;
        }
        Media.Source src = Media.open(app, e);
        // ফোনের পর্দায় অগ্রগতি
        Session s = new Session(false, "pc-" + System.nanoTime(), pc.name);
        Xfer x = new Xfer(e.name, src.size);
        x.state = 1;
        s.files.add(x);
        addSession(s);
        try (InputStream in = src.in) {
            header(out, "application/octet-stream", src.size);
            byte[] b = new byte[256 * 1024];
            while (x.done < src.size) {
                int n = in.read(b, 0, (int) Math.min(b.length, src.size - x.done));
                if (n < 0 || Link.pc != pc) throw new IOException("cut");
                out.write(b, 0, n);
                x.done += n;
                pc.seen = System.currentTimeMillis();
            }
            out.flush();
            x.state = 2;
            Log.i("SmartDM", "SHARE pc took name=" + e.name + " size=" + src.size);
        } catch (IOException ex) {
            x.state = 3;
            throw ex;
        }
    }

    private static final HashMap<String, List<Media.Entry>> listed = new HashMap<>();

    /** প্রতিটা ছোট ছবির জন্য পুরো তালিকা আবার পড়তে না হয় */
    private static Media.Entry entry(Context app, String kind, String id) {
        if (id == null) return null;
        synchronized (listed) {
            List<Media.Entry> l = listed.get(kind);
            if (l != null) for (Media.Entry e : l) if (e.id.equals(id)) return e;
        }
        return Media.find(app, kind, id);
    }

    private static void header(OutputStream out, String type, long size) throws IOException {
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nContent-Length: " + size + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }

    private static void offered(JSONObject o) throws Exception {
        org.json.JSONArray a = o.getJSONArray("files");
        Session s = new Session(true, o.getString("batch"), o.optString("from", ""));
        for (int i = 0; i < a.length() && i < 2000; i++) {
            JSONObject f = a.getJSONObject(i);
            s.files.add(new Xfer(Store.clean(f.optString("name", "file")), Math.max(0, f.optLong("size", 0))));
        }
        if (s.files.isEmpty()) return;
        s.offered = true;
        addSession(s);
        Log.i("SmartDM", "SHARE offer files=" + s.files.size() + " total=" + s.total());
    }

    private static final java.util.HashSet<String> busy = new java.util.HashSet<>();

    private static boolean validKey(String k) { return k != null && k.matches("[a-f0-9]{16,40}"); }

    private static File partOf(Context c, String key) { return new File(Store.tempDir(c), "share-" + key + ".part"); }

    /** ফোল্ডারের ভেতরের পথ: প্রতিটা অংশ আলাদা করে নিরাপদ, ".." বাদ */
    static String safeRel(String rel) {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (String p : rel.split("[/\\\\]+")) {
            if (p.isEmpty() || p.equals(".") || p.equals("..") || n++ >= 12) continue;
            if (s.length() > 0) s.append('/');
            s.append(Store.clean(p));
        }
        return s.toString();
    }

    private static void gotText(Context app, String from, String text) {
        ShareLog.add(app, true, from, "", 0, "", text, true);
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Ui.toast(app, T.f("sh_msg_from", from)));
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new android.app.NotificationChannel("msg", T.s("sh_msg_channel"), android.app.NotificationManager.IMPORTANCE_DEFAULT));
            android.app.PendingIntent open = android.app.PendingIntent.getActivity(app, 7, new android.content.Intent(app, MainActivity.class).putExtra("tab", 5),
                    android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(1003, DownloadService.builder(app, "msg").setSmallIcon(R.drawable.ic_stat_smartdm)
                    .setContentTitle(T.f("sh_msg_from", from)).setContentText(text).setContentIntent(open).setAutoCancel(true).build());
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE message notify " + e);
        }
        Log.i("SmartDM", "SHARE message from=" + from + " length=" + text.length());
    }

    private static boolean take(Context app, InputStream in, String name, String rel, long size, long off, String key, String batch, int at) {
        Session s = incomingSession(batch);
        Xfer x;
        if (s != null && at >= 0 && at < s.files.size()) {
            x = s.files.get(at);
            x.name = name;
            x.size = size;
            x.done = 0;
        } else {   // পুরনো ভার্সনের প্রেরক: তালিকা আগে আসে না
            x = new Xfer(name, size);
            if (s == null) addSession(s = new Session(true, batch == null ? "one-" + System.nanoTime() : batch, ""));
            s.files.add(x);
        }
        s.endedAt = 0;
        s.touched = System.currentTimeMillis();
        x.state = 1;
        x.done = off;
        File tmp = key != null ? partOf(app, key) : new File(Store.tempDir(app), "share-" + System.nanoTime() + ".part");
        try {
            // আগে temp ফাইলে, তারপর Download-এ কপি: তাই দ্বিগুণ জায়গা লাগে
            if (tmp.getParentFile().getUsableSpace() < size * 2 - off + 50L * 1048576) throw new IOException("disk full");
            try (OutputStream o = new FileOutputStream(tmp, off > 0)) {
                byte[] b = new byte[256 * 1024];
                while (x.done < size) {
                    int n = in.read(b, 0, (int) Math.min(b.length, size - x.done));
                    if (n < 0) throw new IOException("cut");
                    o.write(b, 0, n);
                    x.done += n;
                }
            }
            x.savedUri = Store.publish(app, tmp, name, null, rel);
            listInDownloads(app, x);
            ShareLog.add(app, true, s == null ? "" : s.peer, rel.isEmpty() ? name : rel + "/" + name, size, x.savedUri, "", true);
            x.state = 2;
            s.touched = System.currentTimeMillis();
            Log.i("SmartDM", "SHARE got name=" + name + " size=" + size);
            return true;
        } catch (Exception e) {
            if (key == null) tmp.delete();   // key থাকলে অংশটা থাকে, পরে বাকিটা আসে
            x.state = 3;
            s.touched = System.currentTimeMillis();
            Log.w("SmartDM", "SHARE receive failed " + e);
            return false;
        }
    }

    /** নেওয়া ফাইল Downloads তালিকায় সম্পন্ন হিসেবে (লিংক নেই, তাই আবার নামানোর মেনু আসে না) */
    static void listInDownloads(Context app, Xfer x) {
        try {
            Item it = new Item();
            it.name = x.name;
            // একই নামের ফাইল আগে থাকলে Android নতুন নাম দেয়; তালিকায় সেই নামটাই
            if (x.savedUri.startsWith("content:")) {
                try (Cursor q = app.getContentResolver().query(Uri.parse(x.savedUri), new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (q != null && q.moveToFirst() && !q.isNull(0)) it.name = q.getString(0);
                }
            }
            it.mime = Store.mimeOf(it.name, null);
            it.total = x.size;
            it.done = x.size;
            it.status = Item.DONE;
            it.created = it.finished = System.currentTimeMillis();
            it.finalUri = x.savedUri;
            it.url = "";
            it.saveDir = "";
            it.notifyWhenDone = false;
            Hub.addDone(it);
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE list add failed " + e);
        }
    }

    /** এই ফোনের লোকাল ঠিকানা: Wi-Fi/হটস্পট আগে, মোবাইল ডেটা আর VPN বাদ */
    static List<String> addresses() {
        LinkedHashMap<String, Integer> found = new LinkedHashMap<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String id = n.getName().toLowerCase(Locale.ROOT);
                if (!n.isUp() || n.isLoopback() || id.startsWith("rmnet") || id.startsWith("ccmni") || id.startsWith("tun") || id.startsWith("ppp") || id.startsWith("dummy")) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLinkLocalAddress() || !a.isSiteLocalAddress()) continue;
                    found.put(a.getHostAddress(), id.startsWith("wlan") || id.startsWith("ap") || id.startsWith("swlan") ? 0 : 1);
                }
            }
        } catch (Exception ignored) { }
        ArrayList<String> out = new ArrayList<>(found.keySet());
        Collections.sort(out, (a, b) -> found.get(a) - found.get(b));
        return out.size() > 4 ? out.subList(0, 4) : out;
    }

    static String pairText() {
        return "smartdm://pc?a=" + String.join(",", addresses()) + "&p=" + PORT + "&t=" + code + "&n=" + Uri.encode(deviceName());
    }

    // ---------- পাঠানো ----------

    /** কাছের যেসব যন্ত্রে "নিন" চালু (দেড় সেকেন্ড) */
    static List<Peer> find() { return find("SMARTDM", FIND_PORT); }

    static List<Peer> find(String tag, int port) {
        LinkedHashMap<String, Peer> found = new LinkedHashMap<>();
        List<String> mine = addresses();
        try (DatagramSocket d = new DatagramSocket()) {
            d.setBroadcast(true);
            android.net.Network lan = PcLink.lan();
            if (lan != null) try { lan.bindSocket(d); } catch (IOException ignored) { }
            byte[] q = (tag + "?1").getBytes(StandardCharsets.UTF_8);
            ArrayList<InetAddress> to = new ArrayList<>();
            to.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast());
            for (InetAddress a : to) try { d.send(new DatagramPacket(q, q.length, a, port)); } catch (IOException ignored) { }
            long end = System.currentTimeMillis() + 1500;
            byte[] buf = new byte[256];
            while (System.currentTimeMillis() < end) {
                d.setSoTimeout((int) Math.max(1, end - System.currentTimeMillis()));
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                d.receive(p);
                String[] m = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\n");
                String ip = p.getAddress().getHostAddress();
                if (m.length < 4 || !m[0].equals(tag + "!1") || mine.contains(ip)) continue;
                String addr = ip + ":" + Integer.parseInt(m[1]);
                found.put(addr, new Peer(addr, m[2], m[3]));
            }
        } catch (Exception ignored) { }
        return new ArrayList<>(found.values());
    }

    /** ফাইল যোগ করা; আকার জানা না গেলে আগে temp-এ কপি */
    static Xfer item(Context c, Uri u, String fallbackName) {
        String name = fallbackName;
        long size = -1;
        try (Cursor q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (q != null && q.moveToFirst()) {
                if (!q.isNull(0)) name = q.getString(0);
                if (!q.isNull(1)) size = q.getLong(1);
            }
        } catch (Exception ignored) { }
        if (name == null || name.isEmpty()) name = u.getLastPathSegment() == null ? "file" : u.getLastPathSegment();
        try (android.content.res.AssetFileDescriptor f = c.getContentResolver().openAssetFileDescriptor(u, "r")) {
            if (f != null && f.getLength() >= 0) size = f.getLength();
        } catch (Exception ignored) { }
        Xfer x = new Xfer(name, size);
        x.uri = u;
        return x;
    }

    static Xfer item(File f, String name) {
        Xfer x = new Xfer(name, f.length());
        x.file = f;
        return x;
    }

    /** সব বাছা ফাইল একটা যন্ত্রে পাঠায়; ফল null হলে সব গেছে, নইলে ত্রুটির লেখা। আলাদা থ্রেডে ডাকতে হয়। */
    static String send(Context c, String addr, String pairCode, List<Xfer> files) {
        Target t = reach(addr, pairCode, null);
        if (t.error != null) return t.error;
        if (!t.hello.optBoolean("files")) return T.s("sh_old");
        if (t.hello.optBoolean("closed")) return T.s("sh_peer_closed");
        int v = t.hello.optInt("v", 1);
        String peerName = t.hello.optString("pc", "");
        for (Xfer x : files) { x.state = 0; x.done = 0; }
        Session s = new Session(false, newCode() + System.currentTimeMillis(), peerName);
        s.files.addAll(files);
        addSession(s);
        Keep.start(c);
        // অন্য যন্ত্রে "নেব" চাপা পর্যন্ত অপেক্ষা
        if (!offer(t.hp, t.code, s, t.viaLan)) {
            for (Xfer x : s.files) x.state = 3;
            s.millis();
            return T.s("sh_declined");
        }
        // ছোট ফাইল একসাথে চারটা (নতুন ভার্সনের কাছে), বড়গুলো একটা করে
        java.util.concurrent.ConcurrentLinkedQueue<Integer> small = new java.util.concurrent.ConcurrentLinkedQueue<>();
        ArrayList<Integer> big = new ArrayList<>();
        for (int i = 0; i < s.files.size(); i++) {
            long size = s.files.get(i).size;
            if (v >= 2 && size >= 0 && size < SMALL) small.add(i); else big.add(i);
        }
        Thread[] pool = new Thread[small.isEmpty() ? 0 : 4];
        for (int n = 0; n < pool.length; n++) {
            pool[n] = new Thread(() -> { for (Integer i = small.poll(); i != null; i = small.poll()) sendOne(c, t, s, i, v); }, "share-send-small");
            pool[n].start();
        }
        for (Thread th : pool) try { th.join(); } catch (InterruptedException ignored) { }
        for (int i : big) sendOne(c, t, s, i, v);
        s.millis();
        int failed = s.count(3);
        for (Xfer x : s.files) ShareLog.add(c, false, peerName, x.name, Math.max(0, x.size), x.uri == null ? "" : x.uri.toString(), "", x.state == 2);
        ShareLog.remember(peerName, t.hp, t.code);
        return s.cancel ? T.s("sh_cancelled") : failed == 0 ? null : T.s("sh_some");
    }

    private static final long SMALL = 4L * 1048576;

    private static void sendOne(Context c, Target t, Session s, int i, int v) {
        Xfer x = s.files.get(i);
        if (s.cancel) { x.state = 3; return; }
        x.state = 1;
        boolean ok = false;
        for (int attempt = 0; attempt < (v >= 2 ? 3 : 1) && !ok && !s.cancel; attempt++) {
            if (attempt > 0) try { Thread.sleep(2000L * attempt); } catch (InterruptedException ignored) { }
            ok = upload(c, t.hp, t.code, s, i, x, t.viaLan, v >= 2, attempt > 0);
        }
        x.state = ok ? 2 : 3;
        Log.i("SmartDM", "SHARE sent name=" + x.name + " ok=" + ok);
    }

    static final class Target {
        String hp, code, error;
        boolean viaLan;
        JSONObject hello;
    }

    /** যন্ত্রে পৌঁছানো; saved নাম থাকলে আর ঠিকানা বদলে গেলে আবার খোঁজা */
    private static Target reach(String addr, String pairCode, String saved) {
        Target t = new Target();
        t.hp = PcLink.hostPort(addr, String.valueOf(PORT));
        t.code = PcLink.norm(pairCode);
        try {
            HttpURLConnection h = PcLink.open(t.hp, "/hello", t.code, "GET");
            int st = h.getResponseCode();
            String body = PcLink.read(h);
            h.disconnect();
            if (st == 403) t.error = T.s("sh_bad_code");
            else if (st != 200) t.error = PcLink.failText();
            else {
                t.hello = new JSONObject(body);
                t.viaLan = PcLink.lan() != null && reachable(t.hp, t.code);
            }
        } catch (Exception e) {
            t.error = PcLink.failText();
        }
        return t;
    }

    /** আগের যন্ত্রে পাঠানোর আগে তার এখনকার ঠিকানা */
    static String addressOf(ShareLog.Dev d) {
        Target t = reach(d.addr, d.code, d.name);
        if (t.error != null) for (Peer p : find()) if (p.name.equals(d.name)) return p.addr;
        return d.addr;
    }

    /** ছোট লেখা পাঠানো; ফল null হলে গেছে */
    static String sendText(Context c, String addr, String pairCode, String text) {
        Target t = reach(addr, pairCode, null);
        if (t.error != null) return t.error;
        if (!t.hello.optBoolean("text")) return T.s("sh_old");
        String peer = t.hello.optString("pc", "");
        boolean ok = false;
        try {
            byte[] body = new JSONObject().put("from", deviceName()).put("text", text).toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection h = post("http://" + t.hp + "/text", t.code, t.viaLan);
            h.setReadTimeout(8000);
            h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = h.getOutputStream()) { o.write(body); }
            ok = h.getResponseCode() == 200;
            h.disconnect();
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE message failed " + e);
        }
        ShareLog.add(c, false, peer, "", 0, "", text, ok);
        if (ok) ShareLog.remember(peer, t.hp, t.code);
        return ok ? null : PcLink.failText();
    }

    /** কেটে গেলে আবার শুরু করার চিহ্ন: একই ফাইল হলে একই */
    private static String keyOf(Context c, Xfer x, long size) {
        String stamp = x.file != null ? x.file.getAbsolutePath() + x.file.lastModified() : String.valueOf(x.uri);
        if (x.file == null) try (Cursor q = c.getContentResolver().query(x.uri, null, null, null, null)) {
            if (q != null && q.moveToFirst()) for (String col : new String[]{"last_modified", "date_modified"}) {
                int at = q.getColumnIndex(col);
                if (at >= 0) stamp += q.getString(at);
            }
        } catch (Exception ignored) { }
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest((deviceName() + "\n" + x.name + "\n" + size + "\n" + stamp).getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 16; i++) s.append(String.format(Locale.US, "%02x", h[i] & 255));
            return s.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static long have(String hp, String k, String key, boolean viaLan) {
        try {
            URL u = new URL("http://" + hp + "/have?key=" + key);
            HttpURLConnection h = (HttpURLConnection) (viaLan ? PcLink.lan().openConnection(u) : u.openConnection());
            h.setConnectTimeout(5000);
            h.setReadTimeout(5000);
            h.setRequestProperty("X-SmartDM-Code", k);
            long n = new JSONObject(PcLink.read(h)).optLong("size", 0);
            h.disconnect();
            return Math.max(0, n);
        } catch (Exception e) {
            return 0;
        }
    }

    private static HttpURLConnection post(String url, String k, boolean viaLan) throws IOException {
        URL u = new URL(url);
        HttpURLConnection h = (HttpURLConnection) (viaLan ? PcLink.lan().openConnection(u) : u.openConnection());
        h.setConnectTimeout(5000);
        h.setReadTimeout(180000);
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("X-SmartDM-Code", k);
        return h;
    }

    /** অন্য যন্ত্রকে আগেই তালিকাটা জানানো; পুরনো ভার্সন না বুঝলেও ফাইল যায় */
    private static boolean offer(String hp, String k, Session s, boolean viaLan) {
        try {
            org.json.JSONArray a = new org.json.JSONArray();
            for (Xfer x : s.files) a.put(new JSONObject().put("name", x.name).put("size", Math.max(0, x.size)));
            byte[] body = new JSONObject().put("batch", s.id).put("from", deviceName()).put("files", a).toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection h = post("http://" + hp + "/offer", k, viaLan);
            h.setReadTimeout(75000);
            h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = h.getOutputStream()) { o.write(body); }
            int st = h.getResponseCode();
            h.disconnect();
            return st != 403;
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE offer failed " + e);
            return true;
        }
    }

    private static boolean reachable(String hp, String k) {
        try {
            HttpURLConnection h = (HttpURLConnection) PcLink.lan().openConnection(new URL("http://" + hp + "/hello"));
            h.setConnectTimeout(3500);
            h.setRequestProperty("X-SmartDM-Code", k);
            boolean ok = h.getResponseCode() == 200;
            h.disconnect();
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean upload(Context c, String hp, String k, Session s, int index, Xfer x, boolean viaLan, boolean smart, boolean again) {
        File tmp = null;
        try {
            if (x.size < 0) {
                tmp = new File(Store.tempDir(c), "send-" + System.nanoTime() + ".part");
                try (InputStream in = c.getContentResolver().openInputStream(x.uri); OutputStream o = new FileOutputStream(tmp)) { Store.copy(in, o); }
                x.size = tmp.length();
            }
            File src = tmp != null ? tmp : x.file;
            String key = smart ? keyOf(c, x, x.size) : null;
            long off = key != null && (again || x.size >= SMALL) ? Math.min(x.size, have(hp, k, key, viaLan)) : 0;
            x.done = 0;
            HttpURLConnection h = post("http://" + hp + "/file?name=" + URLEncoder.encode(x.name, "UTF-8") + "&batch=" + URLEncoder.encode(s.id, "UTF-8") + "&i=" + index
                    + (key == null ? "" : "&key=" + key + "&off=" + off), k, viaLan);
            s.current = h;
            h.setRequestProperty("Content-Type", "application/octet-stream");
            h.setFixedLengthStreamingMode(x.size - off);
            try (InputStream in = src != null ? new FileInputStream(src) : c.getContentResolver().openInputStream(x.uri);
                 OutputStream o = h.getOutputStream()) {
                byte[] b = new byte[256 * 1024];
                int n;
                // আগে পৌঁছানো অংশ বাদ
                while (x.done < off) {
                    long step = in.skip(off - x.done);
                    if (step <= 0) step = in.read(b, 0, (int) Math.min(b.length, off - x.done));
                    if (step <= 0) throw new IOException("short file");
                    x.done += step;
                }
                while ((n = in.read(b)) > 0) {
                    if (s.cancel) { h.disconnect(); return false; }
                    o.write(b, 0, n);
                    x.done += n;
                }
            }
            int st = h.getResponseCode();
            h.disconnect();
            return st == 200;
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE send failed " + e);
            return false;
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    private Share() { }
}
