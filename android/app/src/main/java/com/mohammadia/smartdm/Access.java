package com.mohammadia.smartdm;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Network;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** ডিভাইস অ্যাক্সেসের Android অংশ: এই ফোনে ঢুকতে দেওয়া, আর অন্য ফোন/PC-তে ঢোকা। নিয়ম AccessCore-এ। */
final class Access {
    static volatile AccessCore.Host host;
    private static DatagramSocket finder;
    /** অন্য যন্ত্রগুলোর সাথে খোলা সংযোগ (একসাথে কয়েকটা); পাতা বন্ধ করলেও থাকে, "সংযোগ বন্ধ" চাপা পর্যন্ত */
    static final java.util.concurrent.CopyOnWriteArrayList<AccessCore.Client> clients = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static Thread watch;
    /** অবস্থা বদলালে বাড়ে, পাতা তা দেখে নতুন করে আঁকে */
    static volatile int version;

    static boolean on() { return host != null; }

    /** অন্যকে ফাইল দেখাতে আর তার ফাইল রাখতে "সব ফাইল" অনুমতি */
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private static List<AccessCore.Root> roots(Context c) {
        ArrayList<AccessCore.Root> out = new ArrayList<>();
        out.add(new AccessCore.Root("Phone", T.s("acc_phone_root"), Environment.getExternalStorageDirectory()));
        File[] all = c.getExternalFilesDirs(null);
        for (int i = 1; i < all.length; i++) {
            if (all[i] == null) continue;
            String p = all[i].getPath();
            int at = p.indexOf("/Android/");
            if (at > 0) out.add(new AccessCore.Root("SD" + i, T.s("acc_sd"), new File(p.substring(0, at))));
        }
        return out;
    }

