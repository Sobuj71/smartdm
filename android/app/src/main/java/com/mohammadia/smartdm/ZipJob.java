package com.mohammadia.smartdm;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.zip.CRC32;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/** ZIP-এর ভেতরের একটা ফাইল: সংকুচিত অংশটুকু নামিয়ে (resume-সহ) খুলে CRC মিলিয়ে সেভ */
public class ZipJob implements Hub.Job {
    final Item it;
    final Context ctx;
    volatile boolean stop, cancel;
    volatile HttpURLConnection conn;
    Thread t;

    ZipJob(Context c, Item it) { this.ctx = c.getApplicationContext(); this.it = it; }

    @Override public void start() {
        stop = false; cancel = false;
        t = new Thread(this::run, "zip-" + it.id);
        t.start();
    }

    @Override public void pause() { stop = true; HttpURLConnection c = conn; if (c != null) new Thread(c::disconnect).start(); }
    @Override public void cancel() { cancel = true; pause(); }
    @Override public boolean alive() { return t != null && t.isAlive(); }

    private void run() {
        it.status = Item.CONNECTING;
        it.stateText = T.s("st_connecting");
        it.error = null;
        try {
            String[] s = it.format.substring(4).split(",");
            long offset = Long.parseLong(s[0]), crc = Long.parseLong(s[2]), csize = Long.parseLong(s[3]), usize = Long.parseLong(s[4]);
            int method = Integer.parseInt(s[1]);
            if (it.tempPath == null) it.tempPath = new File(Store.tempDir(ctx), "zip_" + it.id + ".part").getAbsolutePath();
            File packed = new File(it.tempPath);
            byte[] h = Zip.range(it.url, it.ua, it.referer, it.cookies, offset, offset + 29, null);
            if (h[0] != 'P' || h[1] != 'K') throw new IOException(T.s("gd_zip_bad"));
            long start = offset + 30 + ((h[26] & 0xff) | (h[27] & 0xff) << 8) + ((h[28] & 0xff) | (h[29] & 0xff) << 8);
            long have = packed.length();
            if (have > csize) { packed.delete(); have = 0; }
            it.total = csize;
            it.done = have;
            it.resumable = true;
            if (have < csize && !stop) {
                HttpURLConnection c = Engine.connect(it.url, it.ua, it.referer, it.cookies, "bytes=" + (start + have) + "-" + (start + csize - 1));
                conn = c;
                if (c.getResponseCode() != 206) throw new IOException("HTTP " + c.getResponseCode());
                it.status = Item.RUNNING;
                it.stateText = T.s("st_receiving");
                Engine.Throttle throttle = new Engine.Throttle();
                long mark = System.currentTimeMillis(), at = have;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(packed, have > 0)) {
                    byte[] b = new byte[65536];
                    int n;
                    while (!stop && have < csize && (n = in.read(b, 0, (int) Math.min(b.length, csize - have))) >= 0) {
                        throttle.take(it.limit, n);
                        out.write(b, 0, n);
                        have += n;
                        it.done = have;
                        long now = System.currentTimeMillis();
                        if (now - mark >= 900) { it.speed = (have - at) * 1000 / (now - mark); mark = now; at = have; }
                    }
                }
            }
            if (stop) { stopped(); return; }
            if (have < csize) throw new IOException("connection closed early");
            it.status = Item.SAVING;
            it.stateText = T.s("st_saving");
            it.speed = 0;
            File out = new File(it.tempPath + ".out");
            CRC32 sum = new CRC32();
            long n = 0;
            Inflater inf = new Inflater(true);
            try (InputStream raw = new BufferedInputStream(new FileInputStream(packed));
                 InputStream in = method == 8 ? new InflaterInputStream(raw, inf, 65536) : raw;
                 OutputStream o = new FileOutputStream(out)) {
                byte[] b = new byte[65536];
                int k;
                while ((k = in.read(b)) > 0) {
                    n += k;
                    if (n > usize) break;
                    sum.update(b, 0, k);
                    o.write(b, 0, k);
                }
            } finally { inf.end(); }
            if (n != usize || sum.getValue() != crc) {
                out.delete();
                packed.delete();
                throw new IOException(T.s("gd_zip_crc"));
            }
            it.total = usize;
            it.done = usize;
            it.mime = Store.mimeOf(it.name, null);
            it.finalUri = Store.publish(ctx, out, it);
            packed.delete();
            it.status = Item.DONE;
            it.finished = System.currentTimeMillis();
            it.stateText = T.s("st_done");
            Hub.save(it);
            Hub.onFinished(it);
        } catch (Exception e) {
            if (stop) { stopped(); return; }
            it.status = Item.ERROR;
            it.error = Engine.friendly(e);
            it.stateText = it.error;
            it.speed = 0;
            Hub.save(it);
            Hub.onFailed(it);
        }
    }

    private void stopped() {
        it.speed = 0;
        if (cancel) { Store.deleteTemp(it); return; }
        it.status = Item.PAUSED;
        it.stateText = T.s("st_paused");
        Hub.save(it);
    }
}
