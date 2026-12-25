package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;

/**
 * Google অ্যাকাউন্ট (ফোনের নিজের অ্যাকাউন্ট বাছার জানালা): YouTube-এর প্লেলিস্ট আর পছন্দের গান শুধু পড়া হয়
 * (youtube.readonly)। পাসওয়ার্ড SmartDM দেখে না, তথ্য শুধু এই ফোনে থাকে।
 * চালু হতে Google Cloud-এ এই অ্যাপের (প্যাকেজ + সাইনিং SHA-1) একটা Android OAuth client থাকতে হয়।
 */
final class GoogleAccount {
    static final int REQ = 4711;
    static final String SCOPE = "https://www.googleapis.com/auth/youtube.readonly";
    static final String API = "https://www.googleapis.com/youtube/v3/";

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static ArrayList<Music.Playlist> cache;
    private static String channel = "";
    static volatile boolean syncing;
    static String error;
    private static Runnable changed;

    static File file() { return new File(Hub.app.getFilesDir(), "google.json"); }

    static synchronized boolean connected() { load(); return file().exists(); }

    static synchronized String channel() { load(); return channel; }

    static synchronized ArrayList<Music.Playlist> playlists() { load(); return new ArrayList<>(cache); }

    private static synchronized void load() {
        if (cache != null) return;
        cache = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(History.read(file()));
            channel = o.optString("channel", "");
            JSONArray l = o.optJSONArray("lists");
            if (l != null) for (int i = 0; i < l.length(); i++) {
                JSONObject x = l.getJSONObject(i);
                Music.Playlist p = new Music.Playlist();
                p.name = x.optString("n", ""); p.source = "google";
                JSONArray tr = x.optJSONArray("t");
                if (tr != null) for (int k = 0; k < tr.length(); k++) p.tracks.add(Music.Track.of(tr.getJSONObject(k)));
                cache.add(p);
            }
        } catch (Exception ignored) { }
    }

    private static synchronized void save(String ch, ArrayList<Music.Playlist> lists) {
        try {
            JSONArray l = new JSONArray();
            for (Music.Playlist p : lists) {
                JSONArray tr = new JSONArray();
                for (Music.Track t : p.tracks) tr.put(t.json());
                l.put(new JSONObject().put("n", p.name).put("t", tr));
            }
            History.write(file(), new JSONObject().put("channel", ch).put("lists", l).toString());
            channel = ch;
            cache = lists;
        } catch (Exception ignored) { }
        MusicIndex.invalidate();
    }

    static synchronized void disconnect() {
        file().delete();
        cache = new ArrayList<>();
        channel = "";
        error = null;
        MusicIndex.invalidate();
    }

    /** সংযুক্ত করা বা আবার আনা। দরকার হলে Google-এর নিজের অনুমতির জানালা আসে। */
    static void connect(Activity a, Runnable onChange) {
        changed = onChange;
        error = null;
        try {
            AuthorizationRequest req = AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(SCOPE))).build();
            Identity.getAuthorizationClient(a).authorize(req)
                    .addOnSuccessListener(a, r -> {
                        if (r.hasResolution()) {
                            try { a.startIntentSenderForResult(r.getPendingIntent().getIntentSender(), REQ, null, 0, 0, 0); }
                            catch (Exception e) { fail(a, e); }
                        } else fetch(a, r);
                    })
                    .addOnFailureListener(a, e -> fail(a, e));
        } catch (Exception e) { fail(a, e); }
    }

    static void onResult(Activity a, int res, Intent data) {
        try { fetch(a, Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data)); }
        catch (Exception e) { fail(a, e); }
    }

    private static void fail(Activity a, Exception e) {
        android.util.Log.w(Music.TAG, "GOOGLE failed: " + e);
        int code = e instanceof ApiException ? ((ApiException) e).getStatusCode() : 0;
        if (code == 16) return;   // ব্যবহারকারী নিজে বাতিল করেছেন
        syncing = false;
        // 10 = DEVELOPER_ERROR: Google Cloud-এ অ্যাপটা এখনো নিবন্ধিত নয়
        error = code == 10 ? T.s("g_not_ready") : code == 7 ? T.s("err_net") : T.s("g_failed") + (code != 0 ? " (" + code + ")" : "");
        Ui.toast(a, error);
        if (changed != null) changed.run();
    }

    private static void fetch(Activity a, AuthorizationResult r) {
        String token = r.getAccessToken();
        if (token == null) { fail(a, new Exception("no token")); return; }
        if (syncing) return;
        syncing = true;
        if (changed != null) changed.run();
        new Thread(() -> {
            String err = null;
            try { sync(token); }
            catch (Exception e) { android.util.Log.w(Music.TAG, "GOOGLE sync failed: " + e); err = T.s("g_failed") + ": " + e.getMessage(); }
            final String m = err;
            h.post(() -> {
                syncing = false;
                error = m;
                Ui.toast(a, m != null ? m : T.f("g_done", playlists().size()));
                if (changed != null) changed.run();
            });
        }, "google-sync").start();
    }

    private static JSONObject get(String token, String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Authorization", "Bearer " + token);
        try {
            int code = c.getResponseCode();
            InputStream s = code == 200 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            if (s != null) try (InputStream in = s) {
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
            }
            if (code != 200) {
                String m = "";
                try { m = new JSONObject(o.toString("UTF-8")).getJSONObject("error").optString("message", ""); } catch (Exception ignored) { }
                throw new Exception("HTTP " + code + " " + m);
            }
            return new JSONObject(o.toString("UTF-8"));
        } finally { c.disconnect(); }
    }

    private static String thumb(JSONObject sn) {
        JSONObject th = sn.optJSONObject("thumbnails");
        if (th == null) return "";
        for (String k : new String[]{"high", "medium", "default"}) if (th.optJSONObject(k) != null) return th.optJSONObject(k).optString("url", "");
        return "";
    }

    private static Music.Track track(String id, JSONObject sn, String owner) {
        Music.Track t = new Music.Track();
        t.id = id;
        t.url = "https://www.youtube.com/watch?v=" + id;
        t.title = sn.optString("title", "");
        t.artist = owner.endsWith(" - Topic") ? owner.substring(0, owner.length() - 8) : owner;
        t.thumb = thumb(sn);
        return t;
    }

    /** পছন্দের গান (Music বিভাগের) আর নিজের প্লেলিস্টগুলো */
    private static void sync(String token) throws Exception {
        String ch = "";
        JSONArray me = get(token, "channels?part=snippet&mine=true").optJSONArray("items");
        if (me != null && me.length() > 0) ch = me.getJSONObject(0).getJSONObject("snippet").optString("title", "");

        ArrayList<Music.Playlist> out = new ArrayList<>();
        Music.Playlist liked = new Music.Playlist();
        liked.name = T.s("g_liked");
        liked.source = "google";
        String page = "";
        for (int n = 0; n < 8; n++) {
            JSONObject j = get(token, "videos?part=snippet&myRating=like&maxResults=50" + page);
            JSONArray it = j.optJSONArray("items");
            for (int i = 0; it != null && i < it.length(); i++) {
                JSONObject v = it.getJSONObject(i), sn = v.getJSONObject("snippet");
                if ("10".equals(sn.optString("categoryId"))) liked.tracks.add(track(v.optString("id"), sn, sn.optString("channelTitle", "")));
            }
            String next = j.optString("nextPageToken", "");
            if (next.isEmpty()) break;
            page = "&pageToken=" + next;
        }
        if (!liked.tracks.isEmpty()) out.add(liked);

        JSONArray pls = get(token, "playlists?part=snippet&mine=true&maxResults=50").optJSONArray("items");
        for (int i = 0; pls != null && i < pls.length(); i++) {
            JSONObject x = pls.getJSONObject(i);
            Music.Playlist p = new Music.Playlist();
            p.name = x.getJSONObject("snippet").optString("title", "");
            p.source = "google";
            page = "";
            for (int n = 0; n < 4; n++) {
                JSONObject j = get(token, "playlistItems?part=snippet&maxResults=50&playlistId=" + x.optString("id") + page);
                JSONArray it = j.optJSONArray("items");
                for (int k = 0; it != null && k < it.length(); k++) {
                    JSONObject sn = it.getJSONObject(k).getJSONObject("snippet");
                    JSONObject rid = sn.optJSONObject("resourceId");
                    String id = rid == null ? "" : rid.optString("videoId", "");
                    String owner = sn.optString("videoOwnerChannelTitle", "");
                    if (id.length() == 11 && !owner.isEmpty()) p.tracks.add(track(id, sn, owner));   // মুছে ফেলা/গোপন ভিডিওর চ্যানেল থাকে না
                }
                String next = j.optString("nextPageToken", "");
                if (next.isEmpty()) break;
                page = "&pageToken=" + next;
            }
            if (!p.tracks.isEmpty()) out.add(p);
        }
        save(ch, out);
        android.util.Log.i(Music.TAG, "GOOGLE synced playlists=" + out.size());
    }
}
