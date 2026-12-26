package com.mohammadia.smartdm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.widget.ImageView;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.LinkedHashSet;
import java.util.Locale;

/**
 * ভেতরের ব্রাউজার: পেজ খুলে ভিডিও বা ফাইল ধরে SmartDM-এ পাঠায়।
 * ঠিকানার বার উপরে বা নিচে, পুরো বা ছোট; হিস্টরি; YouTube-এ বিজ্ঞাপন টপকানো আর "পেছনে চালান"।
 */
public class TabBrowser {
    static final String DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    final Activity a;
    final LinearLayout view;
    LinearLayout bar, fabs;
    WebView web;
    EditText addr;
    ProgressBar prog;
    TextView grab, bgPlay;
    FrameLayout page;
    final LinkedHashSet<String> media = new LinkedHashSet<>();
    String home, mobileUa;

    // অ্যাপের মতো চেহারা, বার লুকানো, পুরো পর্দা, ভাসমান ভিডিও
    LinearLayout head, appBar;
    FrameLayout splash, fullBox;
    View custom;
    WebChromeClient.CustomViewCallback customCb;
    String[] tile;              // এখন খোলা সাইটটা শুরুর পাতার কোনটা
    int appColor;
    boolean forceAddr, barsHidden, fullScreen, inPip;
    int scrollAcc;
    volatile boolean playing;   // পাতায় ভিডিও চলছে কিনা (পাতার স্ক্রিপ্ট জানায়)
    volatile int vw = 16, vh = 9;

    /** পাতার স্ক্রিপ্ট শুধু ভিডিও চলছে কিনা আর তার মাপ জানাতে পারে, আর কিছু না */
    /** এখন যে সাইটের পাতা খোলা (বিজ্ঞাপন আটকানোর সময় পেছনের থ্রেড থেকে পড়া হয়) */
    volatile String pageHost = "";

