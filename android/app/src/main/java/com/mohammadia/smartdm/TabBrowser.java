package com.mohammadia.smartdm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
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
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.LinkedHashSet;
import java.util.Locale;

/** ভেতরের ব্রাউজার: পেজ খুলে ভিডিও বা ফাইল ধরে SmartDM-এ পাঠায় */
public class TabBrowser {
    final Activity a;
    final LinearLayout view;
    WebView web;
    EditText addr;
    ProgressBar prog;
    TextView grab;
    final LinkedHashSet<String> media = new LinkedHashSet<>();
    String home;

    @SuppressLint("SetJavaScriptEnabled")
    public TabBrowser(Activity a) {
        this.a = a;
        view = Ui.col(a);
        LinearLayout bar = Ui.row(a);
        bar.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(6));
        bar.addView(Ui.iconBtn(a, Icon.BACK, Pal.text, 38, v -> { if (web.canGoBack()) web.goBack(); }));
        bar.addView(Ui.iconBtn(a, Icon.FWD, Pal.text, 38, v -> { if (web.canGoForward()) web.goForward(); }));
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
        addr.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { go(addr.getText().toString()); return true; }
            return false;
        });
        bar.addView(addr, Ui.margins(Ui.lpw(1), 4, 0, 4, 0));
        bar.addView(Ui.iconBtn(a, Icon.HOME, Pal.text, 38, v -> loadHome()));
        bar.addView(Ui.iconBtn(a, Icon.REFRESH, Pal.text, 38, v -> web.reload()));
        view.addView(bar);
        prog = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        prog.setProgressTintList(android.content.res.ColorStateList.valueOf(Pal.accent));
        view.addView(prog, Ui.lp(Ui.MATCH, Ui.dp(3)));

        FrameLayout fl = new FrameLayout(a);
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
        CookieManager.getInstance().setAcceptCookie(true);
        web.setBackgroundColor(Pal.bg);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                prog.setProgress(p);
                prog.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("smartdm://search")) { SearchActivity.open(a, r.getUrl().getQueryParameter("q")); return true; }   // ভেতরের খোঁজ
                if (AdBlock.blockNav(u, r.hasGesture())) return true;   // বিজ্ঞাপনের পাতায় চলে যাওয়া আটকানো
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                try { a.startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) {
                media.clear();
                if (url != null && !url.startsWith("data:") && !url.startsWith("about:") && !url.startsWith("https://smartdm.local")) addr.setText(url);
                updateGrab();
            }
            @Override public void onPageFinished(WebView v, String url) { updateGrab(); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                WebResourceResponse ad = AdBlock.check(u);   // বিজ্ঞাপন আটকানো (AdBlock.java)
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
            i.putExtra("name", URLUtil.guessFileName(url, cd, mime));
            i.putExtra("mime", mime);
            i.putExtra("file", true);
            a.startActivity(i);
        });
        fl.addView(web, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        grab = Ui.one(a, "", 14.5f, Pal.onAccent, true);
        grab.setGravity(Gravity.CENTER);
        grab.setPadding(Ui.dp(18), Ui.dp(12), Ui.dp(18), Ui.dp(12));
        grab.setBackground(Ui.grad(Pal.accent, Pal.dark ? 0xFF67E8F9 : 0xFF06B6D4, 26));
        grab.setCompoundDrawablePadding(Ui.dp(8));
        Icon di = new Icon(Icon.DOWNLOAD, Pal.onAccent);
        di.setBounds(0, 0, Ui.dp(20), Ui.dp(20));
        grab.setCompoundDrawables(di, null, null, null);
        grab.setElevation(Ui.dp(6));
        Ui.press(grab, 26);
        grab.setOnClickListener(v -> grabPage());
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        gp.bottomMargin = Ui.dp(16);
        fl.addView(grab, gp);
        view.addView(fl, Ui.lp(Ui.MATCH, 0));
        ((LinearLayout.LayoutParams) fl.getLayoutParams()).weight = 1;
        loadHome();
    }

    void loadHome() {
        String bg = String.format("#%06X", Pal.bg & 0xFFFFFF), card = String.format("#%06X", Pal.card & 0xFFFFFF),
                tx = String.format("#%06X", Pal.text & 0xFFFFFF), sub = String.format("#%06X", Pal.sub & 0xFFFFFF),
                st = String.format("#%06X", Pal.stroke & 0xFFFFFF), ac = String.format("#%06X", Pal.accent & 0xFFFFFF);
        String[][] sites = Sites.TILES;
        StringBuilder b = new StringBuilder();
        b.append("<html><head><meta name=viewport content='width=device-width,initial-scale=1'><style>body{margin:0;background:").append(bg)
                .append(";color:").append(tx).append(";font-family:sans-serif;padding:22px 18px}h2{margin:6px 0 4px;font-size:20px}p{color:").append(sub)
                .append(";font-size:14px;line-height:1.5;margin:0 0 18px}.g{display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px}a{display:block;text-decoration:none;color:")
                .append(tx).append(";background:").append(card).append(";border:1px solid ").append(st)
                .append(";border-radius:16px;padding:16px 6px;text-align:center;font-size:13px}i{display:block;width:40px;height:40px;border-radius:12px;margin:0 auto 8px;color:#fff;font-style:normal;font-weight:bold;line-height:40px;font-size:18px}.n{margin-top:22px;border-left:3px solid ")
                .append(ac).append(";padding:6px 12px;color:").append(sub).append(";font-size:13px;line-height:1.6}</style></head><body><h2>")
                .append(T.s("br_title")).append("</h2><p>").append(T.s("br_sub")).append("</p>")
                .append("<form action='smartdm://search' method=get style='display:flex;gap:8px;margin:0 0 18px'><input name=q placeholder='").append(T.s("sr_hint"))
                .append("' style='flex:1;font-size:15px;padding:12px 14px;border-radius:14px;border:1px solid ").append(st).append(";background:").append(card).append(";color:").append(tx)
                .append("'><button style='border:0;border-radius:14px;padding:0 16px;font-size:15px;font-weight:bold;color:#fff;background:").append(ac).append("'>").append(T.s("sr_go")).append("</button></form>")
                .append("<div class=g>");
        for (String[] s : sites) b.append("<a href='").append(s[1]).append("'><i style='background:").append(s[2]).append("'>").append(s[0].charAt(0)).append("</i>").append(s[0]).append("</a>");
        b.append("</div><div class=n>").append(T.s("br_note")).append("</div></body></html>");
        home = "about:smartdm";
        web.loadDataWithBaseURL("https://smartdm.local/", b.toString(), "text/html", "utf-8", null);
        addr.setText("");
    }

    void go(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        String url;
        if (s.matches("^[a-zA-Z]+://.*")) url = s;
        else if (s.contains(".") && !s.contains(" ")) url = "https://" + s;
        else url = "https://www.google.com/search?q=" + Uri.encode(s);
        web.loadUrl(url);
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(addr.getWindowToken(), 0);
        web.requestFocus();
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

    public boolean back() {
        if (web != null && web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    public void open(String url) { web.loadUrl(url); }
}
