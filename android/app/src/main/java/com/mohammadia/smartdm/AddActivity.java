package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoFormat;
import com.yausername.youtubedl_android.mapper.VideoInfo;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/** নতুন ডাউনলোড যোগ করা: লিংক বসানো বা অন্য অ্যাপ থেকে Share করা */
public class AddActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    EditText urlBox, nameBox;
    LinearLayout result, actions, qualityBox, startBtn;
    TextView msg;
    ProgressBar spin;
    String ua, referer, cookies, mimeHint;
    boolean forceFile, autostart;
    int job;

    // যাচাইয়ের ফল
    boolean isVideo, isLive, isTorrent;
    Engine.Probe probe;
    VideoInfo info;
    String quality = "best";
    boolean subs;   // সাবটাইটেলও নামানো
    String saveDir = Prefs.saveDir();   // এই ডাউনলোডটা কোথায় যাবে
    LinearLayout folderRow;
    TextView folderText;
    LinearLayout pcRow;   // যুক্ত পিসিতে পাঠানোর বোতাম
    final ArrayList<TextView> qChips = new ArrayList<>();
    final ArrayList<String> qKeys = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        build();
        handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handle(i); }

    void handle(Intent i) {
        String url = i.getStringExtra("url");
        if (url == null && Intent.ACTION_SEND.equals(i.getAction())) {
            String txt = i.getStringExtra(Intent.EXTRA_TEXT);
            if (LinkList.all(txt).size() > 1) { urlBox.setText(txt); analyze(); return; }
            url = Sites.extract(txt);
            int mg = txt == null ? -1 : txt.indexOf("magnet:?");
            if (mg >= 0) url = txt.substring(mg).split("\\s+")[0];
            if (url == null && txt != null) { msg(T.s("no_link_in_share"), Pal.red); urlBox.setText(txt); return; }
        }
        // ম্যাগনেট লিংকে চাপলে বা ফাইল ম্যানেজার থেকে .torrent খুললে
        if (url == null && Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            android.net.Uri d = i.getData();
            url = "magnet".equals(d.getScheme()) ? d.toString() : copyTorrent(d);
        }
        ua = i.getStringExtra("ua");
        referer = i.getStringExtra("referer");
        cookies = i.getStringExtra("cookies");
        mimeHint = i.getStringExtra("mime");
        forceFile = i.getBooleanExtra("file", false);
        autostart = MainActivity.debuggable(this) && i.getBooleanExtra("test_autostart", false);
        String nm = i.getStringExtra("name");
        if (nm != null) nameBox.setText(nm);
        if (url != null) {
            urlBox.setText(url);
            analyze();
        } else {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null) {
                    String u = Sites.extract(cd.getItemAt(0).getText().toString());
                    if (u != null) urlBox.setText(u);
                }
            } catch (Exception ignored) { }
        }
    }

    Cut cutUi;
    TrackPick tracks;
    volatile org.json.JSONObject tracksJson;

    void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x99000000);
        root.setOnClickListener(v -> finish());

        LinearLayout sheet = Ui.col(this);
        sheet.setBackground(Ui.round(Pal.bg2, 26, Pal.stroke, 1));
        sheet.setPadding(Ui.dp(18), Ui.dp(14), Ui.dp(18), Ui.dp(20));
        sheet.setClickable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(sheet);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        sp.setMargins(Ui.dp(8), Ui.dp(40), Ui.dp(8), Ui.dp(8));
        root.addView(sv, sp);

        View grip = new View(this);
        grip.setBackground(Ui.round(Pal.stroke, 3));
        LinearLayout.LayoutParams gp = Ui.lp(Ui.dp(42), Ui.dp(5));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = Ui.dp(10);
        sheet.addView(grip, gp);

        LinearLayout top = Ui.row(this);
        ImageView logo = new ImageView(this);
        try { logo.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName())); } catch (Exception ignored) { }
        top.addView(logo, Ui.lp(Ui.dp(32), Ui.dp(32)));
        top.addView(Ui.one(this, T.s("new_download"), 18, Pal.text, true), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        top.addView(Ui.iconBtn(this, Icon.CLOSE, Pal.sub, 38, v -> finish()));
        sheet.addView(top, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 12));

        LinearLayout ur = Ui.row(this);
        urlBox = new EditText(this);
        urlBox.setHint(T.s("url_hint"));
        urlBox.setHintTextColor(Pal.muted);
        urlBox.setTextColor(Pal.text);
        urlBox.setTextSize(14);
        urlBox.setMaxLines(3);
        urlBox.setInputType(InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        urlBox.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlBox.setBackground(Ui.round(Pal.card2, 14, Pal.stroke, 1));
        urlBox.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        ur.addView(urlBox, Ui.lpw(1));
        ur.addView(Ui.iconBtn(this, Icon.COPY, Pal.accent, 44, v -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0) urlBox.setText(cd.getItemAt(0).coerceToText(this));
                analyze();
            } catch (Exception ignored) { }
        }), Ui.margins(Ui.lp(Ui.dp(44), Ui.dp(44)), 6, 0, 0, 0));
        sheet.addView(ur);
        sheet.addView(Ui.text(this, T.s("share_hint"), 12, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 6, 0, 10));

        sheet.addView(Ui.button(this, Icon.LINK, T.s("check_link"), 2, v -> analyze()), Ui.lp(Ui.MATCH, Ui.WRAP));
        sheet.addView(Ui.button(this, Icon.FOLDER, T.s("ll_from_file"), 2, v -> LinkList.pickFile(this)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));
        sheet.addView(Ui.button(this, Icon.LINK, T.s("gd_bt_file"), 2, v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(pick, PICK_TORRENT); } catch (Exception e) { msg(T.s("rs_no_picker"), Pal.red); }
        }), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 8, 0, 0));

        LinearLayout mr = Ui.row(this);
        spin = new ProgressBar(this);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        spin.setVisibility(View.GONE);
        mr.addView(spin, Ui.margins(Ui.lp(Ui.dp(22), Ui.dp(22)), 0, 0, 10, 0));
        msg = Ui.text(this, "", 13.5f, Pal.sub, false);
        mr.addView(msg, Ui.lpw(1));
        sheet.addView(mr, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 12, 0, 0));

        result = Ui.col(this);
        sheet.addView(result, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));

        nameBox = new EditText(this);
        nameBox.setSingleLine(true);
        nameBox.setTextColor(Pal.text);
        nameBox.setTextSize(14);
        nameBox.setHint(T.s("file_name"));
        nameBox.setHintTextColor(Pal.muted);
        nameBox.setBackground(Ui.round(Pal.card2, 12, Pal.stroke, 1));
        nameBox.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));

        qualityBox = Ui.col(this);

        folderRow = Ui.row(this);
        folderRow.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        folderRow.setBackground(Ui.round(Pal.card2, 12, Pal.stroke, 1));
        folderRow.addView(Ui.icon(this, Icon.FOLDER, Pal.accent, 20));
        folderText = Ui.one(this, "", 13, Pal.text, false);
        folderRow.addView(folderText, Ui.margins(Ui.lpw(1), 8, 0, 8, 0));
        folderRow.addView(Ui.one(this, T.s("sv_change"), 13, Pal.accent, true));
        Ui.press(folderRow, 12);
        folderRow.setOnClickListener(v -> SaveDir.choose(this, saveDir, this::setSaveDir));
        folderRow.setVisibility(View.GONE);
        sheet.addView(folderRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 14, 0, 0));
        setSaveDir(saveDir);

        actions = Ui.row(this);
        startBtn = Ui.button(this, Icon.DOWNLOAD, T.s("start_download"), 0, v -> start(true));
        actions.addView(startBtn, Ui.lpw(1.4f));
        actions.addView(Ui.button(this, Icon.QUEUE, T.s("later"), 2, v -> start(false)), Ui.margins(Ui.lpw(1), 10, 0, 0, 0));
        actions.setVisibility(View.GONE);
        sheet.addView(actions, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 16, 0, 0));
        pcRow = Ui.row(this);
        pcRow.addView(Ui.button(this, Icon.FWD, T.s("pc_send"), 2, v -> sendToPc()), Ui.lpw(1));
        pcRow.setVisibility(View.GONE);
        sheet.addView(pcRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));

        setContentView(root);
        getWindow().setStatusBarColor(0x00000000);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_TORRENT && res == RESULT_OK && data != null && data.getData() != null) {
            String f = copyTorrent(data.getData());
            if (f != null) { urlBox.setText(f); analyze(); } else msg(T.s("bad_link"), Pal.red);
        }
        if (req == SaveDir.REQ && res == RESULT_OK) {
            String t = SaveDir.accept(this, data);
            if (t != null) setSaveDir(t);
        }
        if (req == LinkList.PICK && res == RESULT_OK && data != null && data.getData() != null) LinkList.onPicked(this, data.getData());
    }

    void setSaveDir(String tree) {
        saveDir = tree;
        folderText.setText(T.f("sv_to", SaveDir.label(tree)));
    }

    void showActions() {
        ((TextView) startBtn.getChildAt(1)).setText(T.s(isLive ? "gd_live_start" : "start_download"));
        actions.setVisibility(View.VISIBLE);
        folderRow.setVisibility(View.VISIBLE);
    }

    void msg(String s, int color) {
        msg.setText(s);
        msg.setTextColor(color);
        msg.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void busy(boolean b) { spin.setVisibility(b ? View.VISIBLE : View.GONE); }

    void analyze() {
        String raw = urlBox.getText().toString().trim();
        java.util.ArrayList<String> many = raw.startsWith("magnet:?") ? new java.util.ArrayList<>() : LinkList.all(raw);   // একসাথে অনেক লিংক (LinkList.java)
        if (many.size() > 1) { LinkList.show(this, many); return; }
        boolean local = raw.startsWith("/") && TorrentJob.isTorrent(raw);
        String found = raw.startsWith("magnet:?") || local ? raw : Sites.extract(raw);
        if (found == null) { msg(T.s("bad_link"), Pal.red); return; }
        final String paper = forceFile ? null : Links.arxivId(found);   // arXiv-এর পাতা হলে সরাসরি PDF
        final String url = paper != null ? Links.arxivPdf(paper) : found;
        if (!url.equals(raw)) urlBox.setText(url);
        final int my = ++job;
        result.removeAllViews();
        actions.setVisibility(View.GONE);
        folderRow.setVisibility(View.GONE);
        info = null; probe = null; cutUi = null; tracks = null;
        busy(true);
        isLive = false; isTorrent = false;
        boolean video = !forceFile && (Sites.isVideoSite(url) || LiveJob.isM3u8(url));
        pcRow.setVisibility(View.GONE);
        if (Links.isFtp(url) || !forceFile && (TorrentJob.isTorrent(url) || TorrentJob.MIME.equals(mimeHint))) { showTorrent(url); return; }
        if (video && Playlist.only(url)) { Playlist.show(this, my, url); return; }   // শুধু প্লেলিস্টের লিংক
        msg(video ? T.f("checking_video", Sites.siteName(url)) : T.s("checking_link"), Pal.sub);
        new Thread(() -> {
            try {
                if (video) { fetchVideo(my, url); return; }
                Engine.Probe p = Engine.probe(url, ua, referer, cookies);
                String m = p.mime == null ? "" : p.mime.toLowerCase(Locale.ROOT);
                if (!forceFile && m.startsWith("text/html")) {
                    // সাধারণ ওয়েবপেজ: ভেতরে ভিডিও আছে কিনা yt-dlp দিয়ে দেখি
                    post(my, () -> msg(T.s("checking_page"), Pal.sub));
                    try { fetchVideo(my, url); return; } catch (Throwable ignored) { }
                }
                if (paper != null) p.name = Links.paperName(paper);
                post(my, () -> showFile(p));
            } catch (Throwable e) {
                post(my, () -> { busy(false); msg(T.s("check_failed") + ": " + Engine.friendly(e instanceof Exception ? (Exception) e : new Exception(e)), Pal.red); });
            }
        }).start();
    }

    void post(int my, Runnable r) { h.post(() -> { if (my == job && !isFinishing()) r.run(); }); }

    void fetchVideo(int my, String url) throws Exception {
        if (!Hub.ytDone) post(my, () -> msg(T.s("yt_loading"), Pal.sub));
        if (!Hub.waitYt(120_000)) {
            String e = Hub.ytError;
            post(my, () -> { busy(false); msg(T.s("err_yt_init") + (e != null ? ": " + e : ""), Pal.red); });
            return;
        }
        try {
            YoutubeDLRequest r = new YoutubeDLRequest(url);
            r.addOption("--no-playlist");
            if (referer != null && !referer.isEmpty()) r.addOption("--referer", referer);
            VideoX.infoCookies(r, url);
            // একই অনুরোধে অডিও আর সাবটাইটেলের ভাষার তালিকাও ফাইলে লিখিয়ে নেওয়া
            java.io.File tf = new java.io.File(getCacheDir(), "tracks-" + my + ".json");
            tf.delete();
            r.addCommands(java.util.Arrays.asList("--print-to-file", "%(.{subtitles,automatic_captions,formats})j", tf.getAbsolutePath()));
            VideoInfo vi = YoutubeDL.getInstance().getInfo(r);
            tracksJson = readJson(tf);
            android.util.Log.i("SmartDM", "INFO ok url=" + url + " title=" + vi.getTitle() + " formats=" + (vi.getFormats() == null ? 0 : vi.getFormats().size()));
            Bitmap thumb = loadThumb(vi.getThumbnail());
            String stream = vi.getRequestedFormats() != null && !vi.getRequestedFormats().isEmpty() ? vi.getRequestedFormats().get(0).getUrl() : vi.getUrl();
            if (LiveJob.isM3u8(url)) stream = url;
            boolean live = vi.getDuration() == 0 && stream != null && stream.contains(".m3u8") && LiveJob.isLivePlaylist(stream, referer, cookies);
            post(my, () -> { isLive = live; showVideo(url, vi, thumb); });
        } catch (Throwable e) {
            String m = VideoJob.friendly(e);
            android.util.Log.w("SmartDM", "INFO failed url=" + url + " error=" + m + " raw=" + String.valueOf(e.getMessage()).replace('\n', ' '));
            post(my, () -> {
                busy(false);
                msg(m, Pal.red);
                // ভিডিও না পেলেও সরাসরি ফাইল হিসেবে চেষ্টা করার সুযোগ
                result.removeAllViews();
                result.addView(Ui.button(this, Icon.DOWNLOAD, T.s("try_as_file"), 2, v -> { forceFile = true; analyze(); }), Ui.lp(Ui.MATCH, Ui.WRAP));
            });
        }
    }

    static org.json.JSONObject readJson(java.io.File f) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"))) {
            String line = r.readLine();
            return line == null ? null : new org.json.JSONObject(line);
        } catch (Exception e) { return null; }
        finally { f.delete(); }
    }

    static Bitmap loadThumb(String u) {
        if (u == null || u.isEmpty()) return null;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", Engine.UA);
            try (InputStream in = c.getInputStream()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2;
                return BitmapFactory.decodeStream(in, null, o);
            } finally { c.disconnect(); }
        } catch (Exception e) { return null; }
    }

    void showFile(Engine.Probe p) {
        busy(false);
        probe = p;
        isVideo = false;
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        LinearLayout r = Ui.row(this);
        Item tmp = new Item();
        tmp.name = p.name;
        r.addView(Ui.badge(this, tmp.ext(), 48));
        LinearLayout c = Ui.col(this);
        c.addView(Ui.one(this, p.name, 15, Pal.text, true));
        String line = (p.total > 0 ? Fmt.size(p.total) : T.s("size_unknown")) + "  •  " + (p.resumable ? T.s("resumable") : T.s("not_resumable"));
        c.addView(Ui.one(this, line, 12.5f, p.resumable ? Pal.green : Pal.amber, false));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 0, 0));
        card.addView(r);
        result.addView(card);
        if (nameBox.getParent() != null) ((LinearLayout) nameBox.getParent()).removeView(nameBox);
        if (nameBox.getText().length() == 0 || nameBox.getText().toString().equals("download")) nameBox.setText(p.name);
        result.addView(Ui.one(this, T.s("save_as"), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 12, 0, 6));
        result.addView(nameBox);
        result.addView(Ui.one(this, T.f("will_use_conns", p.resumable ? Prefs.conns() : 1), 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 8, 0, 0));
        String u = urlBox.getText().toString().trim();
        msg(Hub.duplicate(u) ? T.s("duplicate") : bigOnMobile(p.total), Pal.amber);
        if (p.resumable && p.name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            result.addView(Ui.button(this, Icon.QUEUE, T.s("gd_zip_show"), 2, v -> GdUi.pickZip(this, u)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        }
        showActions();
        pcRow.setVisibility(PcLink.addr().isEmpty() ? View.GONE : View.VISIBLE);
        if (autostart) { if (getIntent().getBooleanExtra("test_zip", false)) GdUi.pickZip(this, u); else start(true); }
    }

    void showTorrent(String url) {
        busy(false);
        isTorrent = true;
        isVideo = false;
        result.removeAllViews();
        String n = url.startsWith("magnet:") ? TorrentJob.magnetName(url) : url.substring(url.lastIndexOf('/') + 1).replaceAll("(?i)\\.torrent.*$", "");
        boolean ftp = Links.isFtp(url);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.one(this, n.isEmpty() ? T.s(ftp ? "gd_ftp_title" : "gd_bt_title") : n, 15, Pal.text, true));
        if (!ftp) card.addView(Ui.text(this, T.s("gd_bt_note"), 12.5f, Pal.sub, false));
        result.addView(card);
        msg(Hub.duplicate(url) ? T.s("duplicate") : "", Pal.amber);
        showActions();
        if (autostart) start(true);
    }

    static final int PICK_TORRENT = 7441;

    /** বাছা .torrent ফাইল অ্যাপের নিজের ঘরে কপি করে তার ঠিকানা */
    String copyTorrent(android.net.Uri uri) {
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "torrents");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, System.currentTimeMillis() + ".torrent");
            try (InputStream in = getContentResolver().openInputStream(uri); java.io.OutputStream out = new java.io.FileOutputStream(f)) {
                byte[] b = new byte[65536];
                int k, all = 0;
                while ((k = in.read(b)) > 0) {
                    if ((all += k) > 20 * 1024 * 1024) throw new java.io.IOException("too big");
                    out.write(b, 0, k);
                }
            }
            return f.getAbsolutePath();
        } catch (Exception e) { return null; }
    }

    /** মোবাইল ডেটায় বড় ফাইল (১০০ MB-এর বেশি) হলে কত ডেটা যাবে তা জানানো */
    static String bigOnMobile(long size) {
        return size > 100L * 1024 * 1024 && !Hub.onWifi() ? T.f("big_mobile", Fmt.size(size)) : "";
    }

    void sendToPc() {
        String url = urlBox.getText().toString().trim();
        if (url.isEmpty()) return;
        String title = info != null ? info.getTitle() : (probe != null ? probe.name : "");
        boolean video = isVideo;
        busy(true);
        new Thread(() -> {
            String err = PcLink.send(url, title, video);
            h.post(() -> {
                busy(false);
                if (err == null) { Ui.toast(this, T.s("pc_sent")); finish(); }
                else msg(err, Pal.red);
            });
        }, "pc-send").start();
    }

    void showVideo(String url, VideoInfo vi, Bitmap thumb) {
        busy(false);
        info = vi;
        isVideo = true;
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.TOP);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Pal.card2, 10));
        if (thumb != null) iv.setImageBitmap(thumb); else iv.setImageDrawable(new Icon(Icon.VIDEO, Pal.muted));
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(10)); }
        });
        iv.setClipToOutline(true);
        r.addView(iv, Ui.lp(Ui.dp(112), Ui.dp(64)));
        LinearLayout c = Ui.col(this);
        TextView t = Ui.text(this, vi.getTitle() == null ? url : vi.getTitle(), 14.5f, Pal.text, true);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(t);
        String meta = Sites.siteName(url);
        if (vi.getUploader() != null) meta += " • " + vi.getUploader();
        if (vi.getDuration() > 0) meta += " • " + Fmt.dur(vi.getDuration());
        c.addView(Ui.one(this, meta, 12.5f, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 4, 0, 0));
        r.addView(c, Ui.margins(Ui.lpw(1), 12, 0, 0, 0));
        card.addView(r);
        result.addView(card);

        // মান বাছাই
        result.addView(Ui.one(this, T.s("pick_quality"), 13, Pal.sub, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 14, 0, 8));
        qChips.clear(); qKeys.clear();
        LinearLayout qr = Ui.col(this);
        TreeMap<Integer, Long> heights = new TreeMap<>();
        long audioSize = 0;
        List<VideoFormat> fs = vi.getFormats();
        if (fs != null) {
            for (VideoFormat f : fs) {
                long sz = f.getFileSize() > 0 ? f.getFileSize() : f.getFileSizeApproximate();
                boolean hasV = f.getVcodec() != null && !"none".equals(f.getVcodec()) && f.getHeight() > 0;
                boolean hasA = f.getAcodec() != null && !"none".equals(f.getAcodec());
                if (hasV) {
                    int hh = norm(f.getHeight());
                    Long cur = heights.get(hh);
                    if (cur == null || sz > cur) heights.put(hh, sz);
                } else if (hasA && sz > audioSize) audioSize = sz;
            }
        }
        long best = vi.getFileSize() > 0 ? vi.getFileSize() : vi.getFileSizeApproximate();
        String want = Prefs.quality();
        addQ(qr, "best", T.s("q_best") + (heights.isEmpty() ? "" : " (" + heights.lastKey() + "p)"), best > 0 ? best : (heights.isEmpty() ? 0 : heights.lastEntry().getValue() + audioSize));
        for (Integer hh : heights.descendingKeySet()) {
            if (hh < 144) continue;
            if (qKeys.size() >= 6) break;
            long s = heights.get(hh);
            addQ(qr, String.valueOf(hh), hh + "p", s > 0 ? s + audioSize : 0);
        }
        addQ(qr, "audio", T.s("q_audio_m4a"), audioSize);
        addQ(qr, "mp3", T.s("q_mp3"), audioSize);
        if (isLive) result.addView(Ui.text(this, T.s("gd_live_note"), 13, Pal.amber, false), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 2, 0, 0, 8));
        quality = qKeys.contains(want) ? want : "best";
        String tq = autostart ? getIntent().getStringExtra("test_quality") : null;
        if (tq != null) quality = tq;
        markQ();
        result.addView(qr);
        tracks = TrackPick.read(tracksJson);   // অডিওর ভাষা আর সাবটাইটেল (TrackPick.java)
        tracks.addTo(this, result);
        // সাবটাইটেলের তালিকা না পেলে বাংলা/ইংরেজির একটাই সুইচ
        subs = false;
        LinearLayout sr = Ui.row(this);
        sr.setPadding(Ui.dp(4), Ui.dp(6), 0, Ui.dp(2));
        sr.addView(Ui.text(this, T.f("subs_toggle", T.s("lang_bn") + " / " + T.s("lang_en")), 13.5f, Pal.text, false), Ui.lpw(1));
        sr.addView(Ui.toggle(this, false, (b, v) -> subs = v));
        if (!tracks.hasSubList()) result.addView(sr);
        cutUi = Cut.ui(this, vi.getDuration());   // শুধু একটা অংশ নামানো (Cut.java)
        result.addView(cutUi.view);
        String u = urlBox.getText().toString().trim();
        if (Playlist.any(u)) {   // ভিডিওটা কোনো প্লেলিস্টের ভেতরে
            final int my = job;
            result.addView(Ui.button(this, Icon.QUEUE, T.s("pl_check"), 2, v -> Playlist.show(this, my, u)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 10, 0, 0));
        }
        String big = bigOnMobile(best);
        msg(Hub.duplicate(u) ? T.s("duplicate") : !big.isEmpty() ? big : T.s("public_only"), Hub.duplicate(u) || !big.isEmpty() ? Pal.amber : Pal.sub);
        showActions();
        pcRow.setVisibility(PcLink.addr().isEmpty() ? View.GONE : View.VISIBLE);
        if (autostart) start(true);
    }

    static int norm(int h) {
        int[] std = {4320, 2160, 1440, 1080, 720, 480, 360, 240, 144};
        for (int s : std) if (h >= s * 0.9) return s;
        return h;
    }

    void addQ(LinearLayout parent, String key, String label, long size) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
        TextView l = Ui.one(this, label, 14.5f, Pal.text, false);
        r.addView(l, Ui.lpw(1));
        r.addView(Ui.one(this, size > 0 ? "~" + Fmt.size(size) : "", 13, Pal.sub, false));
        r.setTag(l);
        r.setOnClickListener(v -> { quality = key; markQ(); });
        parent.addView(r, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 0, 0, 6));
        qChips.add(l);
        qKeys.add(key);
    }

    void markQ() {
        for (int i = 0; i < qKeys.size(); i++) {
            boolean on = qKeys.get(i).equals(quality);
            TextView l = qChips.get(i);
            View row = (View) l.getParent();
            row.setBackground(on ? Ui.round(Pal.dark ? 0xFF0E2A33 : 0xFFE0F5FA, 12, Pal.accent, 1.4f) : Ui.round(Pal.card, 12, Pal.stroke, 1));
            Ui.press(row, 12);
            l.setTextColor(on ? Pal.accent : Pal.text);
            l.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    void start(boolean now) {
        String url = urlBox.getText().toString().trim();
        if (url.isEmpty()) return;
        Item it = new Item();
        it.url = url;
        it.ua = ua;
        it.referer = referer;
        it.cookies = cookies;
        it.conns = Prefs.conns();
        it.saveDir = saveDir;
        if (isTorrent) {
            it.kind = Item.KIND_TORRENT;
            String n = url.startsWith("magnet:") ? TorrentJob.magnetName(url) : url.substring(url.lastIndexOf('/') + 1).replaceAll("(?i)\\.torrent.*$", "");
            it.name = Store.clean(n.isEmpty() ? "torrent" : n);
        } else if (isLive && info != null) {
            it.kind = Item.KIND_LIVE;
            it.format = "mp3".equals(quality) || "audio".equals(quality) ? "best" : quality;
            it.site = Sites.siteName(url);
            it.thumbUrl = info.getThumbnail();
            it.name = Store.clean(info.getTitle() == null ? "live" : info.getTitle());
        } else if (isVideo && info != null) {
            it.kind = Item.KIND_VIDEO;
            boolean audioOnly = "audio".equals(quality) || "mp3".equals(quality);
            if (autostart && tracks != null) {   // ইমুলেটর পরীক্ষা
                if (getIntent().getStringExtra("test_alang") != null) tracks.audioLang = getIntent().getStringExtra("test_alang");
                if (getIntent().getStringExtra("test_subs") != null) tracks.chosen.add(getIntent().getStringExtra("test_subs"));
            }
            it.format = quality + (tracks != null ? tracks.token(audioOnly, subs) : subs && !audioOnly ? "|subs" : "");
            String cut = cutUi == null ? "" : cutUi.token();
            if (cut == null) { msg(T.s("cut_bad"), Pal.red); return; }
            it.format += cut;
            String tc = autostart ? getIntent().getStringExtra("test_cut") : null;
            if (tc != null && tc.matches("\\d+-\\d+")) it.format += "|cut=" + tc;
            it.site = Sites.siteName(url);
            it.thumbUrl = info.getThumbnail();
            String title = info.getTitle() == null ? "video" : info.getTitle();
            it.name = Store.clean(title) + ("mp3".equals(quality) ? ".mp3" : "audio".equals(quality) ? ".m4a" : ".mp4");
        } else if (probe != null) {
            it.kind = Item.KIND_FILE;
            String n = nameBox.getText().toString().trim();
            it.name = Store.clean(n.isEmpty() ? probe.name : n);
            it.total = probe.total;
            it.mime = probe.mime != null ? probe.mime : mimeHint;
        } else return;
        if (autostart) {
            int kb = getIntent().getIntExtra("test_limit_kb", 0);
            if (kb > 0) it.limit = kb * 1024L;
        }
        it.status = now ? Item.QUEUED : Item.PAUSED;
        if (!now) it.stateText = T.s("st_paused");
        Hub.add(it);
        int stopAfter = autostart ? getIntent().getIntExtra("test_stop_ms", 0) : 0;   // ইমুলেটর পরীক্ষায় রেকর্ড নিজে থামানো
        if (stopAfter > 0) { final long added = it.id; Hub.h.postDelayed(() -> Hub.pause(added), stopAfter); }
        String relinkTo = autostart ? getIntent().getStringExtra("test_relink") : null;
        if (relinkTo != null) { final long added = it.id; new Thread(() -> {
            try { Thread.sleep(stopAfter + 4000); } catch (InterruptedException ignored) { }
            String err = Hub.relink(added, relinkTo);
            android.util.Log.i("SmartDM", "RELINK " + (err == null ? "ok" : err));
        }).start(); }
        Prefs.lastClip(url);
        if (now) startActivity(new Intent(this, DetailActivity.class).putExtra("id", it.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        else Ui.toast(this, T.s("added_queue"));
        finish();
    }
}
