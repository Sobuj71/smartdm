package com.mohammadia.smartdm;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * নামানো ZIP খোলার মূল নিয়ম: নতুন ফোল্ডারের বাইরে কিছু লেখা হয় না, ভেতরের কিছু চালানো হয় না,
 * আর ঘোষিত সাইজ বা CRC না মিললে পুরোটা বাতিল। কোথায় লেখা হবে সেটা Sink ঠিক করে (ZipOpen.java)।
 */
final class Unzip {
    static final int MAX_ENTRIES = 5000;
    static final int UNSAFE = 1, LOCKED = 2, NO_SPACE = 3, TOO_MANY = 4, BAD = 5;

    static final class Fail extends IOException {
        final int why;
        Fail(int why) { super("zip " + why); this.why = why; }
    }

    interface Sink {
        /** নতুন ফোল্ডারের ভেতরে parts পথে একটা নতুন ফাইল; আগের কোনো ফাইল বদলানো যাবে না */
        OutputStream create(String[] parts) throws IOException;
    }

    /** ভেতরের নাম থেকে নিরাপদ টুকরো; ফোল্ডারের বাইরে যেতে চাইলে Fail(UNSAFE) */
    static String[] safeParts(String name) throws Fail {
        String n = name.replace('\\', '/');
        if (n.startsWith("/") || n.matches("(?s)^[A-Za-z]:.*")) throw new Fail(UNSAFE);
        ArrayList<String> out = new ArrayList<>();
        for (String p : n.split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.matches("\\.\\.[. ]*")) throw new Fail(UNSAFE);
            out.add(safeName(p));
        }
        if (out.isEmpty()) throw new Fail(UNSAFE);
        return out.toArray(new String[0]);
    }

    static String safeName(String p) {
        String s = p.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_");
        s = s.replaceAll("[. ]+$", "").replaceAll("^\\.+", "_");   // লুকানো (.দিয়ে শুরু) ফাইল বানানো হয় না
        if (s.length() > 120) {
            int dot = s.lastIndexOf('.');
            String ext = dot > 0 && s.length() - dot <= 10 ? s.substring(dot) : "";
            s = s.substring(0, 120 - ext.length()) + ext;
        }
        return s.isEmpty() ? "_" : s;
    }

    /**
     * ZIP-এর সূচি নিজে পড়ে নামগুলো আগে যাচাই: Android 14+ অনিরাপদ নাম দেখলে ZipFile খুলতেই দেয় না,
     * তখন কারণটা আলাদা করে জানা যায় না। সূচি পড়া না গেলে ZipFile-ই ত্রুটি দেবে।
     */
    static void checkNames(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long size = r.length();
            if (size < 22) return;
            byte[] tail = new byte[(int) Math.min(size, 65557)];
            r.seek(size - tail.length);
            r.readFully(tail);
            ByteBuffer t = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN);
            int p = tail.length - 22;
            while (p >= 0 && t.getInt(p) != 0x06054b50) p--;
            if (p < 0) return;
            long len = t.getInt(p + 12) & 0xffffffffL, at = t.getInt(p + 16) & 0xffffffffL;
            if (len > 16 * 1024 * 1024 || at + len > size) return;
            byte[] dir = new byte[(int) len];
            r.seek(at);
            r.readFully(dir);
            ByteBuffer d = ByteBuffer.wrap(dir).order(ByteOrder.LITTLE_ENDIAN);
            for (int q = 0; q + 46 <= dir.length && d.getInt(q) == 0x02014b50; ) {
                int n = d.getShort(q + 28) & 0xffff;
                if (q + 46 + n > dir.length) return;
                safeParts(new String(dir, q + 46, n, StandardCharsets.UTF_8));
                q += 46 + n + (d.getShort(q + 30) & 0xffff) + (d.getShort(q + 32) & 0xffff);
            }
        }
    }

    private static ZipFile open(File f) throws IOException {
        checkNames(f);
        try { return check(new ZipFile(f, StandardCharsets.UTF_8)); }
        catch (IllegalArgumentException | ZipException e) {
            // পুরনো ZIP-এর নাম UTF-8 না হলে
            try { return check(new ZipFile(f, Charset.forName("ISO-8859-1"))); }
            catch (IllegalArgumentException | ZipException again) { throw new Fail(BAD); }
        }
    }

    private static ZipFile check(ZipFile z) throws IOException {
        try {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) e.nextElement().getName();
            return z;
        } catch (IllegalArgumentException e) { z.close(); throw e; }
    }

    /** সব ফাইল sink-এ লেখে, কয়টা ফাইল হলো ফেরত দেয়। freeBytes = সেখানে কত জায়গা খালি। */
    static int extract(File file, Sink sink, long freeBytes) throws IOException {
        try (ZipFile z = open(file)) {
            List<ZipEntry> files = new ArrayList<>();
            List<String[]> paths = new ArrayList<>();
            long total = 0;
            int seen = 0;
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                if (++seen > MAX_ENTRIES) throw new Fail(TOO_MANY);
                String[] parts = safeParts(x.getName());   // একটাও অনিরাপদ হলে কিছুই খোলা হয় না
                if (x.isDirectory()) continue;
                if (x.getSize() < 0) throw new Fail(BAD);
                total += x.getSize();
                files.add(x);
                paths.add(parts);
            }
            if (files.isEmpty()) throw new Fail(BAD);
            if (total > freeBytes) throw new Fail(NO_SPACE);
            byte[] b = new byte[64 * 1024];
            for (int i = 0; i < files.size(); i++) {
                ZipEntry x = files.get(i);
                CRC32 sum = new CRC32();
                long n = 0;
                try (InputStream in = z.getInputStream(x); OutputStream out = sink.create(paths.get(i))) {
                    int k;
                    while ((k = in.read(b)) > 0) {
                        n += k;
                        if (n > x.getSize()) throw new Fail(BAD);
                        sum.update(b, 0, k);
                        out.write(b, 0, k);
                    }
                } catch (ZipException bad) { throw new Fail(LOCKED); }
                if (n != x.getSize() || (x.getCrc() >= 0 && sum.getValue() != x.getCrc())) throw new Fail(LOCKED);
            }
            return files.size();
        } catch (ZipException e) { throw new Fail(LOCKED); }
    }

    private Unzip() { }
}
