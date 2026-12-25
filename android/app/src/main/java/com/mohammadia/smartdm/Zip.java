package com.mohammadia.smartdm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** দূরের ZIP পুরোটা না নামিয়ে ভেতরের তালিকা পড়া: শুধু শেষের অংশটুকু Range দিয়ে আনা হয় (নেটওয়ার্কের কাজ) */
final class Zip {
    static final class Entry {
        String name;
        int method;
        long crc, csize, usize, offset;
        boolean ok;

        /** ডাটাবেসের format ঘরে জমা রাখার রূপ */
        String spec() { return "zip:" + offset + "," + method + "," + crc + "," + csize + "," + usize; }
    }

    static byte[] range(String url, String ua, String referer, String cookies, long start, long end, long[] total) throws IOException {
        HttpURLConnection c = Engine.connect(url, ua, referer, cookies, "bytes=" + start + "-" + end);
        try {
            if (c.getResponseCode() != 206) throw new IOException(c.getResponseCode() >= 400 ? "HTTP " + c.getResponseCode() : T.s("gd_zip_norange"));
            if (total != null) {
                String cr = c.getHeaderField("Content-Range");
                int slash = cr == null ? -1 : cr.lastIndexOf('/');
                if (slash > 0) try { total[0] = Long.parseLong(cr.substring(slash + 1).trim()); } catch (NumberFormatException ignored) { }
            }
            long want = end - start + 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                    if (out.size() > want) throw new IOException(T.s("gd_zip_bad"));
                }
            }
            if (out.size() != want) throw new IOException("connection closed early");
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    private static ByteBuffer le(byte[] b) { return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); }

    static List<Entry> list(String url, String ua, String referer, String cookies) throws IOException {
        long[] total = {0};
        range(url, ua, referer, cookies, 0, 0, total);
        long size = total[0];
        if (size < 22) throw new IOException(T.s("gd_zip_bad"));
        byte[] tail = range(url, ua, referer, cookies, Math.max(0, size - 65577), size - 1, null);
        ByteBuffer t = le(tail);
        int p = tail.length - 22;
        while (p >= 0 && t.getInt(p) != 0x06054b50) p--;
        if (p < 0) throw new IOException(T.s("gd_zip_bad"));
        long dirSize = t.getInt(p + 12) & 0xffffffffL, dirAt = t.getInt(p + 16) & 0xffffffffL;
        if (dirSize == 0xffffffffL || dirAt == 0xffffffffL || (t.getShort(p + 10) & 0xffff) == 0xffff) {
            if (p < 20 || t.getInt(p - 20) != 0x07064b50) throw new IOException(T.s("gd_zip_bad"));
            long at = t.getLong(p - 12);
            ByteBuffer z = le(range(url, ua, referer, cookies, at, at + 55, null));
            if (z.getInt(0) != 0x06064b50) throw new IOException(T.s("gd_zip_bad"));
            dirSize = z.getLong(40);
            dirAt = z.getLong(48);
        }
        if (dirSize < 0 || dirSize > 16 * 1024 * 1024 || dirAt < 0 || dirAt + dirSize > size) throw new IOException(T.s("gd_zip_bad"));
        ArrayList<Entry> out = new ArrayList<>();
        if (dirSize == 0) return out;
        byte[] dir = range(url, ua, referer, cookies, dirAt, dirAt + dirSize - 1, null);
        ByteBuffer d = le(dir);
        int q = 0;
        while (q + 46 <= dir.length && d.getInt(q) == 0x02014b50) {
            int flags = d.getShort(q + 8) & 0xffff;
            Entry e = new Entry();
            e.method = d.getShort(q + 10) & 0xffff;
            e.crc = d.getInt(q + 16) & 0xffffffffL;
            e.csize = d.getInt(q + 20) & 0xffffffffL;
            e.usize = d.getInt(q + 24) & 0xffffffffL;
            e.offset = d.getInt(q + 42) & 0xffffffffL;
            int nlen = d.getShort(q + 28) & 0xffff, elen = d.getShort(q + 30) & 0xffff, clen = d.getShort(q + 32) & 0xffff;
            e.name = new String(dir, q + 46, Math.min(nlen, dir.length - q - 46), (flags & 0x800) != 0 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1);
            int x = q + 46 + nlen, xEnd = Math.min(x + elen, dir.length);
            while (x + 4 <= xEnd) {
                int id = d.getShort(x) & 0xffff, len = d.getShort(x + 2) & 0xffff;
                if (id == 1) {
                    int y = x + 4;
                    if (e.usize == 0xffffffffL) { e.usize = d.getLong(y); y += 8; }
                    if (e.csize == 0xffffffffL) { e.csize = d.getLong(y); y += 8; }
                    if (e.offset == 0xffffffffL) e.offset = d.getLong(y);
                }
                x += 4 + len;
            }
            e.ok = (flags & 1) == 0 && (e.method == 0 || e.method == 8);
            if (!e.name.endsWith("/")) out.add(e);
            q += 46 + nlen + elen + clen;
        }
        return out;
    }

    private Zip() { }
}
