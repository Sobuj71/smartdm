package com.mohammadia.smartdm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.view.SurfaceHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * গান/ভিডিও চালানো, স্ক্রিন বন্ধ বা অন্য অ্যাপে গেলেও (YouTube Premium-এর মতো)।
 * পরপর গানের তালিকা, লক স্ক্রিন আর হেডফোনের বোতাম, স্লিপ টাইমার, গতি।
 */
public class PlayerService extends Service {
    static final String CH = "player",
            ACT_TOGGLE = "com.mohammadia.smartdm.PLAY_TOGGLE", ACT_STOP = "com.mohammadia.smartdm.PLAY_STOP",
            ACT_NEXT = "com.mohammadia.smartdm.PLAY_NEXT", ACT_PREV = "com.mohammadia.smartdm.PLAY_PREV",
            ACT_LOAD = "com.mohammadia.smartdm.PLAY_LOAD";
    static final int ID = 1101;

    static final ArrayList<Music.Track> queue = new ArrayList<>();
    static int index = -1;
    static MediaPlayer mp;
    static String name = "";
    static PlayerService self;
    static volatile boolean loading;
    static boolean videoMode, prepared;
    static String error;
    static Bitmap art;
    static SurfaceHolder surface;
    static long sleepAt;            // এই সময়ে থামবে (0 = টাইমার নেই)
    static boolean sleepEndOfTrack; // এই গান শেষ হলে থামবে
    static int loadToken;
    static int pendingSeek;
    static boolean altTried;        // প্রথম ঠিকানা না চললে একবার সাধারণ MP4 দিয়ে চেষ্টা

    final Handler h = new Handler(Looper.getMainLooper());
    MediaSession session;
    AudioManager am;
    AudioFocusRequest focusReq;
    boolean pausedByFocus, noisyOn;

    // ---------------- বাইরে থেকে ডাকার জন্য ----------------

    /** ফোনে নামানো একটা ফাইল চালানো (আগের মতো) */
    static void start(Context c, Uri u, String title) {
        ArrayList<Music.Track> l = new ArrayList<>();
        l.add(Music.Track.local(u, title));
        play(c, l, 0);
    }

    static void play(Context c, List<Music.Track> list, int at) {
        synchronized (queue) {
            queue.clear();
            queue.addAll(list);
            index = Math.max(0, Math.min(at, queue.size() - 1));
        }
        send(c, ACT_LOAD, true);
    }

    /** তালিকায় এখনকার গানের পরেই বসানো */
    static void playNext(Context c, Music.Track t) {
        synchronized (queue) {
            if (queue.isEmpty() || self == null) { queue.clear(); queue.add(t); index = 0; send(c, ACT_LOAD, true); return; }
            queue.add(index + 1, t);
        }
        if (self != null) { self.h.removeCallbacks(self.prefetchR); self.h.postDelayed(self.prefetchR, 800); }
    }

    static void addToQueue(Context c, Music.Track t) {
        synchronized (queue) {
            if (queue.isEmpty() || self == null) { queue.clear(); queue.add(t); index = 0; send(c, ACT_LOAD, true); return; }
            queue.add(t);
        }
    }

    static void jump(Context c, int at) {
        synchronized (queue) { if (at < 0 || at >= queue.size()) return; index = at; }
        send(c, ACT_LOAD, true);
    }

    static void toggle(Context c) { send(c, ACT_TOGGLE, false); }
    static void next(Context c) { send(c, ACT_NEXT, false); }
    static void prev(Context c) { send(c, ACT_PREV, false); }
    static void stop(Context c) { send(c, ACT_STOP, false); }