    static synchronized void start(Context c) throws IOException {
        if (host != null) return;
        Context app = c.getApplicationContext();
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(AccessCore.PORT));
        AccessCore.Host h = new AccessCore.Host(roots(app), Share.deviceName(), "phone", () -> changed(app));
        h.saved = f -> MediaScannerConnection.scanFile(app, new String[]{f.getPath()}, null, null);
        h.library = new AccessMedia(app);
        h.clip = new AccessCore.Clip() {
            // পেছন থেকে Android কপি পড়তে দেয় না, তাই "কপি পাঠান" চাপলে যা রাখা হয় সেটাই যায়
            @Override public String get() { return AccessStore.clipOn() ? outbox : ""; }
            @Override public void set(String text, String from) { if (AccessStore.clipOn()) setClip(app, text); }
        };
        outbox = "";
        h.screen = new AccessCore.Screen() {
            @Override public AccessCore.Frame frame() { return ScreenService.frame(); }
            @Override public byte[] audio() { return ScreenService.audio(); }
            @Override public boolean input(java.util.Map<String, String> cmd) {
                ControlService c = ControlService.on;
                // চালানো যায় শুধু পর্দা দেখানো চালু থাকা অবস্থায়
                return c != null && ScreenService.on() && c.run(cmd);
            }
        };
        h.camera = front -> CameraService.frame(front);
        h.phone = cmd -> PhoneBridge.call(app, cmd);
        h.onLocked = () -> { alert(app, T.s("acc_locked_title"), T.s("acc_locked_text")); AccessStore.record("", "locked"); };
        h.onRevoke = () -> { AccessStore.password(""); alert(app, T.s("acc_revoked_title"), T.s("acc_pw_off")); };
        String pw = AccessStore.password();
        if (!pw.isEmpty()) try { h.setPassword(pw); } catch (Exception e) { Log.w("SmartDM", "ACCESS password " + e); }
        h.start(s);
        host = h;
        seen.clear();
        AccessStore.wasOn(true);
        Keep.start(app);
        try {
            DatagramSocket d = new DatagramSocket(null);
            d.setReuseAddress(true);
            d.bind(new InetSocketAddress(AccessCore.FIND_PORT));
            finder = d;
            new Thread(() -> {
                byte[] buf = new byte[64];
                while (!d.isClosed()) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        d.receive(p);
                        if (!"SMARTDMA?1".equals(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8))) continue;
                        byte[] out = ("SMARTDMA!1\n" + AccessCore.PORT + "\n" + Share.deviceName() + "\nphone").getBytes(StandardCharsets.UTF_8);
                        d.send(new DatagramPacket(out, out.length, p.getSocketAddress()));
                    } catch (IOException ignored) { }
                }
            }, "access-find").start();
        } catch (IOException e) {
            Log.w("SmartDM", "ACCESS find port busy " + e);
        }
        service(app);
        version++;
        Log.i("SmartDM", "ACCESS on");
    }

    static synchronized void stop() {
        AccessCore.Host h = host;
        if (h == null) return;
        host = null;
        AccessStore.wasOn(false);
        h.stop();
        ScreenService.finish();
        CameraService.finish();
        ((AccessMedia) h.library).clear();
        if (finder != null) finder.close();
        finder = null;
        AccessService.finish();
        version++;
        Log.i("SmartDM", "ACCESS off");
    }

    private static final java.util.Set<String> seen = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** অ্যাপ আবার চালু হলে: পাসওয়ার্ড দেওয়া থাকলে আর আগে চালু থাকলে অ্যাক্সেস আবার চালু */
    static void restore(Context c) {
        if (host == null && AccessStore.wasOn() && !AccessStore.password().isEmpty() && allowed(c)) {
            try { start(c); } catch (Exception e) { Log.w("SmartDM", "ACCESS restore " + e); }
        }
    }

    private static void changed(Context app) {
        version++;
        AccessCore.Host h = host;
        if (h == null) return;
        AccessCore.Ask a = h.ask;
        if (a != null) {
            alert(app, T.f("acc_ask", a.name), T.f("acc_ask_code", spaced(a.sas)));
            Log.i("SmartDM", "ACCESS asked");
        }
        for (AccessCore.Session x : h.sessions.values()) if (seen.add(x.id)) {
            alert(app, T.s("acc_live"), x.name);
            AccessStore.record(x.name, x.pw ? "password" : "ask");
        }
        service(app);
    }

    static String names(AccessCore.Host h) {
        StringBuilder s = new StringBuilder();
        for (AccessCore.Session x : h.sessions.values()) s.append(s.length() > 0 ? ", " : "").append(x.name);
        return s.toString();
    }

    static String spaced(String code) { return code.length() == 6 ? code.substring(0, 3) + " " + code.substring(3) : code; }

    /** অ্যাপ পেছনে থাকলেও যেন চোখে পড়ে */
    static void alert(Context app, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("ask", T.s("acc_ask_channel"), NotificationManager.IMPORTANCE_HIGH));
            PendingIntent open = PendingIntent.getActivity(app, 8, new Intent(app, MainActivity.class).putExtra("tab", 5),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(1004, DownloadService.builder(app, "ask").setSmallIcon(R.drawable.ic_stat_smartdm)
                    .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true).build());
        } catch (Exception e) {
            Log.w("SmartDM", "ACCESS notify " + e);
        }
    }

    private static void service(Context app) {
        try {
            Intent i = new Intent(app, AccessService.class);
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
            else app.startService(i);
        } catch (Exception e) {
            Log.w("SmartDM", "ACCESS service " + e);
        }
    }

    // ---------- অন্য যন্ত্রে ঢোকা ----------

    /** আগে Wi-Fi-র পথে, না পেলে সাধারণ পথে (হটস্পটে)। আলাদা থ্রেডে ডাকতে হয়। */
    static AccessCore.Client connect(String addr, java.util.function.Consumer<String> code, String password) throws Exception {
        if (!addr.contains(":")) addr = addr + ":" + AccessCore.PORT;
        // Tailscale-এর ঠিকানা (100.64–100.127) VPN-এর পথে যায়, Wi-Fi-তে বাঁধলে পৌঁছায় না
        Network lan = addr.matches("100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\..*") ? null : PcLink.lan();
        if (lan != null) {
            try {
                return AccessCore.Client.connect(u -> (HttpURLConnection) lan.openConnection(u), addr, Share.deviceName(), "phone", code, password);
            } catch (AccessCore.Fail e) {
                if (!"unreachable".equals(e.getMessage())) throw e;
            }
        }
        return AccessCore.Client.connect(u -> (HttpURLConnection) u.openConnection(), addr, Share.deviceName(), "phone", code, password);
    }

    static int keyOf(AccessCore.Client c) { return System.identityHashCode(c); }

    private static volatile String outbox = "";

    static void setClip(Context app, String text) {
        if (text.isEmpty()) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try { ((android.content.ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SmartDM", text)); }
            catch (Exception e) { Log.w("SmartDM", "ACCESS clip " + e); }
        });
    }

    private static String readClip(Context c) {
        try {
            android.content.ClipData d = ((android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
            CharSequence s = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(c);
            return s == null ? "" : s.toString();
        } catch (Exception e) { return ""; }
    }

    /** "কপি পাঠান": যুক্ত সব যন্ত্রে; পর্দা সামনে থাকা অবস্থায় ডাকতে হয় */
    static void sendClip(Context c) {
        String text = readClip(c);
        if (text.isEmpty()) { Ui.toast(c, T.s("acc_clip_empty")); return; }
        outbox = text;
        java.util.ArrayList<AccessCore.Client> to = new java.util.ArrayList<>(clients);
        new Thread(() -> { for (AccessCore.Client x : to) try { x.clipSet(text); } catch (Exception e) { Log.w("SmartDM", "ACCESS clip " + e); } }, "access-clip").start();
        Ui.toast(c, T.s("acc_clip_sent"));
    }

    static AccessCore.Client byKey(int key) {
        for (AccessCore.Client c : clients) if (keyOf(c) == key) return c;
        return null;
    }

    static synchronized void add(AccessCore.Client c) {
        for (AccessCore.Client old : clients) if (old.addr.equals(c.addr)) disconnect(old);   // একই যন্ত্রে আবার
        clients.add(c);
        version++;
        if (Hub.app != null) Keep.start(Hub.app);
        if (watch != null && watch.isAlive()) return;
        // অন্য প্রান্ত থেকে বন্ধ হওয়া সংযোগ তালিকা থেকে সরানো
        watch = new Thread(() -> {
            java.util.HashMap<AccessCore.Client, String> theirs = new java.util.HashMap<>();
            while (!clients.isEmpty()) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                for (AccessCore.Client x : clients) {
                    try {
                        // অন্য যন্ত্রে নতুন কিছু কপি হলে এখানেও; শুরুর লেখা নেওয়া হয় না
                        String t = AccessStore.clipOn() ? x.clipGet() : null;
                        if (t == null) x.ping();
                        else {
                            String before = theirs.put(x, t);
                            if (before != null && !before.equals(t) && Hub.app != null) setClip(Hub.app, t);
                        }
                    } catch (Exception e) {
                        try { x.ping(); } catch (Exception ignored) { }
                    }
                    if (x.dead) forget(x);
                }
            }
        }, "access-watch");
        watch.start();
    }

    static void forget(AccessCore.Client c) { if (clients.remove(c)) version++; }

    static void disconnect(AccessCore.Client c) {
        if (!clients.remove(c)) return;
        version++;
        new Thread(c::close, "access-bye").start();
    }

    static String error(Exception e) {
        String m = e instanceof AccessCore.Fail ? e.getMessage() : "";
        switch (m == null ? "" : m) {
            case "password": case "locked": case "refused": case "busy": case "unreachable": case "closed": case "cancelled": case "denied": case "full": case "path":
                return T.s("acc_err_" + m);
            default:
                return T.s("acc_err_failed");
        }
    }

    private Access() { }
}
