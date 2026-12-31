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
        String savedUri;
        Uri uri;      // পাঠানোর ফাইল
        File file;
        Xfer(String name, long size) { this.name = name; this.size = size; }
    }

    static final class Peer {
        final String addr, name, kind;
        Peer(String addr, String name, String kind) { this.addr = addr; this.name = name; this.kind = kind; }
    }

    static final CopyOnWriteArrayList<Xfer> incoming = new CopyOnWriteArrayList<>();
    static final ArrayList<Xfer> picked = new ArrayList<>();   // শুধু UI থ্রেডে বদলায়
    static volatile boolean sending;
    static String code = "";

    private static ServerSocket server;
    private static DatagramSocket finder;
    private static final HashMap<String, long[]> bad = new HashMap<>();   // ভুল কোড: {শুরুর সময়, কতবার}

    static boolean receiving() { return server != null; }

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
            synchronized (bad) {
                long[] b = bad.get(ip);
                if (b != null && System.currentTimeMillis() - b[0] < 60000 && b[1] > 10) { reply(out, 429, "{\"ok\":false}"); return; }
                if (!code.equals(PcLink.norm(h.get("x-smartdm-code")))) {
                    if (b == null || System.currentTimeMillis() - b[0] >= 60000) bad.put(ip, b = new long[]{System.currentTimeMillis(), 0});
                    b[1]++;
                    reply(out, 403, "{\"ok\":false,\"error\":\"wrong code\"}");
                    return;
                }
            }
            if (first[0].equals("GET") && first[1].equals("/hello")) {
                reply(out, 200, new JSONObject().put("ok", true).put("app", "SmartDM").put("pc", deviceName()).put("kind", "phone").put("files", true).toString());
            } else if (first[0].equals("POST") && first[1].startsWith("/file?name=")) {
                long size = Long.parseLong(h.containsKey("content-length") ? h.get("content-length") : "-1");
                if (size < 0) { reply(out, 411, "{\"ok\":false}"); return; }
                String name = Store.clean(URLDecoder.decode(first[1].substring("/file?name=".length()), "UTF-8"));
                reply(out, take(app, in, name, size) ? 200 : 500, "{\"ok\":true}");
            } else {
                reply(out, 404, "{\"ok\":false}");
            }
        } catch (Exception e) {
            Log.w("SmartDM", "SHARE serve " + e);
        }
    }

    private static boolean take(Context app, InputStream in, String name, long size) {
        Xfer x = new Xfer(name, size);
        x.state = 1;
        incoming.add(0, x);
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
            Log.i("SmartDM", "SHARE got name=" + name + " size=" + size);
            return true;
        } catch (Exception e) {
            tmp.delete();
            x.state = 3;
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
        try {
            HttpURLConnection h = PcLink.open(hp, "/hello", k, "GET");
            int st = h.getResponseCode();
            String body = PcLink.read(h);
            h.disconnect();
            if (st == 403) return T.s("sh_bad_code");
            if (st != 200) return PcLink.failText();
            if (!new JSONObject(body).optBoolean("files")) return T.s("sh_old");
            viaLan = PcLink.lan() != null && reachable(hp, k);
        } catch (Exception e) {
            return PcLink.failText();
        }
        int failed = 0;
        for (Xfer x : files) { x.state = 0; x.done = 0; }
        for (Xfer x : files) {
            x.state = 1;
            x.state = upload(c, hp, k, x, viaLan) ? 2 : 3;
            if (x.state == 3) failed++;
            Log.i("SmartDM", "SHARE sent name=" + x.name + " ok=" + (x.state == 2));
        }
        return failed == 0 ? null : T.s("sh_some");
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

    private static boolean upload(Context c, String hp, String k, Xfer x, boolean viaLan) {
        File tmp = null;
        try {
            if (x.size < 0) {
                tmp = new File(Store.tempDir(c), "send-" + System.nanoTime() + ".part");
                try (InputStream in = c.getContentResolver().openInputStream(x.uri); OutputStream o = new FileOutputStream(tmp)) { Store.copy(in, o); }
                x.size = tmp.length();
            }
            URL u = new URL("http://" + hp + "/file?name=" + URLEncoder.encode(x.name, "UTF-8"));
            HttpURLConnection h = (HttpURLConnection) (viaLan ? PcLink.lan().openConnection(u) : u.openConnection());
            h.setConnectTimeout(5000);
            h.setReadTimeout(180000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("X-SmartDM-Code", k);
            h.setRequestProperty("Content-Type", "application/octet-stream");
            h.setFixedLengthStreamingMode(x.size);
            File src = tmp != null ? tmp : x.file;
            try (InputStream in = src != null ? new FileInputStream(src) : c.getContentResolver().openInputStream(x.uri);
                 OutputStream o = h.getOutputStream()) {
                byte[] b = new byte[256 * 1024];
                int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); x.done += n; }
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