    static void send(Context c, String act, boolean fg) {
        Intent i = new Intent(c, PlayerService.class).setAction(act);
        try {
            if (fg && Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) {   // পেছন থেকে চালু করা আটকালে
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); } catch (Exception ignored) { }
        }
    }

    static Music.Track current() {
        synchronized (queue) { return index >= 0 && index < queue.size() ? queue.get(index) : null; }
    }

    static List<Music.Track> snapshot() { synchronized (queue) { return new ArrayList<>(queue); } }

    static boolean active() { return current() != null && self != null; }
    static boolean playing() { try { return mp != null && prepared && mp.isPlaying(); } catch (Exception e) { return false; } }
    static void seekBy(int ms) { try { if (mp != null && prepared) mp.seekTo(Math.max(0, mp.getCurrentPosition() + ms)); } catch (Exception ignored) { } }
    static void seekTo(int ms) { try { if (mp != null && prepared) mp.seekTo(ms); } catch (Exception ignored) { } if (self != null) self.updateSession(); }
    static int[] videoSize() { try { return mp != null && prepared ? new int[]{mp.getVideoWidth(), mp.getVideoHeight()} : new int[]{0, 0}; } catch (Exception e) { return new int[]{0, 0}; } }
    static int duration() { try { return mp != null && prepared ? mp.getDuration() : 0; } catch (Exception e) { return 0; } }
    static int position() { try { return mp != null && prepared ? mp.getCurrentPosition() : 0; } catch (Exception e) { return 0; } }

    static void speed(float s) {
        PrefsX.speed(s);
        applySpeed();
    }

    static void applySpeed() {
        if (Build.VERSION.SDK_INT < 23 || mp == null || !prepared) return;
        try {
            boolean was = mp.isPlaying();
            PlaybackParams p = mp.getPlaybackParams();
            p.setSpeed(PrefsX.speed());
            mp.setPlaybackParams(p);
            if (!was) mp.pause();   // গতি বদলালে নিজে চালু হয়ে যায়, তাই থামানো থাকলে থামিয়ে রাখা
        } catch (Exception ignored) { }
    }

    /** ভিডিও দেখানো চালু/বন্ধ: একই জায়গা থেকে আবার চালায় */
    static void setVideo(Context c, boolean on) {
        if (videoMode == on) return;
        videoMode = on;
        Music.Track t = current();
        if (t == null || t.isLocal()) return;
        pendingSeek = position();
        send(c, ACT_LOAD, true);
    }

    /** ভিডিওর পর্দা যুক্ত/আলাদা (পর্দা না থাকলেও শব্দ চলতে থাকে) */
    static void attach(SurfaceHolder s) {
        surface = s;
        try { if (mp != null) mp.setDisplay(s); } catch (Exception ignored) { }
    }

    static void sleep(int minutes) {
        sleepEndOfTrack = minutes < 0;
        sleepAt = minutes > 0 ? System.currentTimeMillis() + minutes * 60_000L : 0;
        if (self != null) self.scheduleSleep();
    }

    // ---------------- সার্ভিস ----------------

    @Override public void onCreate() {
        super.onCreate();
        self = this;
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, T.s("ch_player"), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        session = new MediaSession(this, "SmartDM");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { goNext(true); }
            @Override public void onSkipToPrevious() { goPrev(); }
            @Override public void onSeekTo(long pos) { seekTo((int) pos); }
            @Override public void onStop() { stopAll(); }
        });
        session.setActive(true);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        self = this;
        String act = i == null ? null : i.getAction();
        foreground();
        if (ACT_STOP.equals(act)) { stopAll(); return START_NOT_STICKY; }
        if (ACT_TOGGLE.equals(act)) { if (playing()) pause(); else resume(); }
        else if (ACT_NEXT.equals(act)) goNext(true);
        else if (ACT_PREV.equals(act)) goPrev();
        else if (ACT_LOAD.equals(act)) load();
        else if (current() == null) { stopAll(); return START_NOT_STICKY; }
        return START_NOT_STICKY;
    }

    void foreground() {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, build());
        } catch (Exception e) { android.util.Log.w(Music.TAG, "PLAYER fg failed: " + e); }
    }

    /** এখনকার গান চালু করা (দরকার হলে আগে ঠিকানা খুঁজে) */
    void load() { altTried = false; load(false); }

    void load(boolean alt) {
        final Music.Track t = current();
        if (t == null) { stopAll(); return; }
        release();
        dropNext();
        final int token = ++loadToken;
        loadStart = System.currentTimeMillis();
        final int seek = pendingSeek;
        final boolean video = videoMode && !t.isLocal();
        pendingSeek = 0;
        loading = true;
        error = null;
        art = null;
        name = t.title;
        notifyNow();
        updateSession();
        loadArt(t);
        new Thread(() -> {
            Uri uri;
            java.util.Map<String, String> headers = null;
            try {
                if (t.isLocal()) uri = Uri.parse(t.local);
                else {
                    Music.Stream s = Music.resolve(t, video, alt);
                    uri = Uri.parse(s.url);
                    headers = s.headers;
                }
            } catch (Throwable e) {
                String m = VideoJob.friendly(e);
                android.util.Log.w(Music.TAG, "PLAYER resolve failed alt=" + alt + ": " + e.getMessage());
                h.post(() -> {
                    if (token != loadToken) return;
                    if (!alt && !altTried && !t.isLocal()) { altTried = true; pendingSeek = Math.max(seek, 0); load(true); return; }   // অন্য ধরনের ঠিকানায় আরেকবার
                    failed(m);
                });
                return;
            }
            final Uri fu = uri;
            final java.util.Map<String, String> fh = headers;
            h.post(() -> { if (token == loadToken) startPlayer(t, fu, fh, seek, token, video); });
        }, "player-load").start();
        // ঠিকানা খুঁজতে খুব বেশি সময় লাগলে "লোড হচ্ছে"-তে আটকে না থেকে আরেকভাবে চেষ্টা, তারপর পরিষ্কার বার্তা
        h.postDelayed(() -> {
            if (token != loadToken || mp != null || !loading) return;
            android.util.Log.w(Music.TAG, "PLAYER resolve slow alt=" + alt + " after " + (System.currentTimeMillis() - loadStart) + "ms");
            tooSlow(t, seek);
        }, RESOLVE_LIMIT);
    }

    static final long RESOLVE_LIMIT = 30_000, PREPARE_LIMIT = 20_000;

    /** আটকে গেলে: প্রথমবার অন্য ধরনের ঠিকানায় আরেকবার, তাতেও না হলে থেমে জানানো */
    void tooSlow(Music.Track t, int seek) {
        if (!t.isLocal() && !altTried) { altTried = true; pendingSeek = Math.max(seek, 0); load(true); return; }
        failed(T.s("mu_too_slow"));
    }

    void startPlayer(Music.Track t, Uri u, java.util.Map<String, String> headers, int seek, int token, boolean video) {
        try {
            name = t.title;
            if (art == null) loadArt(t);
            mp = new MediaPlayer();
            prepared = false;
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(video ? AudioAttributes.CONTENT_TYPE_MOVIE : AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            if (headers != null && !headers.isEmpty()) mp.setDataSource(this, u, headers); else mp.setDataSource(this, u);
            if (video && surface != null) { try { mp.setDisplay(surface); } catch (Exception ignored) { } }
            mp.setOnPreparedListener(m -> {
                if (token != loadToken) return;
                prepared = true;
                loading = false;
                if (seek > 0) m.seekTo(seek);
                if (focus()) m.start();
                applySpeed();
                noisy(true);
                notifyNow();
                updateSession();
                if (!t.isLocal()) History.add(History.PLAY, t.title, t.url, t.artist, t.thumb);
                android.util.Log.i(Music.TAG, "PLAYER playing id=" + t.id + " video=" + video + " waited=" + (System.currentTimeMillis() - loadStart) + "ms");
                h.removeCallbacks(prefetchR);
                h.postDelayed(prefetchR, 2500);   // এই গান চালু হলো, এবার পরের গানের ঠিকানা আগে থেকে
            });
            listen(mp, t, token, seek);
            mp.prepareAsync();
            final MediaPlayer mine = mp;
            h.postDelayed(() -> {   // গান তৈরি হতে খুব দেরি (নেট আটকে গেছে): অন্যভাবে চেষ্টা বা বার্তা
                if (token != loadToken || prepared || mp != mine) return;
                android.util.Log.w(Music.TAG, "PLAYER prepare slow after " + (System.currentTimeMillis() - loadStart) + "ms");
                forget(t);
                tooSlow(t, seek);
            }, PREPARE_LIMIT);
        } catch (Exception e) {
            failed(T.s("cant_play"));
        }
    }

    /** শেষ হলে পরের গান, না চললে আরেকভাবে চেষ্টা */
    void listen(MediaPlayer p, Music.Track t, int token, int seek) {
        p.setOnCompletionListener(m -> { if (token == loadToken) onDone(); });
        p.setOnErrorListener((m, what, extra) -> {
            android.util.Log.w(Music.TAG, "PLAYER error what=" + what + " extra=" + extra + " alt=" + altTried);
            forget(t);
            if (token != loadToken) return true;
            if (!t.isLocal() && !altTried) {   // এই ধরনের ফাইল ফোন চালাতে পারেনি: সাধারণ MP4 দিয়ে আরেকবার
                altTried = true;
                pendingSeek = Math.max(seek, 0);
                load(true);
                return true;
            }
            failed(T.s("cant_play"));
            return true;
        });
    }

    /** শুধু এই গানের পুরনো ঠিকানা বাদ */
    static void forget(Music.Track t) {
        synchronized (Music.streams) { Music.streams.keySet().removeIf(k -> k.endsWith("|" + t.key()) || k.endsWith("|" + t.url)); }
    }

    void failed(String m) {
        loading = false;
        prepared = false;
        error = m;
        android.util.Log.w(Music.TAG, "PLAYER failed: " + m);
        release();
        notifyNow();
        updateSession();
        Ui.toast(this, m == null || m.equals(T.s("cant_play")) ? T.s("cant_play") : T.s("cant_play") + ": " + m);
    }

    void onDone() {
        if (sleepEndOfTrack) { sleepEndOfTrack = false; pause(); seekTo(0); return; }
        if (PrefsX.repeat() == 2 && mp != null) { mp.seekTo(0); mp.start(); return; }
        goNext(false);
    }

    // ---------------- পরের গান আগে থেকে তৈরি রাখা ----------------

    long loadStart;

    /** পরের গানটা কোনটা হবে (না থাকলে null) */
    static Music.Track upcoming() {
        synchronized (queue) {
            if (queue.isEmpty() || index < 0) return null;
            if (PrefsX.repeat() == 2) return null;
            if (index + 1 < queue.size()) return queue.get(index + 1);
            return PrefsX.repeat() == 1 && queue.size() > 1 ? queue.get(0) : null;
        }
    }

    /** এখনকার গান চলার সময় পরের গানের ঠিকানা খুঁজে রাখা, যাতে পরেরটা প্রায় সাথে সাথে শুরু হয় */
    final Runnable prefetchR = () -> {
        final Music.Track n = upcoming();
        final boolean video = videoMode;
        if (nextTrack != null && nextTrack != n) dropNext();   // তালিকা বদলেছে: আগে তৈরি রাখা গানটা আর পরের নয়
        if (n == null) { similar(); return; }
        if (nextTrack == n) return;
        if (n.isLocal()) { prepareNext(n, Uri.parse(n.local), null); return; }
        final boolean had = Music.cached(n, video);
        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            try {
                Music.Stream st = Music.resolve(n, video, false);
                if (!had) android.util.Log.i(Music.TAG, "MUSIC prefetched next in " + (System.currentTimeMillis() - t0) + "ms id=" + n.id);
                if (n.thumb != null && !n.thumb.isEmpty()) Img.fetch(n.thumb);
                if (!video) h.post(() -> prepareNext(n, Uri.parse(st.url), st.headers));
            } catch (Throwable e) { android.util.Log.w(Music.TAG, "MUSIC prefetch failed: " + e.getMessage()); }
        }, "player-prefetch").start();
    };

    // ---------------- পরের গান আগে থেকেই বাজানোর জন্য তৈরি (দ্বিতীয় প্লেয়ার) ----------------

    static MediaPlayer nextMp;
    static Music.Track nextTrack;
    static boolean nextReady;
    static int nextGen;

    /** পরের গানটা দ্বিতীয় একটা প্লেয়ারে খুলে কিছুটা নামিয়ে রাখা: সময় হলে সাথে সাথে বাজে */
    void prepareNext(Music.Track n, Uri u, java.util.Map<String, String> headers) {
        if (self == null || videoMode || n != upcoming() || nextTrack == n) return;
        dropNext();
        final int gen = ++nextGen;
        final long t0 = System.currentTimeMillis();
        try {
            MediaPlayer p = new MediaPlayer();
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            p.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            if (headers != null && !headers.isEmpty()) p.setDataSource(this, u, headers); else p.setDataSource(this, u);
            p.setOnPreparedListener(m -> {
                if (gen != nextGen) return;
                nextReady = true;
                android.util.Log.i(Music.TAG, "MUSIC next buffered in " + (System.currentTimeMillis() - t0) + "ms id=" + n.id);
            });
            p.setOnErrorListener((m, w, e) -> {
                if (gen == nextGen) { android.util.Log.w(Music.TAG, "MUSIC next buffer failed what=" + w); forget(n); dropNext(); }
                return true;
            });
            nextMp = p;
            nextTrack = n;
            p.prepareAsync();
        } catch (Exception e) { android.util.Log.w(Music.TAG, "MUSIC next buffer failed: " + e); dropNext(); }
    }

    static void dropNext() {
        nextGen++;
        nextReady = false;
        nextTrack = null;
        try { if (nextMp != null) { nextMp.reset(); nextMp.release(); } } catch (Exception ignored) { }
        nextMp = null;
    }

    /** তৈরি রাখা পরের গানে সাথে সাথে চলে যাওয়া (না পারলে false: তখন সাধারণভাবে খোঁজা) */
    boolean promoteNext() {
        final Music.Track n = nextTrack;
        if (!nextReady || nextMp == null || n == null || videoMode || n != upcoming()) return false;
        synchronized (queue) { int at = queue.indexOf(n); if (at < 0) return false; index = at; }
        MediaPlayer old = mp;
        mp = nextMp;
        nextMp = null;
        nextTrack = null;
        nextReady = false;
        nextGen++;
        final int token = ++loadToken;
        loadStart = System.currentTimeMillis();
        try { if (old != null) { old.reset(); old.release(); } } catch (Exception ignored) { }
        prepared = true;
        loading = false;
        error = null;
        altTried = false;
        art = null;
        name = n.title;
        listen(mp, n, token, 0);
        if (focus()) mp.start();
        applySpeed();
        noisy(true);
        loadArt(n);
        notifyNow();
        updateSession();
        if (!n.isLocal()) History.add(History.PLAY, n.title, n.url, n.artist, n.thumb);
        android.util.Log.i(Music.TAG, "PLAYER playing id=" + n.id + " video=false waited=" + (System.currentTimeMillis() - loadStart) + "ms ready=1");
        h.removeCallbacks(prefetchR);
        h.postDelayed(prefetchR, 2500);
        return true;
    }

    static boolean autoplay() { return Hub.app.getSharedPreferences("music", 0).getBoolean("autoplay", true); }
    static void autoplay(boolean on) { Hub.app.getSharedPreferences("music", 0).edit().putBoolean("autoplay", on).apply(); }

    /** তালিকার শেষ গানে পৌঁছালে YouTube Music-এর মতো একই রকম গান যোগ হয় (সেটিংয়ে বন্ধ করা যায়) */
    void similar() {
        final Music.Track last = current();
        if (last == null || !autoplay() || videoMode || PrefsX.repeat() != 0 || last.isLocal() || last.id.length() != 11) return;
        final int token = loadToken;
        new Thread(() -> {
            try {
                ArrayList<Music.Track> more = MusicWeb.radio(last.id);
                h.post(() -> {
                    if (token != loadToken || self == null) return;
                    synchronized (queue) {
                        if (index + 1 < queue.size()) return;
                        java.util.HashSet<String> have = new java.util.HashSet<>();
                        for (Music.Track t : queue) have.add(MusicIndex.norm(t.title));
                        for (Music.Track t : more) if (have.add(MusicIndex.norm(t.title))) queue.add(t);
                    }
                    h.postDelayed(prefetchR, 800);
                });
            } catch (Throwable e) { android.util.Log.w(Music.TAG, "MUSIC radio failed: " + e.getMessage()); }
        }, "player-radio").start();
    }

    /** তালিকা থেকে একটা গান সরানো (এখনকারটা নয়) */
    static void remove(int at) {
        synchronized (queue) {
            if (at < 0 || at >= queue.size() || at == index) return;
            queue.remove(at);
            if (at < index) index--;
        }
        if (self != null) { self.h.removeCallbacks(self.prefetchR); self.h.postDelayed(self.prefetchR, 800); }
    }

    /** তালিকায় একটা গান অন্য জায়গায় নেওয়া */
    static void move(int from, int to) {
        synchronized (queue) {
            if (from < 0 || from >= queue.size() || to < 0 || to >= queue.size() || from == to) return;
            Music.Track t = queue.remove(from);
            queue.add(to, t);
            if (index == from) index = to;
            else if (from < index && to >= index) index--;
            else if (from > index && to <= index) index++;
        }
        if (self != null) { self.h.removeCallbacks(self.prefetchR); self.h.postDelayed(self.prefetchR, 800); }
    }

    void goNext(boolean user) {
        if (promoteNext()) return;   // পরের গান আগে থেকেই তৈরি: অপেক্ষা ছাড়াই
        synchronized (queue) {
            if (queue.isEmpty()) return;
            if (index + 1 < queue.size()) index++;
            else if (PrefsX.repeat() == 1 || user) index = 0;
            else { pause(); seekTo(0); notifyNow(); return; }
        }
        load();
    }

    void goPrev() {
        if (position() > 5000) { seekTo(0); return; }
        synchronized (queue) {
            if (queue.isEmpty()) return;
            index = index > 0 ? index - 1 : queue.size() - 1;
        }
        load();
    }

    void pause() {
        try { if (mp != null && prepared && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        notifyNow();
        updateSession();
    }

    void resume() {
        if (mp == null || !prepared) { if (current() != null && !loading) load(); return; }
        try { if (focus()) mp.start(); applySpeed(); } catch (Exception ignored) { }
        notifyNow();
        updateSession();
    }

    // ---------------- শব্দের অধিকার (কল এলে থামা) আর হেডফোন খুলে গেলে থামা ----------------

    final AudioManager.OnAudioFocusChangeListener focusL = f -> {
        if (f == AudioManager.AUDIOFOCUS_LOSS) { pausedByFocus = false; pause(); }
        else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (playing()) { pausedByFocus = true; pause(); } }
        else if (f == AudioManager.AUDIOFOCUS_GAIN && pausedByFocus) { pausedByFocus = false; resume(); }
    };

    @SuppressWarnings("deprecation")
    boolean focus() {
        try {
            int r;
            if (Build.VERSION.SDK_INT >= 26) {
                if (focusReq == null) focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(focusL).build();
                r = am.requestAudioFocus(focusReq);
            } else r = am.requestAudioFocus(focusL, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            return r != AudioManager.AUDIOFOCUS_REQUEST_FAILED;
        } catch (Exception e) { return true; }
    }

    final BroadcastReceiver noisyR = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }
    };

    void noisy(boolean on) {
        if (on == noisyOn) return;
        try {
            if (on) registerReceiver(noisyR, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            else unregisterReceiver(noisyR);
            noisyOn = on;
        } catch (Exception ignored) { }
    }

    // ---------------- স্লিপ টাইমার ----------------

    final Runnable sleepR = () -> {
        if (sleepAt > 0 && System.currentTimeMillis() >= sleepAt - 500) { sleepAt = 0; pause(); }
    };

    void scheduleSleep() {
        h.removeCallbacks(sleepR);
        if (sleepAt > 0) h.postDelayed(sleepR, Math.max(1000, sleepAt - System.currentTimeMillis()));
    }

    // ---------------- নোটিফিকেশন আর লক স্ক্রিন ----------------

    void loadArt(Music.Track t) {
        if (t.thumb == null || t.thumb.isEmpty()) return;
        final String want = t.key();
        Img.get(t.thumb, b -> {
            Music.Track c = current();
            if (c != null && c.key().equals(want)) { art = b; notifyNow(); updateSession(); }
        });
    }

    void updateSession() {
        if (session == null) return;
        Music.Track t = current();
        try {
            MediaMetadata.Builder m = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, t == null ? "" : t.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, t == null ? "" : t.artist)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration());
            if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
            session.setMetadata(m.build());
            int st = loading ? PlaybackState.STATE_BUFFERING : playing() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                            | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                    .setState(st, position(), playing() ? PrefsX.speed() : 0f).build());
        } catch (Exception ignored) { }
    }

    PendingIntent svc(String act, int code) {
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(this, code, new Intent(this, PlayerService.class).setAction(act), fl);
    }

    Notification.Action act(int icon, String label, PendingIntent pi) {
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), label, pi).build();
    }

    Notification build() {
        boolean pl = playing();
        Music.Track t = current();
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Intent oi = new Intent(this, t != null && !t.isLocal() ? NowPlayingActivity.class : MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent open = PendingIntent.getActivity(this, 13, oi, fl);
        String sub = loading ? T.s("mu_loading") : error != null ? error : (t != null && !t.artist.isEmpty() ? t.artist : T.s("ch_player"));
        Notification.Builder b = DownloadService.builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_smartdm)
                .setContentTitle(t == null ? name : t.title)
                .setContentText(sub)
                .setContentIntent(open)
                .setDeleteIntent(svc(ACT_STOP, 15))
                .setOngoing(pl)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(act(R.drawable.ic_n_prev, T.s("mu_prev"), svc(ACT_PREV, 16)))
                .addAction(act(pl ? R.drawable.ic_n_pause : R.drawable.ic_n_play, pl ? T.s("pause") : T.s("play"), svc(ACT_TOGGLE, 11)))
                .addAction(act(R.drawable.ic_n_next, T.s("mu_next"), svc(ACT_NEXT, 17)))
                .addAction(act(R.drawable.ic_n_close, T.s("cancel"), svc(ACT_STOP, 12)));
        if (art != null) b.setLargeIcon(art);
        if (session != null) b.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    void notifyNow() { try { getSystemService(NotificationManager.class).notify(ID, build()); } catch (Exception ignored) { } }

    static void release() {
        prepared = false;
        try { if (mp != null) { mp.reset(); mp.release(); } } catch (Exception ignored) { }
        mp = null;
    }

    @SuppressWarnings("deprecation")
    void stopAll() {
        loadToken++;
        release();
        dropNext();
        loading = false;
        noisy(false);
        h.removeCallbacks(sleepR);
        sleepAt = 0;
        try { if (Build.VERSION.SDK_INT >= 26 && focusReq != null) am.abandonAudioFocusRequest(focusReq); else am.abandonAudioFocus(focusL); } catch (Exception ignored) { }
        synchronized (queue) { queue.clear(); index = -1; }
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        release();
        dropNext();
        noisy(false);
        try { if (session != null) session.release(); } catch (Exception ignored) { }
        self = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
