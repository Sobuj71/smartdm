package com.mohammadia.smartdm;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** যে ফোনে ঢোকা হয় তার ছবি, ভিডিও, গান, অ্যাপ আর ডকুমেন্ট: ডিভাইস অ্যাক্সেসের "ধরন অনুযায়ী" দেখা */
final class AccessMedia implements AccessCore.Library {
    private final Context c;
    private final ConcurrentHashMap<String, Media.Entry> known = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, File> bundles = new ConcurrentHashMap<>();

    AccessMedia(Context c) { this.c = c.getApplicationContext(); }

    @Override public List<AccessCore.Entry> list(String kind) throws Exception {
        if (!Media.allowed(c, kind)) throw new AccessCore.Fail("denied");
        ArrayList<AccessCore.Entry> out = new ArrayList<>();
        for (Media.Entry e : Media.list(c, kind)) {
            known.put(kind + "/" + e.id, e);
            out.add(new AccessCore.Entry(false, e.size, e.id, e.name));
        }
        return out;
    }

    private Media.Entry find(String kind, String id) throws AccessCore.Fail {
        Media.Entry e = known.get(kind + "/" + id);
        if (e == null || !Media.allowed(c, kind)) throw new AccessCore.Fail("path");
        return e;
    }

    @Override public byte[] read(String kind, String id, long off, long[] size) throws Exception {
        Media.Entry e = find(kind, id);
        File file = e.file;
        if (e.splits != null) {
            // কয়েক টুকরোর অ্যাপ একবারই বাঁধা হয়
            synchronized (bundles) {
                file = bundles.get(e.id);
                if (file == null || !file.exists()) bundles.put(e.id, file = Media.bundle(c, e.splits));
            }
        }
        try (ParcelFileDescriptor fd = file != null ? null : c.getContentResolver().openFileDescriptor(e.uri, "r");
             FileInputStream in = file != null ? new FileInputStream(file) : new FileInputStream(fd.getFileDescriptor())) {
            size[0] = file != null ? file.length() : fd.getStatSize() >= 0 ? fd.getStatSize() : e.size;
            byte[] b = new byte[(int) Math.max(0, Math.min(AccessCore.CHUNK, size[0] - off))];
            in.getChannel().position(off);
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) throw new AccessCore.Fail("short");
                n += r;
            }
            return b;
        }
    }

    @Override public byte[] thumb(String kind, String id) throws Exception {
        Bitmap b = Media.thumb(c, kind, find(kind, id), 160);
        if (b == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(kind.equals(Media.APPS) ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 80, out);
        return out.toByteArray();
    }

    /** অ্যাক্সেস বন্ধ হলে বাঁধা অ্যাপের অস্থায়ী ফাইল মুছে ফেলা */
    void clear() {
        for (File f : bundles.values()) f.delete();
        bundles.clear();
        known.clear();
    }
}