    final class Bridge {
        @JavascriptInterface public void state(boolean p, int w, int h) {
            playing = p;
            if (w > 0 && h > 0) { vw = w; vh = h; }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    public TabBrowser(Activity a) {
        this.a = a;
        view = Ui.col(a);
        bar = buildBar();
        prog = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        prog.setProgressTintList(android.content.res.ColorStateList.valueOf(Pal.accent));

        page = new FrameLayout(a);
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(!PrefsX.adblock());   // হঠাৎ খুলে যাওয়া বিজ্ঞাপনের জানালা বন্ধ
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        mobileUa = s.getUserAgentString();
        if (PrefsX.desktop()) s.setUserAgentString(DESKTOP_UA);
        web.addJavascriptInterface(new Bridge(), "SmartDMBridge");
        CookieManager.getInstance().setAcceptCookie(true);
        web.setBackgroundColor(Pal.bg);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                prog.setProgress(p);
                prog.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
                if (p > 30) { ytScript(); pageScript(); }
                if (p >= 80) hideSplash();
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { showCustom(v, cb); }
            @Override public void onHideCustomView() { exitCustom(false); }
            @Override public void onReceivedTitle(WebView v, String title) { History.title(v.getUrl(), title); }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("smartdm://search")) { SearchActivity.open(a, r.getUrl().getQueryParameter("q")); return true; }   // ভেতরের খোঁজ
                if (u.startsWith("smartdm://music")) { if (a instanceof MainActivity) ((MainActivity) a).select(4); return true; }
                if (u.startsWith("magnet:?")) { openTorrent(u); return true; }   // ম্যাগনেট সোজা SmartDM-এ
                if (AdBlock.blockNav(u, r.hasGesture(), pageHost)) return true;   // বিজ্ঞাপনের পাতায় চলে যাওয়া আটকানো
                if (u.startsWith("http://") || u.startsWith("https://")) {
                    if (r.hasGesture() && TorrentJob.isTorrent(u)) { openTorrent(u); return true; }   // কিছু সার্ভার .torrent-কে লেখা হিসেবে দেখায়
                    String cur = v.getUrl();
                    if (cur != null && cur.startsWith("https://smartdm.local")) { forceAddr = false; showSplash(Sites.tileFor(u)); }   // শুরুর পাতা থেকে সাইট খুললে অ্যাপের মতো শুরু
                    return false;
                }
                try { a.startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) {
                pageHost = url == null ? "" : Sites.host(url);
                media.clear();
                // যে পাতা নিজের রং দেয় না (যেমন ফাইলের তালিকা), অন্ধকার থিমে তার কালো লেখা যেন হারিয়ে না যায়
                if (url != null && url.startsWith("http")) v.setBackgroundColor(url.startsWith("https://smartdm.local") ? Pal.bg : Color.WHITE);
                if (url != null && !url.startsWith("data:") && !url.startsWith("about:") && !url.startsWith("https://smartdm.local")) addr.setText(url);
                playing = false;
                updateHead(url);
                updateGrab();
            }
            @Override public void onPageFinished(WebView v, String url) { updateGrab(); ytScript(); pageScript(); themeColor(); hideSplash(); }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                if (url != null && url.startsWith("http")) pageHost = Sites.host(url);
                // YouTube-এর মতো সাইট পাতা না বদলে ঠিকানা বদলায়, তাই এখানে হিস্টরি আর বোতাম ঠিক করা
                if (url != null && !url.startsWith("https://smartdm.local") && !url.startsWith("about:") && !url.startsWith("data:")) {
                    if (!addr.hasFocus()) addr.setText(url);
                    History.add(History.WEB, v.getTitle(), url, null, null);
                }
                updateHead(url);
                updateGrab();
                ytScript();
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                WebResourceResponse ad = AdBlock.check(u, pageHost);   // বিজ্ঞাপন আটকানো (AdBlock.java); YouTube-এর পাতায় নয়
                if (ad != null) return ad;
                String low = u.toLowerCase(Locale.ROOT);
                int q = low.indexOf('?');
                String path = q > 0 ? low.substring(0, q) : low;
                if (path.endsWith(".mp4") || path.endsWith(".m3u8") || path.endsWith(".webm") || path.endsWith(".mp3") || path.endsWith(".m4a")) {
                    synchronized (media) { media.add(u); }
                    a.runOnUiThread(TabBrowser.this::updateGrab);
                }
                return null;
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) -> {
            Intent i = new Intent(a, AddActivity.class);
            i.putExtra("url", url);
            i.putExtra("ua", ua);
            i.putExtra("referer", web.getUrl());
            i.putExtra("cookies", CookieManager.getInstance().getCookie(url));
            String name = URLUtil.guessFileName(url, cd, mime);
            // .torrent ফাইল নয়, ভেতরের জিনিসটাই নামাতে হবে (যেমন Arch-এর ঠিকানা ".torrent" দিয়ে শেষ হয় না)
            boolean bt = TorrentJob.MIME.equals(mime) || TorrentJob.isTorrent(url) || name.endsWith(".torrent");
            if (!bt) i.putExtra("name", name);
            i.putExtra("mime", bt ? TorrentJob.MIME : mime);
            i.putExtra("file", !bt);
            a.startActivity(i);
        });
        page.addView(web, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        web.setOnScrollChangeListener((v, x, y, ox, oy) -> onScroll(y - oy, y));
        splash = new FrameLayout(a);
        splash.setVisibility(View.GONE);
        page.addView(splash, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ভাসমান বোতাম: নামান, আর YouTube-এ "পেছনে চালান"
        fabs = Ui.row(a);
        fabs.setGravity(Gravity.CENTER);
        bgPlay = fab(Icon.HEADPHONES, T.s("br_bg_play"), false);
        bgPlay.setOnClickListener(v -> playInBackground());
        fabs.addView(bgPlay, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 0, 10, 0));
        grab = fab(Icon.DOWNLOAD, "", true);
        grab.setOnClickListener(v -> grabPage());
        fabs.addView(grab);
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        gp.bottomMargin = Ui.dp(16);
        page.addView(fabs, gp);
        layout();
        loadHome();
    }

    TextView fab(int icon, String label, boolean main) {
        TextView t = Ui.one(a, label, 14.5f, main ? Pal.onAccent : 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(18), Ui.dp(12));
        t.setBackground(main ? Ui.grad(Pal.accent, Pal.dark ? 0xFF67E8F9 : 0xFF06B6D4, 26) : Ui.grad(0xFFDB2777, 0xFF7C3AED, 26));
        t.setCompoundDrawablePadding(Ui.dp(8));
        Icon di = new Icon(icon, main ? Pal.onAccent : 0xFFFFFFFF);
        di.setBounds(0, 0, Ui.dp(20), Ui.dp(20));
        t.setCompoundDrawables(di, null, null, null);
        t.setElevation(Ui.dp(6));
        Ui.press(t, 26);
        return t;
    }

