package com.mohammadia.smartdm;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;

/**
 * পিসির সাথে দুই দিকের সংযোগ। ফোন পিসির কাছে অনুরোধ পাঠায়, পিসিতে Accept চাপলে সংযোগ হয়।
 * তখন পিসি ফোনের ছবি-ভিডিও-গান-অ্যাপ দেখতে ও নিতে পারে, শুধু এই সংযোগের জন্য বানানো গোপন টোকেন দিয়ে।
 * দুই দিকের যেকোনোটা থেকে কাটা যায়; পিসির সাড়া ৪৫ সেকেন্ড না পেলে নিজেই কেটে যায়।
 */
final class Link {
    static final class Pc {
        final String addr, code, name, token;
        /** এই সংযোগে পিসি থেকে ফাইল এসেছে */
        volatile boolean got;
        volatile long seen = System.currentTimeMillis();
        Pc(String addr, String code, String name, String token) { this.addr = addr; this.code = code; this.name = name; this.token = token; }
        String host() { int c = addr.lastIndexOf(':'); return c > 0 ? addr.substring(0, c) : addr; }
    }

    static volatile Pc pc;
    /** পিসির উত্তরের অপেক্ষা চলছে */
    static volatile boolean asking;
    private static volatile int turn;
    private static final long QUIET_MS = 45000;

    private static boolean startedServer;   // "নিন" আমরা চালু করেছি, তাই সংযোগ কাটলে বন্ধও করি

    private static synchronized void stopOwnServer() {
        if (!startedServer) return;
        startedServer = false;
        Share.stop();
    }

    static boolean on() {
        Pc p = pc;
        if (p != null && System.currentTimeMillis() - p.seen > QUIET_MS) drop(p);
        return pc != null;
    }

    /** ফল null হলে যুক্ত; "old" হলে পিসির SmartDM পুরনো। আলাদা থ্রেডে ডাকতে হয়। */
    static String connect(Context c, String addr, String code) {
        String hp = PcLink.hostPort(addr, String.valueOf(Share.PORT)), k = PcLink.norm(code);
        int mine = ++turn;
        asking = true;
        try {
            disconnect();
            Keep.start(c);
            if (!Share.receiving()) startedServer = true;
            Share.start(c, Share.receiving() ? Share.code : null);
            String token = Share.newCode() + Share.newCode() + Share.newCode() + Share.newCode();
            HttpURLConnection h = PcLink.open(hp, "/connect", k, "POST");
            h.setReadTimeout(75000);   // পিসিতে কেউ Accept চাপা পর্যন্ত
            JSONObject o = new JSONObject().put("name", Share.deviceName()).put("port", Share.PORT).put("token", token);
            try (OutputStream out = h.getOutputStream()) { out.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            int st = h.getResponseCode();
            String body = PcLink.read(h);
            h.disconnect();
            if (st != 200) stopOwnServer();
            if (st == 404) return "old";
            if (st == 403) return T.s("sh_bad_code");
            if (st != 200) return PcLink.failText();
            JSONObject r = new JSONObject(body);
            if (mine != turn) return T.s("sh_cancelled");
            if (!r.optBoolean("accepted")) { stopOwnServer(); return T.s("sh_refused"); }
            pc = new Pc(hp, k, r.optString("pc", "PC"), token);
            service(c, true);
            Log.i("SmartDM", "LINK connected " + pc.name);
            return null;
        } catch (Exception e) {
            Log.w("SmartDM", "LINK connect " + e);
            stopOwnServer();
            return PcLink.failText();
        } finally {
            asking = false;
        }
    }

    /** এই ফোন থেকে কাটা: পিসিকেও জানানো */
    static void disconnect() {
        Pc p = pc;
        if (p == null) return;
        drop(p);
        new Thread(() -> {
            try {
                HttpURLConnection h = PcLink.open(p.addr, "/bye", p.code, "POST");
                try (OutputStream o = h.getOutputStream()) { o.write(new JSONObject().put("token", p.token).toString().getBytes(StandardCharsets.UTF_8)); }
                h.getResponseCode();
                h.disconnect();
            } catch (Exception ignored) { }
        }, "link-bye").start();
    }

    static synchronized void drop(Pc p) {
        if (p == null || pc != p) return;
        pc = null;
        Log.i("SmartDM", "LINK closed");
        stopOwnServer();
        if (Hub.app != null) service(Hub.app, false);
    }

    private static void service(Context c, boolean start) {
        Intent i = new Intent(c, LinkService.class);
        try {
            if (!start) LinkService.finish();
            else if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception e) {
            Log.w("SmartDM", "LINK service " + e);
        }
    }

    private Link() { }
}
