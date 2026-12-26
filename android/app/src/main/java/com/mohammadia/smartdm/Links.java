package com.mohammadia.smartdm;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** লিংকের বিশেষ ধরন: FTP, arXiv-এর পেপার আর GitHub/HuggingFace-এর মিরর (PC-র src/links.js) */
final class Links {
    static boolean isFtp(String u) { return u != null && u.matches("(?is)^s?ftp://.+"); }

    private static final Pattern ARXIV = Pattern.compile("^https?://(?:www\\.|export\\.)?arxiv\\.org/(?:abs|pdf|html)/((?:\\d{4}\\.\\d{4,5}|[a-z-]+(?:\\.[A-Z]{2})?/\\d{7})(?:v\\d+)?)(?:\\.pdf)?/?(?:[?#].*)?$");

    /** arXiv পেপার হলে তার আইডি, না হলে null */
    static String arxivId(String u) {
        Matcher m = ARXIV.matcher(u == null ? "" : u);
        return m.matches() ? m.group(1) : null;
    }

    static String arxivPdf(String id) { return "https://arxiv.org/pdf/" + id; }

    /** পেপারের নামে ফাইলের নাম। নেটওয়ার্কে যায়, তাই মূল থ্রেডে নয়। */
    static String paperName(String id) {
        String title = "";
        try {
            HttpURLConnection c = Engine.connect("https://arxiv.org/abs/" + id, null, null, null, null);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                Pattern meta = Pattern.compile("<meta\\s+name=\"citation_title\"\\s+content=\"([^\"]*)\"");
                String line;
                int read = 0;
                while ((line = r.readLine()) != null && read < 300_000) {
                    read += line.length();
                    Matcher m = meta.matcher(line);
                    if (m.find()) {
                        title = m.group(1).replace("&amp;", "&").replace("&#39;", "'").replace("&#x27;", "'").replace("&quot;", "\"").replaceAll("\\s+", " ").trim();
                        break;
                    }
                }
            } finally {
                c.disconnect();
            }
        } catch (Exception ignored) { }
        if (title.length() > 150) title = title.substring(0, 150);
        return Store.clean(title.isEmpty() ? "arXiv " + id.replace('/', '_') : title) + ".pdf";
    }

    private static String trim(String s) { return s == null ? "" : s.trim().replaceAll("/+$", ""); }

    static String mirror(String u) {
        String git = trim(PrefsX.githubMirror()), hf = trim(PrefsX.hfMirror());
        if (!git.isEmpty() && u.matches("(?i)^https://(github\\.com/[^/]+/[^/]+/(releases/download|archive|raw)/|raw\\.githubusercontent\\.com/).*")) return git + "/" + u;
        if (!hf.isEmpty() && u.startsWith("https://huggingface.co/")) return hf + u.substring("https://huggingface.co".length());
        return u;
    }

    /** মিরর অন্য কারও সার্ভার: সেখানে কুকি যায় না */
    static boolean isMirror(String u) {
        String git = trim(PrefsX.githubMirror()), hf = trim(PrefsX.hfMirror());
        return (!git.isEmpty() && u.startsWith(git + "/")) || (!hf.isEmpty() && u.startsWith(hf + "/"));
    }
}