    /** ঠিকানার বার: পুরো (পেছনে, সামনে, ঠিকানা, হোম, রিফ্রেশ, মেনু) বা ছোট (ঠিকানা আর মেনু) */
    LinearLayout buildBar() {
        LinearLayout b = Ui.row(a);
        b.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(6), Ui.dp(7));
        b.setBackgroundColor(Pal.dark ? Pal.bg2 : Pal.card);
        boolean compact = PrefsX.barCompact();
        if (!compact) {
            b.addView(Ui.iconBtn(a, Icon.BACK, Pal.text, 38, v -> { if (web.canGoBack()) web.goBack(); }));
            b.addView(Ui.iconBtn(a, Icon.FWD, Pal.text, 38, v -> { if (web.canGoForward()) web.goForward(); }));
        }
        addr = new EditText(a);
        addr.setSingleLine(true);
        addr.setHint(T.s("addr_hint"));
        addr.setHintTextColor(Pal.muted);
        addr.setTextColor(Pal.text);
        addr.setTextSize(14);
        addr.setSelectAllOnFocus(true);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO);
        addr.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addr.setBackground(Ui.round(Pal.card2, 20, Pal.stroke, 1));
        addr.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        Icon gi = new Icon(Icon.GLOBE, Pal.muted);
        gi.setBounds(0, 0, Ui.dp(16), Ui.dp(16));
        addr.setCompoundDrawables(gi, null, null, null);
        addr.setCompoundDrawablePadding(Ui.dp(8));
        addr.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { go(addr.getText().toString()); return true; }
            return false;
        });
        b.addView(addr, Ui.margins(Ui.lpw(1), 4, 0, 4, 0));
        if (!compact) {
            b.addView(Ui.iconBtn(a, Icon.HOME, Pal.text, 38, v -> loadHome()));
            b.addView(Ui.iconBtn(a, Icon.REFRESH, Pal.text, 38, v -> web.reload()));
        }
        FrameLayout more = Ui.iconBtn(a, Icon.MORE, Pal.text, 38, null);
        more.setOnClickListener(this::menu);
        b.addView(more);
        return b;
    }

    /** বার উপরে না নিচে বসানো */
    void layout() {
        view.removeAllViews();
        LinearLayout.LayoutParams pp = Ui.lp(Ui.MATCH, 0);
        pp.weight = 1;
        if (head == null) head = Ui.col(a);
        if (head.getParent() != null) ((android.view.ViewGroup) head.getParent()).removeView(head);
        head.removeAllViews();
        head.addView(showingApp() ? appBar : bar);
        head.setVisibility(barsHidden ? View.GONE : View.VISIBLE);
        if (PrefsX.barBottom()) {
            view.addView(prog, Ui.lp(Ui.MATCH, Ui.dp(3)));
            view.addView(page, pp);
            view.addView(head);
        } else {
            view.addView(head);
            view.addView(prog, Ui.lp(Ui.MATCH, Ui.dp(3)));
            view.addView(page, pp);
        }
    }

    void rebuildBar() {
        String cur = addr == null ? "" : addr.getText().toString();
        if (bar.getParent() != null) ((android.view.ViewGroup) bar.getParent()).removeView(bar);
        bar = buildBar();
        addr.setText(cur);
        layout();
    }

    void menu(View anchor) {
        PopupMenu pm = new PopupMenu(a, anchor);
        boolean compact = PrefsX.barCompact();
        if (compact) {
            pm.getMenu().add(0, 1, 0, T.s("br_m_back"));
            pm.getMenu().add(0, 2, 1, T.s("br_m_fwd"));
            pm.getMenu().add(0, 3, 2, T.s("br_m_home"));
            pm.getMenu().add(0, 4, 3, T.s("br_m_reload"));
        }
        pm.getMenu().add(0, 5, 4, T.s("hi_title"));
        if (Music.ytId(web.getUrl()) != null) pm.getMenu().add(0, 6, 5, T.s("br_bg_play"));
        pm.getMenu().add(0, 7, 6, T.s(PrefsX.barBottom() ? "br_m_bar_top" : "br_m_bar_bottom"));
        pm.getMenu().add(0, 8, 7, T.s(compact ? "br_m_bar_full" : "br_m_bar_compact"));
        pm.getMenu().add(0, 9, 8, T.s(PrefsX.desktop() ? "br_m_mobile" : "br_m_desktop"));
        pm.getMenu().add(0, 10, 9, T.s("br_m_share"));
        pm.getMenu().add(0, 11, 10, T.s(fullScreen ? "br_m_full_exit" : "br_m_full"));
        if (showingApp()) pm.getMenu().add(0, 12, 11, T.s("br_m_address"));
        if (Pip.supported(a)) pm.getMenu().add(0, 13, 12, T.s("br_m_pip"));
        pm.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: if (web.canGoBack()) web.goBack(); break;
                case 2: if (web.canGoForward()) web.goForward(); break;
                case 3: loadHome(); break;
                case 4: web.reload(); break;
                case 5: a.startActivity(new Intent(a, HistoryActivity.class).putExtra("kind", History.WEB)); break;
                case 6: playInBackground(); break;
                case 7: PrefsX.barBottom(!PrefsX.barBottom()); layout(); break;
                case 8: PrefsX.barCompact(!PrefsX.barCompact()); rebuildBar(); break;
                case 9: desktop(!PrefsX.desktop()); break;
                case 10: share(); break;
                case 11: full(!fullScreen); break;
                case 12: forceAddr = true; layout(); addr.requestFocus(); break;
                case 13: if (playing) enterPip(); else Ui.toast(a, T.s("pip_no_video")); break;
            }
            return true;
        });
        pm.show();
    }

    void desktop(boolean on) {
        PrefsX.desktop(on);
        web.getSettings().setUserAgentString(on ? DESKTOP_UA : mobileUa);
        String u = web.getUrl();
        if (u != null && !u.startsWith("https://smartdm.local")) web.reload();
    }

    void share() {
        String u = web.getUrl();
        if (u == null || u.startsWith("https://smartdm.local")) return;
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, u);
        try { a.startActivity(Intent.createChooser(i, null)); } catch (Exception ignored) { }
    }

    // ---------------- শুরুর পাতা ----------------

    static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }

    void loadHome() {
        String bg = hex(Pal.bg), card = hex(Pal.card), tx = hex(Pal.text), sub = hex(Pal.sub), st = hex(Pal.stroke), ac = hex(Pal.accent), ac2 = hex(Pal.accent2);
        StringBuilder b = new StringBuilder();
        b.append("<html><head><meta name=viewport content='width=device-width,initial-scale=1'><style>")
                .append("*{box-sizing:border-box}body{margin:0;background:").append(bg).append(";color:").append(tx).append(";font-family:sans-serif;padding:18px 16px 90px}")
                .append(".hero{border-radius:24px;padding:22px 18px 18px;background:linear-gradient(135deg,").append(ac).append(",").append(ac2).append(" 60%,#7C3AED);color:#fff;box-shadow:0 10px 30px rgba(0,0,0,.25)}")
                .append(".hero h2{margin:0 0 4px;font-size:22px}.hero p{margin:0 0 14px;font-size:13.5px;opacity:.92;line-height:1.5}")
                .append("form{display:flex;gap:8px;margin:0}input{flex:1;min-width:0;font-size:15px;padding:13px 14px;border-radius:16px;border:0;background:rgba(255,255,255,.95);color:#0F172A;outline:0}")
                .append("button{border:0;border-radius:16px;padding:0 16px;font-size:15px;font-weight:bold;color:").append(ac2).append(";background:#fff}")
                .append("h3{font-size:15px;margin:22px 2px 10px;color:").append(tx).append("}")
                .append(".g{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}")
                .append("a.t{display:block;text-decoration:none;color:").append(tx).append(";background:").append(card).append(";border:1px solid ").append(st)
                .append(";border-radius:18px;padding:12px 2px 10px;text-align:center;font-size:11.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}")
                .append(".l{position:relative;width:44px;height:44px;border-radius:14px;margin:0 auto 7px;overflow:hidden;background:#fff;display:flex;align-items:center;justify-content:center}")
                .append(".l img{width:30px;height:30px}.l b{position:absolute;left:0;top:0;right:0;bottom:0;display:none;align-items:center;justify-content:center;color:#fff;font-size:19px}")
                .append(".m{display:flex;gap:12px;align-items:center;text-decoration:none;color:#fff;border-radius:20px;padding:14px 16px;margin-top:14px;background:linear-gradient(135deg,#7C3AED,#DB2777,#F97316)}")
                .append(".m div{flex:1}.m small{display:block;opacity:.92;font-size:12.5px;margin-top:2px}.m span{font-size:26px}")
                .append(".n{margin-top:22px;border-left:3px solid ").append(ac).append(";padding:6px 12px;color:").append(sub).append(";font-size:12.5px;line-height:1.6}")
                .append("</style></head><body><div class=hero><h2>").append(T.s("br_title")).append("</h2><p>").append(T.s("br_sub")).append("</p>")
                .append("<form action='smartdm://search' method=get><input name=q placeholder='").append(T.s("sr_hint")).append("'><button>").append(T.s("sr_go")).append("</button></form></div>")
                .append("<a class=m href='smartdm://music'><span>&#9835;</span><div><b>SmartDM Music</b><small>").append(T.s("br_music_card")).append("</small></div><span>&rsaquo;</span></a>");
        for (Object[] grp : Sites.GROUPS) {
            b.append("<h3>").append(T.s((String) grp[0])).append("</h3><div class=g>");
            for (String[] s : (String[][]) grp[1]) {
                String dom = Sites.host(s[1]);
                b.append("<a class=t href='").append(s[1]).append("'><div class=l><img src='").append(Logos.url(dom))
                        .append("' onerror=\"this.style.display='none';this.nextSibling.style.display='flex';this.parentNode.style.background='").append(s[2]).append("'\"><b>")
                        .append(s[0].charAt(0)).append("</b></div>").append(s[0]).append("</a>");
            }
            b.append("</div>");
        }
        b.append("<div class=n>").append(T.s("br_note")).append("</div></body></html>");
        home = "about:smartdm";
        web.loadDataWithBaseURL("https://smartdm.local/", b.toString(), "text/html", "utf-8", null);
        addr.setText("");
    }

    void openTorrent(String url) {
        Intent i = new Intent(a, AddActivity.class);
        i.putExtra("url", url);
        if (!url.startsWith("magnet:")) {
            i.putExtra("referer", web.getUrl());
            i.putExtra("cookies", CookieManager.getInstance().getCookie(url));
            i.putExtra("ua", web.getSettings().getUserAgentString());
        }
        a.startActivity(i);
    }

    void go(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        if (s.startsWith("magnet:?")) { openTorrent(s); return; }
        String url;
        if (s.matches("^[a-zA-Z]+://.*")) url = s;
        else if (s.contains(".") && !s.contains(" ")) url = "https://" + s;
        else url = "https://www.google.com/search?q=" + Uri.encode(s);
        web.loadUrl(url);
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(addr.getWindowToken(), 0);
        web.requestFocus();
    }

    // ---------------- YouTube: পেছনে চলা ----------------

    /** YouTube-এর পাতায়: অন্য অ্যাপে গেলে পাতাটা নিজেকে লুকানো ভেবে না থামে। বিজ্ঞাপনে হাত দেওয়া হয় না;
     *  বিজ্ঞাপন সরানো আপনার অ্যাকাউন্টের YouTube Premium-এর কাজ (আগে বিজ্ঞাপন টপকাতে গিয়ে ভিডিও আটকে যাচ্ছিল) */
    static final String YT_JS = "(function(){if(window.__sdm)return;window.__sdm=1;"
            + "try{Object.defineProperty(document,'hidden',{get:function(){return false}});Object.defineProperty(document,'visibilityState',{get:function(){return 'visible'}});}catch(e){}"
            + "['visibilitychange','webkitvisibilitychange'].forEach(function(n){document.addEventListener(n,function(e){e.stopImmediatePropagation()},true);});"
            + "})();";

    void ytScript() {
        String u = web.getUrl();
        if (!PrefsX.ytPremium() || u == null) return;
        String h = Sites.host(u);
        if (!(h.endsWith("youtube.com") || h.equals("youtu.be"))) return;
        try { web.evaluateJavascript(YT_JS, null); } catch (Exception ignored) { }
    }

    /** YouTube ভিডিওটা SmartDM-এর প্লেয়ারে: স্ক্রিন বন্ধ বা অন্য অ্যাপেও চলবে, বিজ্ঞাপন ছাড়া */
    void playInBackground() {
        String u = web.getUrl();
        if (Music.ytId(u) == null) return;
        String title = web.getTitle();
        web.evaluateJavascript("(function(){document.querySelectorAll('video').forEach(function(v){v.pause()});return 1})()", r -> Music.playLink(a, u, title));
    }

    void updateGrab() {
        String u = web.getUrl();
        if (u != null && u.startsWith("https://smartdm.local")) u = null;
        boolean site = u != null && Sites.isVideoSite(u);
        int n;
        synchronized (media) { n = media.size(); }
        if (site) { grab.setText(T.s("grab_video")); grab.setVisibility(View.VISIBLE); }
        else if (n > 0) { grab.setText(T.f("grab_media", n)); grab.setVisibility(View.VISIBLE); }
        else grab.setVisibility(View.GONE);
        boolean yt = PrefsX.ytPremium() && Music.ytId(u) != null;
        bgPlay.setVisibility(yt ? View.VISIBLE : View.GONE);
        if (yt) grab.setText(T.s("download"));   // দুটো বোতাম পাশাপাশি, তাই ছোট লেখা
        fabs.setVisibility(grab.getVisibility() == View.VISIBLE || yt ? View.VISIBLE : View.GONE);
    }

    void grabPage() {
        String u = web.getUrl();
        if (u == null) return;
        Intent i = new Intent(a, AddActivity.class);
        if (Sites.isVideoSite(u)) {
            i.putExtra("url", u);
        } else {
            String m;
            synchronized (media) { m = media.isEmpty() ? u : media.iterator().next(); }
            i.putExtra("url", m);
            i.putExtra("file", !m.toLowerCase(Locale.ROOT).contains(".m3u8"));
        }
        i.putExtra("referer", u);
        i.putExtra("cookies", CookieManager.getInstance().getCookie(u));
        i.putExtra("ua", web.getSettings().getUserAgentString());
        a.startActivity(i);
    }

    // ---------------- অ্যাপের মতো চেহারা ----------------

    boolean showingApp() { return PrefsX.appMode() && tile != null && !forceAddr; }

    /** ঠিকানা বদলালে: শুরুর পাতার সাইট হলে সাইটের লোগো-নাম-রঙের বার, নইলে সাধারণ ঠিকানার বার */
    void updateHead(String url) {
        if (url == null || url.startsWith("about:") || url.startsWith("data:")) return;
        String[] t = url.startsWith("https://smartdm.local") ? null : Sites.tileFor(url);
        boolean same = t == tile;
        if (t == null) forceAddr = false;
        tile = t;
        if (!same && t != null) appColor = parse(t[2], Pal.card);
        if (!same) { if (t != null) appBar = buildAppBar(); layout(); paintStatus(); }
        if (url.startsWith("https://smartdm.local") && barsHidden) bars(true);
    }

    LinearLayout buildAppBar() {
        boolean light = luminance(appColor) > 0.6;
        int fg = light ? 0xFF111111 : 0xFFFFFFFF;
        LinearLayout b = Ui.row(a);
        b.setBackgroundColor(appColor);
        b.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        b.addView(Ui.iconBtn(a, Icon.BACK, fg, 40, v -> { if (web.canGoBack() && !isFirstPage()) web.goBack(); else loadHome(); }));
        ImageView logo = Img.round(a, 9);
        logo.setBackground(Ui.round(0xFFFFFFFF, 9));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
        Img.load(logo, Logos.url(Sites.host(tile[1])));
        b.addView(logo, Ui.margins(Ui.lp(Ui.dp(30), Ui.dp(30)), 2, 0, 10, 0));
        TextView name = Ui.one(a, tile[0], 17, fg, true);
        b.addView(name, Ui.lpw(1));
        name.setOnClickListener(v -> { forceAddr = true; layout(); addr.requestFocus(); });
        b.addView(Ui.iconBtn(a, Icon.REFRESH, fg, 40, v -> web.reload()));
        FrameLayout more = Ui.iconBtn(a, Icon.MORE, fg, 40, null);
        more.setOnClickListener(this::menu);
        b.addView(more);
        return b;
    }

    boolean isFirstPage() { return web.copyBackForwardList().getCurrentIndex() <= 1; }

    /** সাইটের নিজের রং (theme-color) পেলে বার আর স্ট্যাটাস বারে বসানো */
    void themeColor() {
        if (tile == null) return;
        final String[] want = tile;
        web.evaluateJavascript("(function(){var m=document.querySelector('meta[name=theme-color]');return m?m.content:''})()", v -> {
            if (want != tile || v == null) return;
            String c = v.replace("\"", "").trim();
            int col = parse(c, 0);
            if (col == 0 || col == appColor) return;
            appColor = col;
            appBar = buildAppBar();
            layout();
            paintStatus();
        });
    }

    void paintStatus() {
        if (!(a instanceof MainActivity) || ((MainActivity) a).tab != 1) return;
        if (showingApp() && !PrefsX.barBottom()) {
            a.getWindow().setStatusBarColor(appColor);
            lightStatus(luminance(appColor) > 0.6);
        } else Pal.window(a);
    }

    @SuppressWarnings("deprecation")
    void lightStatus(boolean light) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = a.getWindow().getInsetsController();
            if (c != null) c.setSystemBarsAppearance(light ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        } else if (Build.VERSION.SDK_INT >= 23) {
            View d = a.getWindow().getDecorView();
            int f = d.getSystemUiVisibility();
            d.setSystemUiVisibility(light ? f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    /** ব্রাউজার ট্যাবে ফিরলে রং আবার বসানো */
    void onShown() { paintStatus(); if (barsHidden && a instanceof MainActivity) ((MainActivity) a).chrome(false); }

    static int parse(String c, int fallback) {
        try {
            if (c == null || c.isEmpty()) return fallback;
            if (c.startsWith("#") && c.length() == 4) c = "#" + c.charAt(1) + c.charAt(1) + c.charAt(2) + c.charAt(2) + c.charAt(3) + c.charAt(3);
            if (c.startsWith("#")) return 0xFF000000 | Color.parseColor(c);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("rgba?\\((\\d+)\\D+(\\d+)\\D+(\\d+)").matcher(c);
            if (m.find()) return Color.rgb(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        } catch (Exception ignored) { }
        return fallback;
    }

    static double luminance(int c) { return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0; }

    /** শুরুর পাতা থেকে সাইট খুললে অ্যাপের মতো শুরুর পর্দা: সাইটের রং, বড় লোগো আর নাম */
    void showSplash(String[] t) {
        if (t == null || !PrefsX.appMode()) return;
        splash.removeAllViews();
        int col = parse(t[2], Pal.card);
        splash.setBackgroundColor(col);
        LinearLayout c = Ui.col(a);
        c.setGravity(android.view.Gravity.CENTER);
        ImageView logo = Img.round(a, 26);
        logo.setBackground(Ui.round(0xFFFFFFFF, 26));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        logo.setElevation(Ui.dp(8));
        Img.load(logo, Logos.url(Sites.host(t[1])));
        c.addView(logo, Ui.lp(Ui.dp(104), Ui.dp(104)));
        TextView n = Ui.one(a, t[0], 22, luminance(col) > 0.6 ? 0xFF111111 : 0xFFFFFFFF, true);
        c.addView(n, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), 0, 18, 0, 0));
        splash.addView(c, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        splash.setAlpha(1f);
        splash.setVisibility(View.VISIBLE);
        splash.postDelayed(this::hideSplash, 3500);   // সাইট ধীরে এলেও বেশিক্ষণ আটকে থাকবে না
    }

    void hideSplash() {
        if (splash.getVisibility() != View.VISIBLE) return;
        splash.animate().alpha(0f).setDuration(220).withEndAction(() -> { splash.setVisibility(View.GONE); splash.setAlpha(1f); }).start();
    }

    // ---------------- স্ক্রলে বার লুকানো, পুরো পর্দা ----------------

    void onScroll(int dy, int y) {
        if (!PrefsX.autoHide() || custom != null || fullScreen || inPip) return;
        String u = web.getUrl();
        if (u == null || u.startsWith("https://smartdm.local")) return;
        if ((dy > 0) != (scrollAcc > 0)) scrollAcc = 0;
        scrollAcc += dy;
        if (!barsHidden && scrollAcc > Ui.dp(56) && y > Ui.dp(80)) bars(false);
        else if (barsHidden && (scrollAcc < -Ui.dp(28) || y < Ui.dp(10))) bars(true);
    }

    /** উপরের (বা নিচের) ঠিকানার বার আর অ্যাপের নিচের সারি দেখানো/লুকানো */
    void bars(boolean show) {
        barsHidden = !show;
        scrollAcc = 0;
        if (show) {
            head.setVisibility(View.VISIBLE);
            head.setAlpha(0f);
            head.animate().alpha(1f).setDuration(150).start();
        } else head.setVisibility(View.GONE);
        if (a instanceof MainActivity) ((MainActivity) a).chrome(show);
    }

    /** পুরো পর্দা: ফোনের ওপরের-নিচের বারও লুকায়; কিনারা থেকে টানলে সাময়িক দেখা যায়, পেছনে চাপলে বন্ধ */
    void full(boolean on) {
        fullScreen = on;
        immersive(a, on);
        bars(!on);
        if (on) Ui.toast(a, T.s("br_full_hint"));
    }

    @SuppressWarnings("deprecation")
    static void immersive(Activity a, boolean on) {
        View d = a.getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = a.getWindow().getInsetsController();
            if (c == null) return;
            if (on) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else c.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
        } else {
            int f = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            d.setSystemUiVisibility(on ? d.getSystemUiVisibility() | f : d.getSystemUiVisibility() & ~f);
        }
    }

    // ---------------- ভিডিও পুরো পর্দায় (পাতার ⛶ বোতাম) ----------------

    void showCustom(View v, WebChromeClient.CustomViewCallback cb) {
        if (custom != null) { cb.onCustomViewHidden(); return; }
        custom = v;
        customCb = cb;
        FrameLayout decor = (FrameLayout) a.getWindow().getDecorView();
        fullBox = new FrameLayout(a);
        fullBox.setBackgroundColor(Color.BLACK);
        fullBox.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        decor.addView(fullBox, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        immersive(a, true);
        if (vw > vh) a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        android.util.Log.i("SmartDM", "BROWSER fullscreen video");
    }

    void exitCustom(boolean tell) {
        if (custom == null) return;
        View v = custom;
        WebChromeClient.CustomViewCallback cb = customCb;
        custom = null;
        customCb = null;
        try { ((FrameLayout) a.getWindow().getDecorView()).removeView(fullBox); } catch (Exception ignored) { }
        fullBox = null;
        if (!fullScreen) immersive(a, false);
        a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (tell && cb != null) { try { cb.onCustomViewHidden(); } catch (Exception ignored) { } }
    }

    // ---------------- ভাসমান ছোট ভিডিও ----------------

    /** পাতায় কোনো ভিডিও চলছে কিনা জানার ছোট স্ক্রিপ্ট (শুধু চলা/থামা আর মাপ জানায়) */
    static final String VID_JS = "(function(){if(window.__sdmv)return;window.__sdmv=1;function r(){try{var a=document.querySelectorAll('video'),v=null;"
            + "for(var i=0;i<a.length;i++){if(!a[i].paused&&!a[i].ended&&a[i].readyState>2){v=a[i];break;}}"
            + "SmartDMBridge.state(!!v,v?v.videoWidth:0,v?v.videoHeight:0);}catch(e){}}"
            + "['play','playing','pause','ended','loadedmetadata'].forEach(function(n){document.addEventListener(n,r,true)});setInterval(r,2000);r();})();";

    void pageScript() {
        String u = web.getUrl();
        if (u == null || !u.startsWith("http") || u.startsWith("https://smartdm.local")) return;
        try { web.evaluateJavascript(VID_JS, null); } catch (Exception ignored) { }
    }

    boolean wantsPip() { return playing && Pip.supported(a); }

    /** চলমান ভিডিওটাকে পাতার ওপর পুরোটা জুড়ে দিয়ে ছোট জানালায় নেওয়া */
    void enterPip() {
        if (custom == null) web.evaluateJavascript(PIP_FILL, null);
        if (!Pip.enter(a, vw, vh, false) && custom == null) web.evaluateJavascript(PIP_UNFILL, null);
    }

    static final String PIP_FILL = "(function(){var a=document.querySelectorAll('video'),v=null;for(var i=0;i<a.length;i++){if(!a[i].paused){v=a[i];break;}}if(!v)v=a[0];if(!v)return;"
            + "window.__sdmPip=v;v.__sdmStyle=v.getAttribute('style')||'';try{v.scrollIntoView({block:'center'})}catch(e){}"
            + "v.setAttribute('style','position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;z-index:2147483647!important;background:#000!important;object-fit:contain!important;transform:none!important');"
            + "document.documentElement.style.overflow='hidden';})()";
    static final String PIP_UNFILL = "(function(){var v=window.__sdmPip;if(!v)return;v.setAttribute('style',v.__sdmStyle||'');window.__sdmPip=null;document.documentElement.style.overflow='';})()";

    /** ছোট জানালায় শুধু ভিডিও, বড় হলে আগের মতো */
    void onPip(boolean on) {
        inPip = on;
        head.setVisibility(on || barsHidden ? View.GONE : View.VISIBLE);
        fabs.setVisibility(on ? View.GONE : fabs.getVisibility());
        prog.setVisibility(View.INVISIBLE);
        if (!on) { if (custom == null) web.evaluateJavascript(PIP_UNFILL, null); updateGrab(); }
    }

    /** ছোট জানালা বন্ধ করলে ভিডিও থামানো */
    void stopVideos() { web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null); }

    public boolean back() {
        if (custom != null) { exitCustom(true); return true; }
        if (fullScreen) { full(false); return true; }
        if (web != null && web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    public void open(String url) { web.loadUrl(url); }
}
