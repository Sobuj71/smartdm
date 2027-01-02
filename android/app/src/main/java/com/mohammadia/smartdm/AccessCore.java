package com.mohammadia.smartdm;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * ডিভাইস অ্যাক্সেসের নিয়ম (পিসির src/access.js-এর সঙ্গে হুবহু মিল): অনুমতি, ৬ অঙ্কের নম্বর,
 * AES-256-GCM, আর শুধু বলে দেওয়া ফোল্ডারের ভেতরে ফাইল। Android-এর কিছু লাগে না, তাই কম্পিউটারেও পরীক্ষা হয়।
 */
final class AccessCore {
    static final int PORT = 6804, FIND_PORT = 6805, CHUNK = 1024 * 1024, MAX_LIST = 5000;
    private static final int MAX_BODY = CHUNK + 64 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    static final class Fail extends Exception {
        Fail(String why) { super(why); }
    }

    // ---------- সাধারণ ----------

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static String form(Object... kv) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) s.append('&');
            s.append(kv[i]).append('=').append(enc(String.valueOf(kv[i + 1])));
        }
        return s.toString();
    }

    static Map<String, String> unform(String s) {
        HashMap<String, String> m = new HashMap<>();
        for (String kv : s.split("&")) {
            int i = kv.indexOf('=');
            if (i > 0) m.put(kv.substring(0, i), dec(kv.substring(i + 1)));
        }
        return m;
    }

    private static String str(Map<String, String> m, String k) { String v = m.get(k); return v == null ? "" : v; }

    private static long num(Map<String, String> m, String k) {
        try { return Long.parseLong(str(m, k)); } catch (NumberFormatException e) { return 0; }
    }

    private static byte[] sha(byte[]... parts) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            for (byte[] p : parts) d.update(p);
            return d.digest();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    private static String randomHex(int n) { byte[] b = new byte[n]; RANDOM.nextBytes(b); return hex(b); }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static String sas(byte[] key) {
        long n = ByteBuffer.wrap(sha(bytes("sas"), key)).getInt() & 0xFFFFFFFFL;
        String s = String.valueOf(n % 1000000);
        return "000000".substring(s.length()) + s;
    }

    // ---------- পাসওয়ার্ডে ঢোকা (পিসির access.js-এর মতো) ----------

    static final int MIN_PASSWORD = 8, TRIES = 5;

    private static byte[] hmac(byte[] key, byte[]... parts) throws Exception {
        javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key, "HmacSHA256"));
        for (byte[] p : parts) m.update(p);
        return m.doFinal();
    }

    /** PBKDF2-HMAC-SHA256, ১৫০০০০ বার; Android 7-এও চলে */
    private static byte[] verifier(String password, byte[] salt) throws Exception {
        byte[] pw = bytes(password);
        javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(pw, "HmacSHA256"));
        m.update(salt);
        byte[] u = m.doFinal(new byte[]{0, 0, 0, 1}), out = u.clone();
        for (int i = 1; i < 150000; i++) {
            u = m.doFinal(u);
            for (int k = 0; k < 32; k++) out[k] ^= u[k];
        }
        return out;
    }

    private static String proof(byte[] v, String side, byte[] key) throws Exception { return hex(hmac(v, bytes(side), key)); }

    private static byte[] unhex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    // ---------- চাবি (P-256) ----------

    private static KeyPair pair() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static byte[] fixed(BigInteger n) {
        byte[] b = n.toByteArray(), out = new byte[32];
        int len = Math.min(32, b.length);
        System.arraycopy(b, b.length - len, out, 32 - len, len);
        return out;
    }

    private static byte[] raw(KeyPair k) {
        ECPoint p = ((ECPublicKey) k.getPublic()).getW();
        byte[] out = new byte[65];
        out[0] = 4;
        System.arraycopy(fixed(p.getAffineX()), 0, out, 1, 32);
        System.arraycopy(fixed(p.getAffineY()), 0, out, 33, 32);
        return out;
    }

    private static byte[] secret(KeyPair mine, byte[] theirs) throws Exception {
        if (theirs.length != 65 || theirs[0] != 4) throw new Fail("key");
        AlgorithmParameters a = AlgorithmParameters.getInstance("EC");
        a.init(new ECGenParameterSpec("secp256r1"));
        ECParameterSpec spec = a.getParameterSpec(ECParameterSpec.class);
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(theirs, 1, 33)), y = new BigInteger(1, Arrays.copyOfRange(theirs, 33, 65));
        BigInteger p = ((ECFieldFp) spec.getCurve().getField()).getP();
        // বিন্দুটা সত্যিই বক্ররেখায় আছে কিনা
        if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0
                || !y.multiply(y).mod(p).equals(x.multiply(x).add(spec.getCurve().getA()).multiply(x).add(spec.getCurve().getB()).mod(p))) throw new Fail("key");
        KeyAgreement k = KeyAgreement.getInstance("ECDH");
        k.init(mine.getPrivate());
        k.doPhase(KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), spec)), true);
        return k.generateSecret();
    }

    // ---------- বন্ধ খাম ----------

    static final class Msg {
        final Map<String, String> head;
        final byte[] data;
        Msg(Map<String, String> head, byte[] data) { this.head = head; this.data = data; }
    }

    private static byte[] seal(byte[] key, String aad, String head, byte[] data, int len) throws Exception {
        byte[] h = bytes(head), iv = new byte[12];
        RANDOM.nextBytes(iv);
        ByteBuffer plain = ByteBuffer.allocate(4 + h.length + len);
        plain.putInt(h.length).put(h);
        if (len > 0) plain.put(data, 0, len);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(bytes(aad));
        byte[] sealed = c.doFinal(plain.array());
        byte[] out = Arrays.copyOf(iv, 12 + sealed.length);
        System.arraycopy(sealed, 0, out, 12, sealed.length);
        return out;
    }

    private static Msg unseal(byte[] key, String aad, byte[] body) throws Exception {
        if (body.length < 32) throw new Fail("short");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, body, 0, 12));
        c.updateAAD(bytes(aad));
        byte[] p = c.doFinal(body, 12, body.length - 12);
        int n = ByteBuffer.wrap(p).getInt();
        if (n < 0 || n > p.length - 4) throw new Fail("short");
        return new Msg(unform(new String(p, 4, n, StandardCharsets.UTF_8)), Arrays.copyOfRange(p, 4 + n, p.length));
    }

    // ---------- ফাইল ----------

    static final class Root {
        final String id, name;
        final File dir;
        Root(String id, String name, File dir) { this.id = id; this.name = name; this.dir = dir; }
    }

    static final class Entry {
        final boolean dir;
        final long size;
        final String id, name;
        Entry(boolean dir, long size, String id, String name) { this.dir = dir; this.size = size; this.id = id; this.name = name; }
    }

    static String safeName(String n) {
        String s = n.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").replaceAll("^[. ]+", "").replaceAll("[. ]+$", "");
        if (s.length() > 150) {
            int dot = s.lastIndexOf('.');
            String e = dot > 0 && s.length() - dot <= 10 ? s.substring(dot) : "";
            s = s.substring(0, 150 - e.length()) + e;
        }
        return s.isEmpty() ? "file" : s;
    }

    /** আগের কোনো ফাইল না ঢেকে নতুন নাম */
    static File freeName(File dir, String name) {
        int dot = name.lastIndexOf('.');
        String b = dot > 0 ? name.substring(0, dot) : name, e = dot > 0 ? name.substring(dot) : "";
        File f = new File(dir, name);
        for (int i = 1; f.exists() || new File(f.getPath() + ".part").exists(); i++) f = new File(dir, b + " (" + i + ")" + e);
        return f;
    }

    static File resolve(List<Root> roots, String path) throws Exception {
        ArrayList<String> parts = new ArrayList<>();
        for (String p : path.split("/")) if (!p.isEmpty()) parts.add(p);
        if (parts.isEmpty()) throw new Fail("path");
        Root root = null;
        for (Root r : roots) if (r.id.equals(parts.get(0))) root = r;
        if (root == null) throw new Fail("path");
        File base = root.dir.getCanonicalFile(), f = base;
        for (int i = 1; i < parts.size(); i++) {
            String p = parts.get(i);
            if (p.startsWith(".") || p.indexOf('\\') >= 0 || p.indexOf('\0') >= 0) throw new Fail("path");
            f = new File(f, p);
        }
        File full = f.getCanonicalFile();
        String b = base.getPath().endsWith(File.separator) ? base.getPath() : base.getPath() + File.separator;
        if (!full.equals(base) && !full.getPath().startsWith(b)) throw new Fail("path");
        if (!full.exists()) throw new Fail("path");
        return full;
    }

    static List<Entry> listDir(List<Root> roots, String path) throws Exception {
        ArrayList<Entry> out = new ArrayList<>();
        if (path.isEmpty()) {
            for (Root r : roots) out.add(new Entry(true, 0, r.id, r.name));
            return out;
        }
        File[] l = resolve(roots, path).listFiles();
        if (l == null) throw new Fail("denied");
        for (File f : l) {
            if (f.getName().startsWith(".") || out.size() >= MAX_LIST) continue;
            out.add(new Entry(f.isDirectory(), f.isDirectory() ? 0 : f.length(), f.getName(), f.getName()));
        }
        Collections.sort(out, (a, b) -> a.dir != b.dir ? (a.dir ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        return out;
    }

    // ---------- ধরন অনুযায়ী দেখা (ছবি, ভিডিও, গান, অ্যাপ, ডকুমেন্ট) ----------

    static final String[] KINDS = {"photos", "videos", "music", "apps", "docs"};

    /** পথ "@ধরন" বা "@ধরন/id"; ফোনে Media, পিসিতে ফোল্ডার ঘেঁটে */
    interface Library {
        List<Entry> list(String kind) throws Exception;
        /** off থেকে সর্বোচ্চ CHUNK; size[0]-এ পুরো আকার */
        byte[] read(String kind, String id, long off, long[] size) throws Exception;
        /** ছোট ছবি (JPEG), না থাকলে ফাঁকা */
        byte[] thumb(String kind, String id) throws Exception;
    }

    private static String[] kindPath(Library l, String path) throws Fail {
        int at = path.indexOf('/');
        String kind = path.substring(1, at < 0 ? path.length() : at);
        if (l == null || !Arrays.asList(KINDS).contains(kind)) throw new Fail("path");
        return new String[]{kind, at < 0 ? "" : path.substring(at + 1)};
    }

    /** কপি-পেস্ট: শুধু লেখা */
    interface Clip {
        String get();
        void set(String text, String from);
    }
    static final int CLIP_MAX = 100000, AUDIO_RATE = 32000;

    static final class Frame {
        final byte[] data;
        final int w, h;
        Frame(byte[] data, int w, int h) { this.data = data; this.w = w; this.h = h; }
    }

    /** স্ক্রিন দেখা আর চালানো; চালু না থাকলে frame() null, input() false */
    interface Screen {
        Frame frame();
        /** 16 বিট স্টেরিও PCM; শব্দ নেওয়া না গেলে null */
        byte[] audio();
        boolean input(Map<String, String> cmd);
    }

    /** ফোনের ক্যামেরা; চালু না থাকলে null */
    interface Camera {
        Frame frame(boolean front);
    }

    /** নোটিফিকেশন, SMS, কল, অ্যাপ; চালু না থাকলে null (উত্তর JSON) */
    interface Phone {
        byte[] call(Map<String, String> cmd);
    }

    private static String cut(String s) { return s.length() > CLIP_MAX ? s.substring(0, CLIP_MAX) : s; }

    // ---------- যে যন্ত্রে ঢোকা হয় ----------

    private static final class Up {
        File part, dir;
        String name;
        long size, done;
        RandomAccessFile out;
    }

    static final class Session {
        final String id, name, kind, ip;
        private final byte[] key;
        private long seq;
        boolean pw;   // পাসওয়ার্ড দিয়ে ঢুকেছে
        private final HashMap<String, Up> ups = new HashMap<>();
        Session(String id, String name, String kind, String ip, byte[] key) { this.id = id; this.name = name; this.kind = kind; this.ip = ip; this.key = key; }
    }

    static final class Ask {
        final String id, name, kind, ip, sas;
        private final CountDownLatch latch = new CountDownLatch(1);
        Ask(String id, String name, String kind, String ip, String sas) { this.id = id; this.name = name; this.kind = kind; this.ip = ip; this.sas = sas; }
    }

    private static final class Pairing {
        String commit;
        KeyPair mine;
        byte[] key;
        volatile boolean accepted;
        String who, whoKind;
        final long t = System.currentTimeMillis();
        Ask ask;
    }

    static final class Host {
        private final List<Root> roots;
        private final String name, kind;
        private final Runnable changed;
        private final ConcurrentHashMap<String, Pairing> pairs = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();
        volatile Ask ask;
        volatile Library library;
        volatile Clip clip;
        volatile Screen screen;
        volatile Camera camera;
        volatile Phone phone;
        private volatile byte[] salt, secretV;
        private int wrong;
        private long lockedUntil;
        long lockMs = 10 * 60000;
        /** পাঁচবার ভুল পাসওয়ার্ডে আটকালে; আর সব অনুমতি বাতিল হলে */
        volatile Runnable onLocked, onRevoke;

        synchronized void setPassword(String p) throws Exception {
            wrong = 0;
            lockedUntil = 0;
            if (p == null || p.isEmpty()) { salt = secretV = null; return; }
            if (p.codePointCount(0, p.length()) < MIN_PASSWORD) throw new Fail("weak");
            byte[] s = unhex(randomHex(16));
            secretV = verifier(p, s);
            salt = s;
        }

        boolean hasPassword() { return salt != null; }

        /** পাসওয়ার্ড মুছে সব সংযোগ কাটা */
        void revokeAll(String keep) {
            salt = secretV = null;
            for (String id : new ArrayList<>(sessions.keySet())) if (!id.equals(keep)) end(id);
            Runnable r = onRevoke;
            if (r != null) r.run();
            changed.run();
        }
        private ServerSocket server;
        long askMs = 60000;

        Host(List<Root> roots, String name, String kind, Runnable changed) { this.roots = roots; this.name = name; this.kind = kind; this.changed = changed; }

        synchronized void start(ServerSocket bound) {
            server = bound;
            new Thread(() -> {
                while (!bound.isClosed()) {
                    try {
                        Socket k = bound.accept();
                        new Thread(() -> serve(k), "access-conn").start();
                    } catch (IOException ignored) { }
                }
            }, "access-server").start();
        }

        synchronized void stop() {
            if (ask != null) answer(ask.id, false);
            for (String id : new ArrayList<>(sessions.keySet())) end(id);
            pairs.clear();
            try { if (server != null) server.close(); } catch (IOException ignored) { }
            server = null;
        }

        void end(String id) {
            Session s = sessions.remove(id);
            if (s == null) return;
            synchronized (s) {
                for (Up u : s.ups.values()) {
                    try { u.out.close(); } catch (IOException ignored) { }
                    u.part.delete();
                }
                s.ups.clear();
            }
            changed.run();
        }

        synchronized void answer(String id, boolean yes) {
            Ask a = ask;
            if (a == null || !a.id.equals(id)) return;
            ask = null;
            Pairing p = pairs.get(id);
            if (p != null && yes) {
                p.accepted = true;
                sessions.put(id, new Session(id, a.name, a.kind, a.ip, p.key));
            }
            a.latch.countDown();
            changed.run();
        }

        private static String line(InputStream in) throws IOException {
            StringBuilder s = new StringBuilder();
            int c;
            while ((c = in.read()) >= 0 && c != '\n') {
                if (c != '\r') s.append((char) c);
                if (s.length() > 2000) throw new IOException("header too long");
            }
            return s.toString();
        }

        private static void say(OutputStream out, int status, byte[] body) throws IOException {
            out.write(("HTTP/1.1 " + status + " X\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
        }

        private static void say(OutputStream out, int status) throws IOException { say(out, status, new byte[0]); }

        private void serve(Socket k) {
            try (Socket sock = k) {
                sock.setSoTimeout(60000);
                InputStream in = new BufferedInputStream(sock.getInputStream(), 65536);
                OutputStream out = sock.getOutputStream();
                String[] first = line(in).split(" ");
                int length = 0;
                for (int i = 0; i < 40; i++) {
                    String l = line(in);
                    if (l.isEmpty()) break;
                    if (l.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) length = Integer.parseInt(l.substring(15).trim());
                }
                if (first.length < 2 || !first[0].equals("POST") || length < 0 || length > MAX_BODY) return;
                byte[] body = new byte[length];
                new DataInputStream(in).readFully(body);
                int q = first[1].indexOf('?');
                String path = q < 0 ? first[1] : first[1].substring(0, q);
                Map<String, String> query = unform(q < 0 ? "" : first[1].substring(q + 1));
                if (path.equals("/a/pair")) {
                    String commit = str(unform(new String(body, StandardCharsets.UTF_8)), "commit");
                    if (!commit.matches("[a-f0-9]{64}")) { say(out, 400); return; }
                    for (Map.Entry<String, Pairing> e : pairs.entrySet()) if (System.currentTimeMillis() - e.getValue().t > askMs * 2) pairs.remove(e.getKey());
                    if (pairs.size() >= 8) { say(out, 429); return; }
                    Pairing p = new Pairing();
                    p.commit = commit;
                    p.mine = pair();
                    String id = randomHex(16);
                    pairs.put(id, p);
                    byte[] now = salt;
                    String base = form("id", id, "pub", Base64.getEncoder().encodeToString(raw(p.mine)), "name", name, "kind", kind);
                    say(out, 200, bytes(now == null ? base : base + "&pw=" + hex(now)));
                } else if (path.equals("/a/reveal")) {
                    Map<String, String> m = unform(new String(body, StandardCharsets.UTF_8));
                    String id = str(m, "id");
                    Pairing p = pairs.get(id);
                    byte[] theirs = Base64.getDecoder().decode(str(m, "pub"));
                    synchronized (this) {
                        if (p == null || p.key != null || !hex(sha(theirs)).equals(p.commit)) { pairs.remove(id); say(out, 403); return; }
                        boolean auth = str(m, "auth").equals("1");
                        if (!auth && ask != null) { say(out, 423); return; }
                        p.key = sha(bytes("smartdm-access-1"), secret(p.mine, theirs), theirs, raw(p.mine));
                        String who = str(m, "name");
                        if (auth) {
                            p.who = who.length() > 40 ? who.substring(0, 40) : who;
                            p.whoKind = str(m, "kind").equals("phone") ? "phone" : "pc";
                            say(out, 200, bytes("ok=1"));
                            return;
                        }
                        p.ask = ask = new Ask(id, who.length() > 40 ? who.substring(0, 40) : who, str(m, "kind").equals("phone") ? "phone" : "pc", sock.getInetAddress().getHostAddress(), sas(p.key));
                    }
                    Ask a = p.ask;
                    say(out, 200, bytes("ok=1"));
                    changed.run();
                    new Thread(() -> {
                        try { if (!a.latch.await(askMs, TimeUnit.MILLISECONDS)) answer(a.id, false); } catch (InterruptedException ignored) { }
                    }, "access-ask").start();
                } else if (path.equals("/a/auth")) {
                    Map<String, String> m = unform(new String(body, StandardCharsets.UTF_8));
                    String id = str(m, "id");
                    Pairing p = pairs.remove(id);   // প্রতিটা চেষ্টা আলাদা জোড়ায়
                    byte[] v = secretV;
                    if (p == null || p.who == null || v == null) { say(out, 403); return; }
                    boolean locked = false;
                    synchronized (this) {
                        if (System.currentTimeMillis() < lockedUntil) { say(out, 429); return; }
                        if (!MessageDigest.isEqual(bytes(proof(v, "c", p.key)), bytes(str(m, "proof")))) {
                            if (++wrong >= TRIES) { wrong = 0; lockedUntil = System.currentTimeMillis() + lockMs; locked = true; }
                            say(out, 403);
                            Runnable l = onLocked;
                            if (locked && l != null) l.run();
                            return;
                        }
                        wrong = 0;
                    }
                    Session s = new Session(id, p.who, p.whoKind, sock.getInetAddress().getHostAddress(), p.key);
                    s.pw = true;
                    sessions.put(id, s);
                    say(out, 200, bytes("proof=" + proof(v, "s", p.key)));
                    changed.run();
                } else if (path.equals("/a/wait")) {
                    String id = str(query, "id");
                    Pairing p = pairs.get(id);
                    if (p != null && p.ask != null) p.ask.latch.await(askMs + 2000, TimeUnit.MILLISECONDS);
                    pairs.remove(id);
                    say(out, 200, bytes(p != null && p.accepted ? "accepted=1" : "accepted=0"));
                } else if (path.equals("/a/rpc")) {
                    Session s = sessions.get(str(query, "s"));
                    long n = num(query, "n");
                    if (s == null) { say(out, 403); return; }
                    byte[] reply;
                    boolean bye = false, revoke = false;
                    synchronized (s) {
                        if (n <= s.seq) { say(out, 403); return; }
                        Msg m;
                        try { m = unseal(s.key, "q:" + s.id + ":" + n, body); } catch (Exception e) { say(out, 403); return; }
                        s.seq = n;
                        String head;
                        byte[] data = new byte[0];
                        int len = 0;
                        try {
                            String op = str(m.head, "op");
                            if (op.equals("ping")) head = "ok=1";
                            else if (op.equals("screen")) {
                                Frame f = screen == null ? null : screen.frame();
                                if (f == null) throw new Fail("off");
                                data = f.data;
                                len = data.length;
                                head = form("ok", 1, "w", f.w, "h", f.h);
                            } else if (op.equals("camera")) {
                                Frame f = camera == null ? null : camera.frame("front".equals(str(m.head, "facing")));
                                if (f == null) throw new Fail("off");
                                data = f.data;
                                len = data.length;
                                head = form("ok", 1, "w", f.w, "h", f.h);
                            } else if (op.equals("audio")) {
                                byte[] a = screen == null ? null : screen.audio();
                                if (a == null) throw new Fail("off");
                                data = a;
                                len = a.length;
                                head = form("ok", 1, "rate", AUDIO_RATE);
                            } else if (op.equals("phone")) {
                                byte[] b = phone == null ? null : phone.call(unform(new String(m.data, StandardCharsets.UTF_8)));
                                if (b == null) throw new Fail("off");
                                data = b;
                                len = b.length;
                                head = "ok=1";
                            } else if (op.equals("input")) {
                                if (screen == null || !screen.input(unform(new String(m.data, StandardCharsets.UTF_8)))) throw new Fail("off");
                                head = "ok=1";
                            } else if (op.equals("clip")) {
                                if (clip != null) clip.set(cut(new String(m.data, StandardCharsets.UTF_8)), s.name);
                                head = "ok=1";
                            } else if (op.equals("clipget")) {
                                String t = clip == null ? null : clip.get();
                                head = "ok=1";
                                data = bytes(t == null ? "" : cut(t));
                                len = data.length;
                            }
                            else if (op.equals("bye")) { head = "ok=1"; bye = true; }
                            else if (op.equals("revoke")) { head = "ok=1"; bye = revoke = true; }
                            else if (op.equals("list")) {
                                head = "ok=1";
                                String p = str(m.head, "path");
                                data = encodeList(p.startsWith("@") ? library.list(kindPath(library, p)[0]) : listDir(roots, p));
                                len = data.length;
                            } else if (op.equals("thumb")) {
                                String[] kp = kindPath(library, str(m.head, "path"));
                                data = library.thumb(kp[0], kp[1]);
                                len = data.length;
                                head = "ok=1";
                            } else if (op.equals("read") && str(m.head, "path").startsWith("@")) {
                                String[] kp = kindPath(library, str(m.head, "path"));
                                long[] size = new long[1];
                                data = library.read(kp[0], kp[1], Math.max(0, num(m.head, "off")), size);
                                len = data.length;
                                head = form("ok", 1, "size", size[0]);
                            } else if (op.equals("read")) {
                                File f = resolve(roots, str(m.head, "path"));
                                if (!f.isFile()) throw new Fail("path");
                                long off = Math.max(0, num(m.head, "off"));
                                try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
                                    long size = r.length();
                                    data = new byte[(int) Math.max(0, Math.min(CHUNK, size - off))];
                                    r.seek(off);
                                    r.readFully(data);
                                    len = data.length;
                                    head = form("ok", 1, "size", size);
                                }
                            } else head = write(s, op, m);
                        } catch (Fail e) {
                            head = form("ok", 0, "error", e.getMessage());
                            len = 0;
                        } catch (Exception e) {
                            head = "ok=0&error=failed";
                            len = 0;
                        }
                        reply = seal(s.key, "r:" + s.id + ":" + n, head, data, len);
                    }
                    say(out, 200, reply);
                    if (revoke) revokeAll(s.id);
                    if (bye) end(s.id);
                } else say(out, 404);
            } catch (Exception ignored) { }
        }

        private String write(Session s, String op, Msg m) throws Exception {
            if (op.equals("open")) {
                File dir = resolve(roots, str(m.head, "path"));
                int deep = 0;
                for (String part : str(m.head, "rel").split("/")) {
                    if (part.isEmpty() || part.equals(".") || part.equals("..") || deep++ >= 12) continue;
                    File next = new File(dir, safeName(part));
                    if (!next.isDirectory() && !next.mkdir()) throw new Fail("denied");
                    if (!next.getCanonicalFile().equals(new File(dir.getCanonicalFile(), next.getName()))) throw new Fail("path");
                    dir = next;
                }
                if (s.ups.size() >= 4) throw new Fail("busy");
                Up u = new Up();
                u.size = Math.max(0, num(m.head, "size"));
                if (dir.getUsableSpace() < u.size + 50L * 1048576) throw new Fail("full");
                u.dir = dir;
                u.name = safeName(str(m.head, "name"));
                // দুটো যন্ত্র একই নামের ফাইল একসাথে তুললে যেন একই .part না নেয়
                synchronized (this) {
                    u.part = new File(freeName(dir, u.name).getPath() + ".part");
                    if (!u.part.createNewFile()) throw new Fail("denied");
                }
                u.out = new RandomAccessFile(u.part, "rw");
                String id = randomHex(8);
                s.ups.put(id, u);
                return form("ok", 1, "up", id);
            }
            String id = str(m.head, "up");
            Up u = s.ups.get(id);
            if (u == null) throw new Fail("failed");
            if (op.equals("write")) {
                if (num(m.head, "off") != u.done || u.done + m.data.length > u.size) throw new Fail("offset");
                u.out.write(m.data);
                u.done += m.data.length;
                return "ok=1";
            }
            if (op.equals("done")) {
                s.ups.remove(id);
                u.out.close();
                if (u.done != u.size) { u.part.delete(); throw new Fail("short"); }
                File dest = new File(u.dir, u.name);
                int dot = u.name.lastIndexOf('.');
                synchronized (this) {
                    for (int i = 1; dest.exists(); i++)
                        dest = new File(u.dir, (dot > 0 ? u.name.substring(0, dot) : u.name) + " (" + i + ")" + (dot > 0 ? u.name.substring(dot) : ""));
                    if (!u.part.renameTo(dest)) { u.part.delete(); throw new Fail("denied"); }
                }
                Saved on = saved;
                if (on != null) on.file(dest);
                return form("ok", 1, "name", dest.getName());
            }
            throw new Fail("failed");
        }

        interface Saved { void file(File f); }
        volatile Saved saved;
    }

    static byte[] encodeList(List<Entry> l) {
        StringBuilder s = new StringBuilder();
        for (Entry e : l) {
            if (s.length() > 0) s.append('\n');
            s.append(e.dir ? 'd' : 'f').append('\t').append(e.size).append('\t').append(enc(e.id)).append('\t').append(enc(e.name));
        }
        return bytes(s.toString());
    }

    // ---------- যে যন্ত্র থেকে ঢোকা হয় ----------

    /** সংযোগ খোলার উপায়; Android-এ Wi-Fi-র পথে */
    interface Opener { HttpURLConnection open(URL u) throws IOException; }

    interface Progress { boolean at(long done, long size); }

    private static byte[] post(Opener o, String url, byte[] body, int timeout, int[] status) throws Exception {
        HttpURLConnection h = o.open(new URL(url));
        try {
            h.setConnectTimeout(6000);
            h.setReadTimeout(timeout);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = h.getOutputStream()) { out.write(body); }
            status[0] = h.getResponseCode();
            InputStream in = status[0] < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            if (in != null) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) {
                    all.write(b, 0, n);
                    if (all.size() > 4 * 1048576) throw new IOException("big");
                }
            }
            return all.toByteArray();
        } finally {
            h.disconnect();
        }
    }

    private static Map<String, String> ask(Opener o, String url, String body, int timeout) throws Exception {
        int[] st = new int[1];
        byte[] r;
        try { r = post(o, url, bytes(body), timeout, st); } catch (IOException e) { throw new Fail("unreachable"); }
        if (st[0] == 423 || st[0] == 429) throw new Fail("busy");
        if (st[0] != 200) throw new Fail("refused");
        return unform(new String(r, StandardCharsets.UTF_8));
    }

    static final class Client {
        final String name, kind, addr;
        private final Opener opener;
        private final String id;
        private final byte[] key;
        private long seq;
        volatile boolean dead;

        private Client(Opener opener, String addr, String id, byte[] key, String name, String kind) {
            this.opener = opener; this.addr = addr; this.id = id; this.key = key; this.name = name; this.kind = kind;
        }

        /** code: অন্য পর্দার সাথে মিলিয়ে দেখার নম্বর। আলাদা থ্রেডে ডাকতে হয়। */
        static Client connect(Opener o, String addr, String name, String kind, java.util.function.Consumer<String> code) throws Exception {
            return connect(o, addr, name, kind, code, "");
        }

        /** password দিলে আর অন্য যন্ত্রে পাসওয়ার্ড চালু থাকলে অনুমতি ছাড়াই ঢোকা */
        static Client connect(Opener o, String addr, String name, String kind, java.util.function.Consumer<String> code, String password) throws Exception {
            String base = "http://" + addr;
            KeyPair mine = pair();
            byte[] pub = raw(mine);
            Map<String, String> a = ask(o, base + "/a/pair", form("commit", hex(sha(pub))), 8000);
            byte[] theirs = Base64.getDecoder().decode(str(a, "pub"));
            byte[] key = sha(bytes("smartdm-access-1"), secret(mine, theirs), pub, theirs);
            String id = str(a, "id");
            boolean byPassword = password != null && !password.isEmpty() && !str(a, "pw").isEmpty();
            String reveal = form("id", id, "pub", Base64.getEncoder().encodeToString(pub), "name", name, "kind", kind);
            ask(o, base + "/a/reveal", byPassword ? reveal + "&auth=1" : reveal, 8000);
            if (byPassword) {
                byte[] v = verifier(password, unhex(str(a, "pw")));
                int[] st = new int[1];
                byte[] r;
                try { r = post(o, base + "/a/auth", bytes(form("id", id, "proof", proof(v, "c", key))), 15000, st); } catch (IOException e) { throw new Fail("unreachable"); }
                if (st[0] == 429) throw new Fail("locked");
                if (st[0] != 200 || !proof(v, "s", key).equals(unform(new String(r, StandardCharsets.UTF_8)).get("proof"))) throw new Fail("password");
            } else {
                code.accept(sas(key));
                if (!"1".equals(ask(o, base + "/a/wait?id=" + enc(id), "", 70000).get("accepted"))) throw new Fail("refused");
            }
            String who = str(a, "name");
            return new Client(o, addr, id, key, who.length() > 40 ? who.substring(0, 40) : who, str(a, "kind").equals("phone") ? "phone" : "pc");
        }

        private synchronized Msg rpc(String head, byte[] data, int len) throws Exception {
            boolean again = head.startsWith("op=read") || head.startsWith("op=list") || head.startsWith("op=thumb");
            for (int t = 0; ; t++) {
                try { return once(head, data, len); }
                catch (Fail e) {
                    if (!again || t >= 5 || !"unreachable".equals(e.getMessage())) throw e;
                    Thread.sleep(2000L * (t + 1));
                }
            }
        }

        private Msg once(String head, byte[] data, int len) throws Exception {
            if (dead) throw new Fail("closed");
            long n = ++seq;
            int[] st = new int[1];
            byte[] r;
            try { r = post(opener, "http://" + addr + "/a/rpc?s=" + enc(id) + "&n=" + n, seal(key, "q:" + id + ":" + n, head, data, len), 60000, st); }
            catch (IOException e) { throw new Fail("unreachable"); }
            if (st[0] == 403) { dead = true; throw new Fail("closed"); }
            Msg m = unseal(key, "r:" + id + ":" + n, r);
            if (!"1".equals(m.head.get("ok"))) throw new Fail(str(m.head, "error"));
            return m;
        }

        void ping() throws Exception { rpc("op=ping", null, 0); }

        Frame screen() throws Exception {
            Msg m = rpc(form("op", "screen"), new byte[0], 0);
            return new Frame(m.data, (int) num(m.head, "w"), (int) num(m.head, "h"));
        }

        void input(Object... cmd) throws Exception {
            byte[] b = bytes(form(cmd));
            rpc(form("op", "input"), b, b.length);
        }

        void clipSet(String text) throws Exception {
            byte[] b = bytes(cut(text));
            rpc(form("op", "clip"), b, b.length);
        }

        String clipGet() throws Exception {
            return new String(rpc(form("op", "clipget"), new byte[0], 0).data, StandardCharsets.UTF_8);
        }

        void revoke() throws Exception {
            rpc(form("op", "revoke"), new byte[0], 0);
            dead = true;
        }

        byte[] thumb(String path) throws Exception {
            return rpc(form("op", "thumb", "path", path), new byte[0], 0).data;
        }

        List<Entry> list(String path) throws Exception {
            ArrayList<Entry> out = new ArrayList<>();
            for (String l : new String(rpc(form("op", "list", "path", path), null, 0).data, StandardCharsets.UTF_8).split("\n")) {
                String[] p = l.split("\t", -1);
                if (p.length == 4) out.add(new Entry(p[0].equals("d"), Long.parseLong(p[1]), dec(p[2]), dec(p[3])));
            }
            return out;
        }

        /** অন্য যন্ত্রের ফাইল এই ফাইলে */
        void download(String remote, File to, Progress progress) throws Exception {
            try (RandomAccessFile out = new RandomAccessFile(to, "rw")) {
                out.setLength(0);
                long off = 0, size;
                do {
                    Msg m = rpc(form("op", "read", "path", remote, "off", off), null, 0);
                    size = num(m.head, "size");
                    if (m.data.length == 0 && off < size) throw new Fail("short");
                    out.write(m.data);
                    off += m.data.length;
                    if (!progress.at(off, size)) throw new Fail("cancelled");
                } while (off < size);
            } catch (Exception e) {
                to.delete();
                throw e;
            }
        }

        String upload(InputStream in, String name, long size, String remoteDir, Progress progress) throws Exception {
            String up = str(rpc(form("op", "open", "path", remoteDir, "name", name, "size", size), null, 0).head, "up");
            byte[] buf = new byte[CHUNK];
            long off = 0;
            while (off < size) {
                int n = 0, r;
                while (n < buf.length && n < size - off && (r = in.read(buf, n, (int) Math.min(buf.length - n, size - off - n))) > 0) n += r;
                if (n == 0) throw new Fail("short");
                rpc(form("op", "write", "up", up, "off", off), buf, n);
                off += n;
                if (!progress.at(off, size)) throw new Fail("cancelled");
            }
            return str(rpc(form("op", "done", "up", up), null, 0).head, "name");
        }

        void close() {
            if (dead) return;
            try { rpc("op=bye", null, 0); } catch (Exception ignored) { }
            dead = true;
        }
    }

    private AccessCore() { }
}
