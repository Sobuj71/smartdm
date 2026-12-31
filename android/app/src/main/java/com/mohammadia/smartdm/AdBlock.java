package com.mohammadia.smartdm;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.util.Locale;

/** ভেতরের ব্রাউজারে বিজ্ঞাপন আর হঠাৎ খুলে যাওয়া বিজ্ঞাপনের পাতা আটকানো (সেটিংসে বন্ধ করা যায়) */
final class AdBlock {
    // পরিচিত বিজ্ঞাপন আর ট্র্যাকারের ঠিকানা (ঠিকানার শেষে মিললে আটকায়)
    static final String[] HOSTS = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
            "google-analytics.com", "googletagservices.com", "adnxs.com", "adsrvr.org", "advertising.com", "taboola.com", "outbrain.com",
            "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com", "moatads.com",
            "amazon-adsystem.com", "adcolony.com", "applovin.com", "unityads.unity3d.com", "inmobi.com", "mopub.com", "smaato.net",
            "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "adsterra.com", "adsterratech.com", "exoclick.com",
            "juicyads.com", "trafficjunky.net", "hilltopads.net", "clickadu.com", "onclickads.net", "onclkds.com", "admaven.com",
            "monetag.com", "a-ads.com", "mgid.com", "revcontent.com", "zedo.com", "adform.net", "yieldmo.com", "media.net",
            "adskeeper.com", "bidvertiser.com", "richpush.co", "pushnami.com", "highperformanceformat.com", "profitablecpmrate.com",
            "effectiveratecpm.com", "displaycontentnetwork.com", "acint.net", "adcash.com", "galaksion.com", "ad-maven.com",
            "facebook.com/tr", "connect.facebook.net/en_US/fbevents.js", "scorecardresearch.com", "quantserve.com", "hotjar.com"};

    /** YouTube আর Google-এর নিজের পাতায় কিছুই আটকানো হয় না: আটকালে YouTube-এর ভিডিও আর গান চলে না।
     *  বিজ্ঞাপন সরানো আপনার অ্যাকাউন্টের YouTube Premium-এর কাজ। */
    static boolean exempt(String pageHost) {
        if (pageHost == null || pageHost.isEmpty()) return false;
        String h = pageHost.toLowerCase(Locale.ROOT);
        return h.equals("youtube.com") || h.endsWith(".youtube.com") || h.equals("youtu.be") || h.equals("youtube-nocookie.com") || h.endsWith(".youtube-nocookie.com")
                || h.equals("google.com") || h.endsWith(".google.com");
    }

    static int blocked;

    static boolean isAd(String url) {
        if (url == null) return false;
        String low = url.toLowerCase(Locale.ROOT);
        String h = Sites.host(url);
        for (String b : HOSTS) {
            if (b.indexOf('/') >= 0) { if (low.contains(b)) return true; continue; }
            if (h.equals(b) || h.endsWith("." + b)) return true;
        }
        return false;
    }

    /** বিজ্ঞাপন হলে খালি উত্তর, নইলে null (পাতা স্বাভাবিকভাবে চলবে) */
    static WebResourceResponse check(String url, String pageHost) {
        if (!PrefsX.adblock() || exempt(pageHost) || !isAd(url)) return null;
        blocked++;
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
    }

    /** পাতা নিজে থেকে বিজ্ঞাপনের সাইটে চলে যেতে চাইলে আটকানো */
    static boolean blockNav(String url, boolean userTap, String pageHost) {
        return PrefsX.adblock() && !exempt(pageHost) && isAd(url);
    }
}
