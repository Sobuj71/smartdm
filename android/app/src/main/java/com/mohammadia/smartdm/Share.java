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
        while (sessions.size() > 6) sessions.remove(sessions.size() - 1);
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

    static String deviceName() {
        String n = Build.MODEL == null ? "Phone" : Build.MODEL;
        return n.length() > 40 ? n.substring(0, 40) : n;
    }

    // ---------- নেওয়া ----------

    static synchronized void start(Context c, String withCode) throws IOException {
        if (server != null) return;
        Context app = c.getApplicationContext();
        code = withCode == null ? newCode() : PcLink.norm(withCode);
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
        Log.i("SmartDM", "SHARE receiving on " + PORT);
    }

    static synchronized void stop() {
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        if (finder != null) finder.close();
        server = null;
        finder = null;
        closed = false;
    }

    /** আগে তালিকা পাঠানো এক দফার সব ফাইল এসে গেলে নেওয়া বন্ধ হয়, যাতে সংযোগ ঝুলে না থাকে */
    private static synchronized void closeIfDone(String batch) {
        Session s = incomingSession(batch);
        if (server == null || s == null || !s.offered || s.count(2) != s.files.size()) return;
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
                reply(out, 200, new JSONObject().put("ok", true).put("app", "SmartDM").put("pc", deviceName()).put("kind", "phone").put("files", true).toString());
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
                offered(new JSONObject(new String(body, StandardCharsets.UTF_8)));
                reply(out, 200, "{\"ok\":true}");
            } else if (first[0].equals("POST") && first[1].startsWith("/file?")) {
                long size = Long.parseLong(h.containsKey("content-length") ? h.get("content-length") : "-1");
                if (size < 0) { reply(out, 411, "{\"ok\":false}"); return; }
                Uri u = Uri.parse("http://x" + first[1]);
                String raw = u.getEncodedQuery(), name = "file";
                for (String kv : raw.split("&")) if (kv.startsWith("name=")) name = URLDecoder.decode(kv.substring(5), "UTF-8");
                int at = -1;
                try { at = Integer.parseInt(u.getQueryParameter("i")); } catch (Exception ignored) { }
                boolean ok = take(app, in, Store.clean(name), size, u.getQueryParameter("batch"), at);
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

    private static boolean take(Context app, InputStream in, String name, long size, String batch, int at) {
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
        File tmp = new File(Store.tempDir(app), "share-" + System.nanoTime() + ".part");
        try {
            // আগে temp ফাইলে, তারপর Download-এ কপি: তাই দ্বিগুণ জায়গা লাগে
            if (tmp.getParentFile().getUsableSpace() < size * 2 + 50L * 1048576) throw new IOException("disk full");
            try (OutputStream o = new FileOutputStream(tmp)) {
                byte[] b = new byte[256 * 1024];
                while (x.done < size) {
                    int n = in.read(b, 0, (int) Math.min(b.length, size - x.done));
                    if (n < 0) throw new IOException("cut");
                    o.write(b, 0, n);
                    x.done += n;
                }
            }
            x.savedUri = Store.publish(app, tmp, name, null);
            listInDownloads(app, x);
            x.state = 2;
            s.touched = System.currentTimeMillis();
            Log.i("SmartDM", "SHARE got name=" + name + " size=" + size);
            return true;
        } catch (Exception e) {
            tmp.delete();
            x.state = 3;
            s.touched = System.currentTimeMillis();
            Log.w("SmartDM", "SHARE receive failed " + e);
            return false;
        }
    }

    /** নেওয়া ফাইল Downloads তালিকায় সম্পন্ন হিসেবে (লিংক নেই, তাই আবার নামানোর মেনু আসে না) */
    private static void listInDownloads(Context app, Xfer x) {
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
    static List<Peer> find() {
        LinkedHashMap<String, Peer> found = new LinkedHashMap<>();
        List<String> mine = addresses();
        try (DatagramSocket d = new DatagramSocket()) {
            d.setBroadcast(true);
            android.net.Network lan = PcLink.lan();
            if (lan != null) try { lan.bindSocket(d); } catch (IOException ignored) { }
            byte[] q = "SMARTDM?1".getBytes(StandardCharsets.UTF_8);
            ArrayList<InetAddress> to = new ArrayList<>();
            to.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast());
            for (InetAddress a : to) try { d.send(new DatagramPacket(q, q.length, a, FIND_PORT)); } catch (IOException ignored) { }
            long end = System.currentTimeMillis() + 1500;
            byte[] buf = new byte[256];
            while (System.currentTimeMillis() < end) {
                d.setSoTimeout((int) Math.max(1, end - System.currentTimeMillis()));
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                d.receive(p);
                String[] m = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\n");
                String ip = p.getAddress().getHostAddress();
                if (m.length < 4 || !m[0].equals("SMARTDM!1") || mine.contains(ip)) continue;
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

    /** সব বাছা ফাইল পাঠায়; ফল null হলে সব গেছে, নইলে ত্রুটির লেখা। আলাদা থ্রেডে ডাকতে হয়। */
    static String send(Context c, String addr, String pairCode, List<Xfer> files) {
        String hp = PcLink.hostPort(addr, String.valueOf(PORT)), k = PcLink.norm(pairCode);
        boolean viaLan;
        String peerName;
        try {
            HttpURLConnection h = PcLink.open(hp, "/hello", k, "GET");
            int st = h.getResponseCode();
            String body = PcLink.read(h);
            h.disconnect();
            if (st == 403) return T.s("sh_bad_code");
            if (st != 200) return PcLink.failText();
            JSONObject hello = new JSONObject(body);
            if (!hello.optBoolean("files")) return T.s("sh_old");
            if (hello.optBoolean("closed")) return T.s("sh_peer_closed");
            peerName = hello.optString("pc", "");
            viaLan = PcLink.lan() != null && reachable(hp, k);
        } catch (Exception e) {
            return PcLink.failText();
        }
        int failed = 0;
        for (Xfer x : files) { x.state = 0; x.done = 0; }
        Session s = new Session(false, newCode() + System.currentTimeMillis(), peerName);
        s.files.addAll(files);
        addSession(s);
        offer(hp, k, s, viaLan);
        int i = 0;
        for (Xfer x : files) {
            if (s.cancel) { x.state = 3; continue; }
            x.state = 1;
            x.state = upload(c, hp, k, s, i++, x, viaLan) ? 2 : 3;
            if (x.state == 3) failed++;
            Log.i("SmartDM", "SHARE sent name=" + x.name + " ok=" + (x.state == 2));
        }
        s.millis();
        return s.cancel ? T.s("sh_cancelled") : failed == 0 ? null : T.s("sh_some");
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
    private static void offer(String hp, String k, Session s, boolean viaLan) {
        try {
            org.json.JSONArray a = new org.json.JSONArray();
            for (Xfer x : s.files) a.put(new JSONObject().put("name", x.name).put("size", Math.max(0, x.size)));
            byte[] body = new JSONObject().put("batch", s.id).put("from", deviceName()).put("files", a).toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection h = post("http://" + hp + "/offer", k, viaLan);
            h.setReadTimeout(8000);
            h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = h.getOutputStream()) { o.write(body); }
            h.getResponseCode();
            h.disconnect();
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE offer failed " + e);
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

    private static boolean upload(Context c, String hp, String k, Session s, int index, Xfer x, boolean viaLan) {
        File tmp = null;
        try {
            if (x.size < 0) {
                tmp = new File(Store.tempDir(c), "send-" + System.nanoTime() + ".part");
                try (InputStream in = c.getContentResolver().openInputStream(x.uri); OutputStream o = new FileOutputStream(tmp)) { Store.copy(in, o); }
                x.size = tmp.length();
            }
            HttpURLConnection h = post("http://" + hp + "/file?name=" + URLEncoder.encode(x.name, "UTF-8") + "&batch=" + URLEncoder.encode(s.id, "UTF-8") + "&i=" + index, k, viaLan);
            s.current = h;
            h.setRequestProperty("Content-Type", "application/octet-stream");
            h.setFixedLengthStreamingMode(x.size);
            File src = tmp != null ? tmp : x.file;
            try (InputStream in = src != null ? new FileInputStream(src) : c.getContentResolver().openInputStream(x.uri);
                 OutputStream o = h.getOutputStream()) {
                byte[] b = new byte[256 * 1024];
                int n;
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
