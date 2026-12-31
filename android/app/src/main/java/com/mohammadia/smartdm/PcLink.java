package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.util.Log;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/**
 * ফোন থেকে পিসিতে লিংক পাঠানো। পিসির SmartDM একই Wi-Fi-তে ছোট একটা সার্ভার চালায় (পোর্ট 6801),
 * আর জোড়া দেওয়ার কোড ছাড়া কিছু নেয় না। কোনো অনলাইন সার্ভার লাগে না।
 */
final class PcLink {
    static String addr() { return PrefsX.pcAddr(); }

    static String norm(String c) { return c == null ? "" : c.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", ""); }

    /** QR-এর লেখা থেকে ঠিকানাগুলো আর কোড: smartdm://pc?a=192.168.0.5,10.0.0.2&p=6801&t=CODE&n=নাম */
    static String[] parseQr(String s) {
        if (s == null || !s.startsWith("smartdm://pc")) return null;
        Uri u = Uri.parse(s);
        String a = u.getQueryParameter("a"), p = u.getQueryParameter("p"), t = u.getQueryParameter("t"), n = u.getQueryParameter("n");
        if (a == null || t == null) return null;
        return new String[]{a, p == null ? "6801" : p, norm(t), n == null ? "" : n};
    }

    /** ঠিকানা লেখা থাকলে "ip:port" বানায় */
    static String hostPort(String a, String port) {
        a = a.trim().replaceFirst("^https?://", "").replaceAll("/.*$", "");
        return a.contains(":") ? a : a + ":" + port;
    }

    /** ফোনের Wi-Fi (বা LAN) নেটওয়ার্ক; VPN বাদ। না থাকলে null। */
    @SuppressWarnings("deprecation")
    static Network lan() {
        try {
            ConnectivityManager cm = (ConnectivityManager) Hub.app.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null || nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return n;
            }
        } catch (Exception ignored) { }
        return null;
    }

    /**
     * পিসির সাথে সংযোগ। Wi-Fi-তে ইন্টারনেট না থাকলে Android সব অনুরোধ মোবাইল ডেটা দিয়ে পাঠায়, তখন পিসি পাওয়া যায় না;
     * তাই আগে Wi-Fi-র পথেই চেষ্টা, না হলে সাধারণ পথে (ফোনের হটস্পটে পিসি থাকলে বা VPN চললে)।
     */
    static HttpURLConnection open(String hp, String path, String code, String method) throws Exception {
        URL u = new URL("http://" + hp + path);
        Network n = lan();
        if (n != null) {
            try {
                HttpURLConnection c = setup((HttpURLConnection) n.openConnection(u), code, method);
                c.connect();
                return c;
            } catch (Exception e) {
                Log.i("SmartDM", "PC via Wi-Fi failed: " + e);
            }
        }
        HttpURLConnection c = setup((HttpURLConnection) u.openConnection(), code, method);
        c.connect();
        return c;
    }

    private static HttpURLConnection setup(HttpURLConnection c, String code, String method) throws Exception {
        c.setConnectTimeout(3500);
        c.setReadTimeout(6000);
        c.setRequestProperty("X-SmartDM-Code", code);
        c.setRequestMethod(method);
        if ("POST".equals(method)) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
        }
        return c;
    }

    /** পিসি না পেলে কী দেখতে হবে: ফোনে Wi-Fi-ই না থাকলে সেটা আলাদা করে বলা */
    static String failText() { return lan() == null ? T.s("pc_nowifi") : T.s("pc_fail"); }

    static String read(HttpURLConnection c) throws Exception {
        InputStream in = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
        if (in == null) return "";
        byte[] b = new byte[4096]; int n; StringBuilder sb = new StringBuilder();
        while ((n = in.read(b)) > 0) sb.append(new String(b, 0, n, StandardCharsets.UTF_8));
        return sb.toString();
    }

    /** ঠিকানাগুলোর মধ্যে যেটায় পিসি সাড়া দেয় সেটা রেখে জোড়া দেয়। ফল: null হলে ঠিক আছে, নইলে ত্রুটির লেখা। */
    static String pair(String addrs, String port, String code, String name) {
        code = norm(code);
        if (code.length() < 6) return T.s("pc_bad_code");
        ArrayList<String> list = new ArrayList<>();
        for (String a : addrs.split(",")) if (!a.trim().isEmpty()) list.add(hostPort(a, port));
        boolean wrongCode = false;
        for (String hp : list) {
            try {
                HttpURLConnection c = open(hp, "/hello", code, "GET");
                int st = c.getResponseCode();
                String body = read(c);
                c.disconnect();
                if (st == 403) { wrongCode = true; continue; }
                if (st == 200) {
                    String pc = name;
                    try { pc = new JSONObject(body).optString("pc", name); } catch (Exception ignored) { }
                    PrefsX.pc(hp, code, pc == null || pc.isEmpty() ? hp : pc);
                    return null;
                }
            } catch (Exception ignored) { }
        }
        return wrongCode ? T.s("pc_bad_code") : failText();
    }

    static void forget() { PrefsX.pc("", "", ""); }

    /** লিংক পাঠানো; ফল null হলে পৌঁছেছে */
    static String send(String url, String title, boolean video) {
        String hp = addr();
        if (hp.isEmpty()) return T.s("pc_none");
        try {
            HttpURLConnection c = open(hp, "/send", PrefsX.pcCode(), "POST");
            JSONObject o = new JSONObject();
            o.put("url", url);
            o.put("title", title == null ? "" : title);
            o.put("video", video);
            try (OutputStream out = c.getOutputStream()) { out.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            int st = c.getResponseCode();
            c.disconnect();
            if (st == 200) return null;
            if (st == 403) return T.s("pc_bad_code");
            return T.s("pc_fail") + " (HTTP " + st + ")";
        } catch (Exception e) {
            return failText();
        }
    }

    static void sendAsync(Activity a, String url, String title, boolean video) {
        new Thread(() -> {
            String err = send(url, title, video);
            a.runOnUiThread(() -> Ui.toast(a, err == null ? T.s("pc_sent") : err));
        }, "pc-send").start();
    }
}
